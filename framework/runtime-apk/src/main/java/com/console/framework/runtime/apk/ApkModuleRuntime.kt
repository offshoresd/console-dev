package com.console.framework.runtime.apk

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.RemoteException
import com.console.framework.api.*
import com.console.framework.core.crash.CrashGuard
import com.console.framework.core.crash.ModuleWatchdog
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Runs only same-signed, separately installed APKs with explicitly protected entry points. */
class ApkModuleRuntime(
    private val context: Context,
    private val registry: ModuleRegistry,
    private val crashGuard: CrashGuard,
    private val watchdog: ModuleWatchdog,
    private val scope: CoroutineScope,
) : ModuleRuntime {
    override val id = "apk"
    private val mutex = Mutex()
    private val active = mutableMapOf<String, Link>()

    private class Link(val manifest: ModuleManifest) : ServiceConnection {
        val ready = CompletableDeferred<IBinder>()
        var binder: IBinder? = null
        var death: IBinder.DeathRecipient? = null
        var heartbeat: Job? = null
        override fun onServiceConnected(name: ComponentName, service: IBinder) { ready.complete(service) }
        override fun onServiceDisconnected(name: ComponentName) { ready.cancel() }
        override fun onBindingDied(name: ComponentName) { ready.cancel() }
        override fun onNullBinding(name: ComponentName) { ready.cancel() }
    }

    @Suppress("DEPRECATION")
    fun verifiedVersion(manifest: ModuleManifest): String? {
        val pm = context.packageManager
        return try {
            val p = pm.getPackageInfo(manifest.packageName, PackageManager.GET_PERMISSIONS)
            val app = p.applicationInfo ?: return null
            val svc = pm.getServiceInfo(serviceComponent(manifest), 0)
            val ui = pm.getActivityInfo(ComponentName(manifest.packageName, manifest.entry), 0)
            if (app.uid == context.applicationInfo.uid || !app.enabled || !ui.enabled || !svc.enabled ||
                !svc.exported || svc.permission != MODULE_PERMISSION || !ui.exported || ui.permission != MODULE_PERMISSION ||
                p.requestedPermissions.orEmpty().any { it == android.Manifest.permission.INTERNET } ||
                pm.checkSignatures(context.packageName, manifest.packageName) != PackageManager.SIGNATURE_MATCH
            ) null else p.versionName ?: manifest.version
        } catch (_: PackageManager.NameNotFoundException) { null }
    }

    override suspend fun install(bundle: ModuleBundle): InstallResult =
        InstallResult.Failed("INSTALL_WITH_ANDROID_AND_SCAN")

    override suspend fun start(moduleId: String): StartResult = withContext(Dispatchers.IO) { mutex.withLock {
        val m = registry.get(moduleId) ?: return@withLock StartResult.Failed("UNKNOWN_MODULE")
        val state = registry.getState(moduleId)
        if (state == ModuleState.RUNNING && active.containsKey(moduleId)) return@withLock StartResult.AlreadyRunning
        if (!state.canStart) return@withLock StartResult.NotEnabled
        if (verifiedVersion(m) == null) return@withLock StartResult.Failed("UNTRUSTED_OR_MISSING_APK")
        val link = Link(m)
        var keep = false
        try {
            val b = bind(link)
            val peer = IModuleService.Stub.asInterface(b)
            val death = IBinder.DeathRecipient { scope.launch { lost(moduleId, link) } }
            b.linkToDeath(death, 0)
            link.death = death
            if (!rpc { peer.start() }) return@withLock StartResult.PermissionRequired
            registry.setState(moduleId, ModuleState.RUNNING)
            active[moduleId] = link
            keep = true
            watchdog.heartbeat(moduleId)
            link.heartbeat = scope.launch {
                while (isActive) {
                    delay(CrashGuard.HEARTBEAT_MS)
                    try {
                        if (rpc { peer.ping() }) watchdog.heartbeat(moduleId)
                    } catch (_: RemoteException) {
                        scope.launch { lost(moduleId, link) }
                        break
                    } catch (_: TimeoutCancellationException) {
                        // The watchdog will stop a non-responsive service.
                    }
                }
            }
            StartResult.Started
        } catch (_: TimeoutCancellationException) {
            crashGuard.recordCrash(moduleId)
            StartResult.Failed("PLUGIN_TIMEOUT")
        } catch (t: CancellationException) {
            currentCoroutineContext().ensureActive()
            StartResult.Failed("PLUGIN_UNAVAILABLE")
        } catch (t: Exception) {
            crashGuard.recordCrash(moduleId)
            StartResult.Failed(t.javaClass.simpleName)
        } finally {
            if (!keep) release(link)
        }
    } }

    override suspend fun stop(moduleId: String): StopResult = withContext(Dispatchers.IO) { mutex.withLock {
        val m = registry.get(moduleId) ?: return@withLock StopResult.Failed("UNKNOWN_MODULE")
        val link = active.remove(moduleId) ?: Link(m)
        var stopped = false
        try {
            if (verifiedVersion(m) == null) {
                stopped = true
            } else {
                val binder = link.binder ?: bind(link)
                stopped = rpc { IModuleService.Stub.asInterface(binder).stop() }
            }
        } catch (_: TimeoutCancellationException) {
        } catch (t: CancellationException) {
            currentCoroutineContext().ensureActive()
        } catch (_: Exception) {
        } finally {
            release(link)
            withContext(NonCancellable) { markStopped(moduleId) }
        }
        if (stopped) StopResult.Stopped else StopResult.Failed("PLUGIN_STOP_UNCONFIRMED")
    } }

    override suspend fun uninstall(moduleId: String, keepData: Boolean): UninstallResult =
        UninstallResult.Failed("USE_SYSTEM_UNINSTALL")

    override suspend fun call(moduleId: String, method: String, payload: ByteArray): ByteArray {
        require(payload.size <= MAX_BINDER_PAYLOAD) { "PLUGIN_PAYLOAD_TOO_LARGE" }
        val peer = mutex.withLock {
            val link = active[moduleId] ?: error("PLUGIN_NOT_RUNNING")
            require(method in link.manifest.ipcExports) { "METHOD_NOT_EXPORTED" }
            IModuleService.Stub.asInterface(link.binder ?: error("PLUGIN_DISCONNECTED"))
        }
        return rpc { peer.call(method, payload) }.also { require(it.size <= MAX_BINDER_PAYLOAD) }
    }

    private suspend fun lost(moduleId: String, link: Link) = mutex.withLock {
        if (active[moduleId] !== link) return@withLock
        active.remove(moduleId)
        release(link)
        markStopped(moduleId)
        crashGuard.recordCrash(moduleId)
    }

    private suspend fun markStopped(moduleId: String) {
        watchdog.remove(moduleId)
        if (registry.getState(moduleId) == ModuleState.RUNNING) registry.setState(moduleId, ModuleState.STOPPED)
    }

    private suspend fun bind(link: Link): IBinder {
        check(context.bindService(Intent().setComponent(serviceComponent(link.manifest)), link, Context.BIND_AUTO_CREATE))
        return withTimeout(RPC_TIMEOUT) { link.ready.await() }.also { link.binder = it }
    }

    private fun release(link: Link) {
        link.heartbeat?.cancel()
        link.death?.let { death -> runCatching { link.binder?.unlinkToDeath(death, 0) } }
        runCatching { context.unbindService(link) }
    }

    // Binder transactions cannot be interrupted. A bounded worker pool keeps a hung peer
    // from consuming arbitrary IO threads; timed-out waiters no longer hold caller locks.
    private val rpcPool = Dispatchers.IO.limitedParallelism(4)
    private suspend fun <T> rpc(block: () -> T): T {
        val task = scope.async(rpcPool) { block() }
        return try { withTimeout(RPC_TIMEOUT) { task.await() } } finally { task.cancel() }
    }

    companion object {
        const val MODULE_PERMISSION = "com.console.app.permission.MODULE"
        const val MAX_BINDER_PAYLOAD = 256 * 1024
        private const val RPC_TIMEOUT = 5_000L
        private fun serviceComponent(m: ModuleManifest) = ComponentName(m.packageName, "${m.packageName}.PluginService")
    }
}

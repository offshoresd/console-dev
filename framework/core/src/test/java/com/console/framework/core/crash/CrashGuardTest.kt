package com.console.framework.core.crash

import com.console.framework.api.ModuleManifest
import com.console.framework.api.ModuleRuntimeType
import com.console.framework.api.ModuleState
import com.console.framework.core.registry.ModuleRegistryImpl
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashGuardTest {

    private fun manifest() = ModuleManifest(
        id = "demo",
        name = "demo",
        version = "1.0.0",
        packageName = "com.console.module.demo",
        entry = "com.console.module.demo.DemoModule",
        runtime = ModuleRuntimeType.EXTERNAL_APK,
    )

    private suspend fun enabledRegistry(): ModuleRegistryImpl {
        val reg = ModuleRegistryImpl(null)
        reg.register(manifest())
        reg.setState("demo", ModuleState.VERIFIED)
        reg.setState("demo", ModuleState.ENABLED)
        return reg
    }

    @Test fun fuse_after_three_crashes_within_60s() = runBlocking {
        val reg = enabledRegistry()
        var now = 1000L
        val guard = CrashGuard(reg) { now }
        assertFalse(guard.recordCrash("demo"))
        now += 1000
        assertFalse(guard.recordCrash("demo"))
        now += 1000
        assertTrue(guard.recordCrash("demo"))
        assertEquals(ModuleState.DISABLED, reg.getState("demo"))
    }

    @Test fun crash_outside_window_does_not_fuse() = runBlocking {
        val reg = enabledRegistry()
        var now = 1000L
        val guard = CrashGuard(reg) { now }
        assertFalse(guard.recordCrash("demo"))
        now += 61_000
        assertFalse(guard.recordCrash("demo"))
        now += 1000
        assertFalse(guard.recordCrash("demo"))
        assertEquals(ModuleState.ENABLED, reg.getState("demo"))
    }

    @Test fun exponential_backoff_capped_at_16s() {
        val guard = CrashGuard(ModuleRegistryImpl(null))
        assertEquals(1000L, guard.backoffMs(1))
        assertEquals(2000L, guard.backoffMs(2))
        assertEquals(4000L, guard.backoffMs(3))
        assertEquals(8000L, guard.backoffMs(4))
        assertEquals(16000L, guard.backoffMs(5))
        assertEquals(16000L, guard.backoffMs(10))
        assertEquals(1000L, guard.backoffMs(0))
    }

    @Test fun clear_resets_crash_history() = runBlocking {
        val reg = enabledRegistry()
        var now = 1000L
        val guard = CrashGuard(reg) { now }
        guard.recordCrash("demo")
        guard.recordCrash("demo")
        guard.clear("demo")
        assertFalse(guard.recordCrash("demo"))
        assertEquals(ModuleState.ENABLED, reg.getState("demo"))
    }
}

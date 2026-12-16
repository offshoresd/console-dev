package com.console.framework.admin

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.console.framework.api.Capability
import com.console.framework.api.ConsoleEnv
import com.console.framework.api.DeviceInfoSnapshot
import com.console.framework.api.ModuleFilter
import com.console.framework.api.ModuleManifest
import com.console.framework.api.ModuleRuntimeType
import com.console.framework.api.ModuleState
import com.console.framework.api.StartResult
import com.console.framework.api.StopResult
import com.console.framework.api.UninstallResult
import com.console.framework.core.ConsoleCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 模块页在控制台顶栏上的操作槽（如时间终端的复制全部 / 页面设置）。 */
class ModuleScreenSlot(
    val content: @Composable (onExit: () -> Unit) -> Unit,
    val actions: @Composable () -> Unit = {},
)

sealed interface ConsoleRoute {
    data object Home : ConsoleRoute
    data object Settings : ConsoleRoute
    data object Admin : ConsoleRoute
    data class Detail(val moduleId: String) : ConsoleRoute
    data class Module(val moduleId: String) : ConsoleRoute
}

data class ModuleRow(val manifest: ModuleManifest, val state: ModuleState)

@Composable
fun successColor(): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (dark) ConsoleTokens.DarkTerminal else ConsoleTokens.LightTerminal
}

@Composable
fun warnColor(): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (dark) ConsoleTokens.WarnDark else ConsoleTokens.WarnLight
}

@Composable
fun errorColor(): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (dark) ConsoleTokens.ErrorDark else ConsoleTokens.ErrorLight
}

@Composable
fun stateColor(state: ModuleState): Color = when (state) {
    ModuleState.RUNNING -> successColor()
    ModuleState.DISABLED -> warnColor()
    ModuleState.UNINSTALLING, ModuleState.REMOVED -> errorColor()
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun stateLabel(state: ModuleState): String = stringResource(
    when (state) {
        ModuleState.UNKNOWN -> R.string.console_state_unknown
        ModuleState.INSTALLED -> R.string.console_state_installed
        ModuleState.VERIFIED -> R.string.console_state_verified
        ModuleState.ENABLED -> R.string.console_state_enabled
        ModuleState.RUNNING -> R.string.console_state_running
        ModuleState.STOPPED -> R.string.console_state_stopped
        ModuleState.DISABLED -> R.string.console_state_disabled
        ModuleState.UNINSTALLING -> R.string.console_state_uninstalling
        ModuleState.REMOVED -> R.string.console_state_removed
    }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsoleRoot(
    core: ConsoleCore,
    moduleScreens: Map<String, ModuleScreenSlot> = emptyMap(),
    onScanModules: () -> Unit = {},
    openExternalModule: (com.console.framework.api.ModuleManifest) -> Boolean = { false },
) {
    val context = LocalContext.current
    var route by remember { mutableStateOf<ConsoleRoute>(ConsoleRoute.Home) }
    var themeSetting by remember { mutableStateOf(ConsolePrefs.theme(context)) }
    var fontScale by remember { mutableIntStateOf(ConsolePrefs.fontScale(context)) }
    val dark = when (themeSetting) {
        "light" -> false
        "dark" -> true
        else -> androidx.compose.foundation.isSystemInDarkTheme()
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    BackHandler(enabled = route !is ConsoleRoute.Home) {
        route = ConsoleRoute.Home
    }

    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale / 100f)) {
        MaterialTheme(colorScheme = consoleColorScheme(dark)) {
            Scaffold(
                topBar = {
                    val title = when (val r = route) {
                        is ConsoleRoute.Home -> stringResource(R.string.console_title)
                        is ConsoleRoute.Settings -> stringResource(R.string.console_settings_title)
                        is ConsoleRoute.Admin -> stringResource(R.string.console_admin_title)
                        is ConsoleRoute.Detail -> stringResource(R.string.console_detail_title)
                        is ConsoleRoute.Module -> moduleScreensTitle(r.moduleId)
                    }
                    TopAppBar(
                        title = {
                            Column(
                                modifier = Modifier.pointerInput(Unit) {
                                    detectTapGestures(onLongPress = { route = ConsoleRoute.Admin })
                                }
                            ) {
                                Text(title, fontWeight = FontWeight.SemiBold)
                                Text(
                                    stringResource(R.string.console_subtitle),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        navigationIcon = {
                            if (route !is ConsoleRoute.Home) {
                                IconButton(onClick = {
                                    route = when (val r = route) {
                                        is ConsoleRoute.Detail -> ConsoleRoute.Home
                                        is ConsoleRoute.Module -> ConsoleRoute.Home
                                        else -> ConsoleRoute.Home
                                    }
                                }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                                }
                            }
                        },
                        actions = {
                            val slot = (route as? ConsoleRoute.Module)?.let { moduleScreens[it.moduleId] }
                            if (slot != null) {
                                slot.actions()
                            } else if (route !is ConsoleRoute.Settings) {
                                IconButton(onClick = { route = ConsoleRoute.Settings }) {
                                    Icon(
                                        Icons.Default.Settings,
                                        contentDescription = stringResource(R.string.console_settings_title),
                                    )
                                }
                            }
                        },
                    )
                },
                snackbarHost = { SnackbarHost(snackbarHostState) },
                floatingActionButton = {
                    if (route is ConsoleRoute.Home) {
                        ExtendedFloatingActionButton(
                            onClick = {
                                onScanModules()
                            },
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text(stringResource(R.string.console_home_install)) },
                        )
                    }
                },
            ) { pad ->
                Box(Modifier.padding(pad).fillMaxSize()) {
                    when (val r = route) {
                        is ConsoleRoute.Home -> HomeScreen(
                            core = core,
                            onOpenDetail = { route = ConsoleRoute.Detail(it) },
                            onOpenModule = { route = ConsoleRoute.Module(it) },
                            showMessage = showMessage,
                        )
                        is ConsoleRoute.Detail -> ModuleDetailScreen(
                            core = core,
                            moduleId = r.moduleId,
                            onOpenModule = { route = ConsoleRoute.Module(it) },
                            showMessage = showMessage,
                        )
                        is ConsoleRoute.Module -> {
                            val slot = moduleScreens[r.moduleId]
                            if (slot != null) {
                                slot.content { route = ConsoleRoute.Home }
                            } else {
                                val unavailable = stringResource(R.string.console_home_empty)
                                LaunchedEffect(r.moduleId) {
                                    val manifest = core.registry.get(r.moduleId)
                                    val state = core.registry.getState(r.moduleId)
                                    if (manifest == null || (!state.canStart && state != ModuleState.RUNNING) ||
                                        core.policy.isKillSwitchActive() || !openExternalModule(manifest)) {
                                        showMessage(unavailable)
                                    }
                                    route = ConsoleRoute.Home
                                }
                            }
                        }
                        is ConsoleRoute.Settings -> SettingsScreen(
                            core = core,
                            themeValue = themeSetting,
                            onThemeChange = { themeSetting = it },
                            fontScale = fontScale,
                            onFontScaleChange = { fontScale = it },
                            onEnterAdmin = { route = ConsoleRoute.Admin },
                        )
                        is ConsoleRoute.Admin -> AdminScreen(core = core, showMessage = showMessage)
                    }
                }
            }
        }
    }
}

@Composable
private fun moduleScreensTitle(moduleId: String): String = when (moduleId) {
    "deviceinfo" -> stringResource(R.string.console_module_deviceinfo)
    "notifyshortcut" -> stringResource(R.string.console_module_notifyshortcut)
    "floatingwindow" -> stringResource(R.string.console_module_floatingwindow)
    "timeterminal" -> stringResource(R.string.console_module_timeterminal)
    else -> moduleId
}

@Composable
private fun HomeScreen(
    core: ConsoleCore,
    onOpenDetail: (String) -> Unit,
    onOpenModule: (String) -> Unit,
    showMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val failedMsg = stringResource(R.string.console_failed_generic)
    var rows by remember { mutableStateOf<List<ModuleRow>>(emptyList()) }
    var snap by remember { mutableStateOf<DeviceInfoSnapshot?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            try {
                rows = core.registry.list(ModuleFilter(includeHidden = false)).map {
                    ModuleRow(it, core.registry.getState(it.id))
                }
                snap = try {
                    core.deviceInfo.snapshot()
                } catch (_: Throwable) {
                    null
                }
            } catch (_: Throwable) {
            }
            delay(1000L)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Card {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(
                        stringResource(R.string.console_home_backends),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val shi = snap?.shizuku
                    val dh = snap?.dhizuku
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        StatusLabel(
                            color = if (shi?.binderAlive == true) successColor() else MaterialTheme.colorScheme.outline,
                            text = "Shizuku " + if (shi?.binderAlive == true) {
                                stringResource(R.string.console_home_connected)
                            } else {
                                stringResource(R.string.console_home_not_activated)
                            },
                        )
                        StatusLabel(
                            color = if (dh?.deviceOwnerActive == true) successColor() else MaterialTheme.colorScheme.outline,
                            text = "Dhizuku " + if (dh?.deviceOwnerActive == true) {
                                stringResource(R.string.console_home_connected)
                            } else {
                                stringResource(R.string.console_home_not_activated)
                            },
                        )
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth().clickable { onOpenModule("deviceinfo") }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Extension, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(R.string.console_home_device_panel),
                        modifier = Modifier.weight(1f),
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        if (rows.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.console_home_no_modules),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(8.dp),
                )
            }
        }

        items(rows, key = { it.manifest.id }) { row ->
            val m = row.manifest
            Card(modifier = Modifier.fillMaxWidth().clickable { onOpenDetail(m.id) }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(m.name, fontWeight = FontWeight.Medium)
                        Text(
                            "${m.id} · v${m.version}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        StatusLabel(stateColor(row.state), stateLabel(row.state))
                    }
                    val action: Pair<String, suspend () -> String?>? = when (row.state) {
                        ModuleState.RUNNING -> stringResource(R.string.console_btn_stop) to {
                            val r = core.stop(m.id)
                            if (r is StopResult.Stopped) null else failedMsg
                        }
                        ModuleState.ENABLED, ModuleState.STOPPED -> stringResource(R.string.console_btn_start) to {
                            val r = core.start(m.id)
                            if (r is StartResult.Started) null else failedMsg
                        }
                        ModuleState.DISABLED -> stringResource(R.string.console_btn_enable) to {
                            if (core.enable(m.id)) null else failedMsg
                        }
                        else -> null
                    }
                    if (action != null) {
                        ConsoleButton(
                            text = action.first,
                            filled = false,
                            onClick = {
                                scope.launch {
                                    val err = action.second()
                                    if (err != null) showMessage(err)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModuleDetailScreen(
    core: ConsoleCore,
    moduleId: String,
    onOpenModule: (String) -> Unit,
    showMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val startedMsg = stringResource(R.string.console_running_success)
    val stoppedMsg = stringResource(R.string.console_stopped_success)
    val disabledMsg = stringResource(R.string.console_disabled_success)
    val uninstalledMsg = stringResource(R.string.console_uninstalled_success)
    val failedMsg = stringResource(R.string.console_failed_generic)
    var manifest by remember { mutableStateOf<ModuleManifest?>(null) }
    var state by remember { mutableStateOf(ModuleState.UNKNOWN) }
    var granted by remember { mutableStateOf<Set<Capability>>(emptySet()) }
    var busy by remember { mutableStateOf(false) }
    var showDisableConfirm by remember { mutableStateOf(false) }
    var showUninstall by remember { mutableStateOf(false) }

    suspend fun reload() {
        val m = core.registry.get(moduleId)
        manifest = m
        state = core.registry.getState(moduleId)
        granted = m?.capabilities?.filter { core.policy.isGranted(moduleId, it) }?.toSet() ?: emptySet()
    }

    LaunchedEffect(moduleId) {
        while (true) {
            try {
                reload()
            } catch (_: Throwable) {
            }
            delay(1000L)
        }
    }

    fun run(block: suspend () -> String?) {
        scope.launch {
            busy = true
            try {
                val err = block()
                if (err != null) showMessage(err)
            } catch (t: Throwable) {
                showMessage(t.message ?: failedMsg)
            } finally {
                busy = false
                reload()
            }
        }
    }

    fun exportData(): Boolean {
        return try {
            val src = File(core.modulesDir, "$moduleId/data")
            val dst = File(core.appContext.filesDir, "exports/$moduleId-data")
            if (dst.exists()) dst.deleteRecursively()
            dst.parentFile?.mkdirs()
            if (src.exists()) src.copyRecursively(dst, overwrite = true) else dst.mkdirs()
            true
        } catch (_: Throwable) {
            false
        }
    }

    val m = manifest
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (m == null) {
            Text(stringResource(R.string.console_home_loading))
            return@Column
        }
        Card {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(m.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Text(
                    m.packageName,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                StatusLabel(stateColor(state), stateLabel(state))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        "${stringResource(R.string.console_detail_version)} ${m.version}",
                        fontSize = 12.sp,
                    )
                    Text(
                        "${stringResource(R.string.console_detail_runtime)} ${m.runtime.wire}",
                        fontSize = 12.sp,
                    )
                }
                if (m.runtime == ModuleRuntimeType.SHADOW) {
                    Text(
                        stringResource(R.string.console_detail_trusted),
                        fontSize = 12.sp,
                        color = warnColor(),
                    )
                }
                if (m.runtime == ModuleRuntimeType.BUILTIN) {
                    Text(
                        stringResource(R.string.console_detail_builtin_note),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Card {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    stringResource(R.string.console_detail_capabilities),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                for (c in m.capabilities) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(c.id, fontFamily = FontFamily.Monospace, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(
                            if (c in granted) stringResource(R.string.console_detail_granted)
                            else stringResource(R.string.console_detail_denied),
                            fontSize = 12.sp,
                            color = if (c in granted) successColor() else errorColor(),
                        )
                    }
                }
                if (m.capabilities.isEmpty()) {
                    Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.console_detail_permissions),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                for (p in m.permissions) {
                    Text(
                        p,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
                if (m.permissions.isEmpty()) {
                    Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (state) {
                ModuleState.RUNNING -> ConsoleButton(
                    text = stringResource(R.string.console_btn_stop),
                    loading = busy,
                    onClick = {
                        run {
                            val r = core.stop(moduleId)
                            if (r is StopResult.Stopped) stoppedMsg else failedMsg
                        }
                    },
                )
                ModuleState.ENABLED, ModuleState.STOPPED -> ConsoleButton(
                    text = stringResource(R.string.console_btn_start),
                    loading = busy,
                    onClick = {
                        run {
                            val r = core.start(moduleId)
                            if (r is StartResult.Started) startedMsg else failedMsg
                        }
                    },
                )
                ModuleState.DISABLED -> ConsoleButton(
                    text = stringResource(R.string.console_btn_enable),
                    onClick = { run { if (core.enable(moduleId)) null else failedMsg } },
                )
                else -> Unit
            }
            if (state == ModuleState.RUNNING || state == ModuleState.ENABLED || state == ModuleState.STOPPED) {
                ConsoleButton(
                    text = stringResource(R.string.console_btn_disable),
                    filled = false,
                    enabled = !busy,
                    onClick = { showDisableConfirm = true },
                )
            }
            if (m.runtime != ModuleRuntimeType.BUILTIN && state != ModuleState.UNINSTALLING) {
                ConsoleButton(
                    text = stringResource(R.string.console_btn_uninstall),
                    filled = false,
                    enabled = !busy,
                    onClick = { showUninstall = true },
                )
            }
        }

        val hasScreen = moduleId in setOf("deviceinfo", "notifyshortcut", "floatingwindow", "timeterminal")
        if (hasScreen && (state == ModuleState.ENABLED || state == ModuleState.RUNNING)) {
            val screenName = when (moduleId) {
                "deviceinfo" -> stringResource(R.string.console_module_deviceinfo)
                "notifyshortcut" -> stringResource(R.string.console_module_notifyshortcut)
                "floatingwindow" -> stringResource(R.string.console_module_floatingwindow)
                "timeterminal" -> stringResource(R.string.console_module_timeterminal)
                else -> moduleId
            }
            ConsoleButton(
                text = screenName,
                filled = false,
                onClick = { onOpenModule(moduleId) },
            )
        }
    }

    if (showDisableConfirm) {
        AlertDialog(
            onDismissRequest = { showDisableConfirm = false },
            title = { Text(stringResource(R.string.console_disable_title)) },
            text = { Text(stringResource(R.string.console_btn_disable) + " " + moduleId) },
            confirmButton = {
                TextButton(onClick = {
                    showDisableConfirm = false
                    run {
                        if (core.disable(moduleId)) disabledMsg
                        else failedMsg
                    }
                }) { Text(stringResource(R.string.console_btn_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showDisableConfirm = false }) {
                    Text(stringResource(R.string.console_btn_cancel))
                }
            },
        )
    }

    if (showUninstall) {
        AlertDialog(
            onDismissRequest = { showUninstall = false },
            title = { Text(stringResource(R.string.console_uninstall_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.console_uninstall_msg))
                    TextButton(onClick = {
                        showUninstall = false
                        run {
                            val ok = withContext(Dispatchers.IO) { exportData() }
                            val r = core.uninstall(moduleId, keepData = true)
                            if (r is UninstallResult.Uninstalled) {
                                if (ok) uninstalledMsg else failedMsg
                            } else failedMsg
                        }
                    }) { Text(stringResource(R.string.console_btn_export_data)) }
                    TextButton(onClick = {
                        showUninstall = false
                        run {
                            val r = core.uninstall(moduleId, keepData = true)
                            if (r is UninstallResult.Uninstalled) uninstalledMsg else failedMsg
                        }
                    }) { Text(stringResource(R.string.console_btn_keep_data)) }
                    TextButton(onClick = {
                        showUninstall = false
                        run {
                            val r = core.uninstall(moduleId, keepData = false)
                            if (r is UninstallResult.Uninstalled) uninstalledMsg else failedMsg
                        }
                    }) { Text(stringResource(R.string.console_btn_erase)) }
                    TextButton(onClick = { showUninstall = false }) {
                        Text(stringResource(R.string.console_btn_cancel))
                    }
                }
            },
            confirmButton = {},
            dismissButton = {},
        )
    }
}

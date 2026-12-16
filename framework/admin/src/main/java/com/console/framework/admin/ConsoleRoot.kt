package com.console.framework.admin

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.filled.Refresh
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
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
    val scanDoneMsg = stringResource(R.string.console_scan_done)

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
                            } else if (route is ConsoleRoute.Home) {
                                IconButton(onClick = {
                                    onScanModules()
                                    showMessage(scanDoneMsg)
                                }) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = stringResource(R.string.console_scan_title),
                                    )
                                }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    core: ConsoleCore,
    onOpenDetail: (String) -> Unit,
    onOpenModule: (String) -> Unit,
    showMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val failedMsg = stringResource(R.string.console_failed_generic)
    val disabledHint = stringResource(R.string.console_module_disabled_hint)
    var rows by remember { mutableStateOf<List<ModuleRow>>(emptyList()) }
    var snap by remember { mutableStateOf<DeviceInfoSnapshot?>(null) }

    // 模块状态 1s 刷新；设备快照 3s 刷新，降低高频轮询开销
    LaunchedEffect(Unit) {
        while (true) {
            try {
                rows = core.registry.list(ModuleFilter(includeHidden = false)).map {
                    ModuleRow(it, core.registry.getState(it.id))
                }
            } catch (_: Throwable) {
            }
            delay(1000L)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            snap = try { core.deviceInfo.snapshot() } catch (_: Throwable) { null }
            delay(3000L)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // ── 渐变 Header 卡片 ───────────────────────────────────────────────
        item {
            val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            Box(
                modifier = Modifier.fillMaxWidth()
                    .background(
                        if (dark) ConsoleTokens.headerGradientDark()
                        else ConsoleTokens.headerGradientLight()
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val shi = snap?.shizuku
                    val dh  = snap?.dhizuku
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusChip(
                            color = if (shi?.binderAlive == true) successColor() else MaterialTheme.colorScheme.outline,
                            label = "Shizuku · " + if (shi?.binderAlive == true)
                                stringResource(R.string.console_home_connected)
                            else stringResource(R.string.console_home_not_activated),
                        )
                        StatusChip(
                            color = if (dh?.deviceOwnerActive == true) successColor() else MaterialTheme.colorScheme.outline,
                            label = "Dhizuku · " + if (dh?.deviceOwnerActive == true)
                                stringResource(R.string.console_home_connected)
                            else stringResource(R.string.console_home_not_activated),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ModuleRingChart(rows = rows, modifier = Modifier.size(72.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            val total   = rows.size
                            val running = rows.count { it.state == ModuleState.RUNNING }
                            val stopped = rows.count { it.state == ModuleState.STOPPED || it.state == ModuleState.ENABLED }
                            val disabled= rows.count { it.state == ModuleState.DISABLED }
                            MiniStat("运行中", running.toString(), successColor())
                            MiniStat("已停止", stopped.toString(), MaterialTheme.colorScheme.onSurfaceVariant)
                            MiniStat("已禁用", disabled.toString(), warnColor())
                            MiniStat("合计",   total.toString(),   MaterialTheme.colorScheme.primary)
                        }
                        snap?.let { s ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ArcGauge(
                                    value = s.battery.level / 100f,
                                    color = when {
                                        s.battery.level > 60 -> successColor()
                                        s.battery.level > 20 -> warnColor()
                                        else -> errorColor()
                                    },
                                    label = "${s.battery.level}%",
                                    sublabel = "电",
                                    modifier = Modifier.size(44.dp),
                                )
                                val memUsed = if (s.hardware.memTotal > 0)
                                    1f - s.hardware.memAvailable.toFloat() / s.hardware.memTotal else 0f
                                ArcGauge(
                                    value = memUsed,
                                    color = accentColor(),
                                    label = "${(memUsed * 100).toInt()}%",
                                    sublabel = "RAM",
                                    modifier = Modifier.size(44.dp),
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp)
        }

        // ── 设备面板入口 ───────────────────────────────────────────────────
        item {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                elevation = CardDefaults.cardElevation(0.dp),
                onClick = { onOpenModule("deviceinfo") },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Default.Dashboard, null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.console_home_device_panel),
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f))
                    Icon(Icons.Default.ChevronRight, null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp))
                }
            }
        }

        // ── 模块列表区标题 ─────────────────────────────────────────────────
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(3.dp, 14.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary))
                Spacer(Modifier.width(7.dp))
                Text(
                    stringResource(R.string.console_home_modules_section),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${rows.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (rows.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.Extension, null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp))
                        Text(stringResource(R.string.console_home_no_modules),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        items(rows, key = { it.manifest.id }) { row ->
            val m = row.manifest
            val isDisabled = row.state == ModuleState.DISABLED || row.state == ModuleState.REMOVED
            val isRunning = row.state == ModuleState.RUNNING
            var pressed by remember { mutableStateOf(false) }
            val scale by animateFloatAsState(if (pressed) 0.97f else 1f,
                spring(Spring.DampingRatioMediumBouncy), label = "card_scale")
            val cardAlpha by animateFloatAsState(if (isDisabled) 0.55f else 1f, label = "card_alpha")

            Card(
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale; alpha = cardAlpha },
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(1.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
                        .pointerInput(m.id, row.state) {
                            detectTapGestures(
                                onTap = {
                                    pressed = true
                                    haptic.performHapticFeedback(
                                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    if (isDisabled) showMessage(disabledHint) else onOpenModule(m.id)
                                },
                                onLongPress = {
                                    haptic.performHapticFeedback(
                                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    onOpenDetail(m.id)
                                },
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 左侧状态色条
                    Box(
                        Modifier.width(5.dp).fillMaxHeight()
                            .background(
                                if (isDisabled) MaterialTheme.colorScheme.outlineVariant
                                else stateColor(row.state)
                            )
                    )
                    // 模块图标
                    Box(
                        modifier = Modifier.padding(start = 12.dp)
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isDisabled) MaterialTheme.colorScheme.surfaceVariant
                                else MaterialTheme.colorScheme.primaryContainer
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            m.name.take(1).uppercase(),
                            color = if (isDisabled) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(m.name, fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium)
                            StatusChip(stateColor(row.state), stateLabel(row.state))
                        }
                        Text(
                            "${m.id} · v${m.version}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (isDisabled) {
                            Text(
                                disabledHint,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            )
                        }
                    }
                    // 运行中：右侧停止按钮
                    if (isRunning) {
                        FilledTonalButton(
                            onClick = {
                                haptic.performHapticFeedback(
                                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                scope.launch { core.stop(m.id) }
                            },
                            modifier = Modifier.padding(end = 12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(stringResource(R.string.console_btn_stop),
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                LaunchedEffect(pressed) { if (pressed) { delay(150); pressed = false } }
            }
        }
    }
}

// ── 模块状态环形图（Canvas 自绘）────────────────────────────────────────────
@Composable
private fun ModuleRingChart(rows: List<ModuleRow>, modifier: Modifier = Modifier) {
    val running  = rows.count { it.state == ModuleState.RUNNING }
    val stopped  = rows.count { it.state == ModuleState.STOPPED || it.state == ModuleState.ENABLED }
    val disabled = rows.count { it.state == ModuleState.DISABLED }
    val total    = rows.size.coerceAtLeast(1).toFloat()
    val c1 = successColor(); val c2 = MaterialTheme.colorScheme.outlineVariant
    val c3 = warnColor();    val bg = MaterialTheme.colorScheme.surfaceVariant
    val c1Argb = c1.toArgb()
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width; val h = size.height
        val stroke = size.minDimension * 0.14f
        val inset = stroke / 2f
        val topLeft = Offset(inset, inset)
        val arcSize = Size(w - inset * 2f, h - inset * 2f)
        drawArc(bg, 0f, 360f, false, topLeft, arcSize,
            style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
        var angle = -90f
        fun arc(count: Int, arcColor: Color) {
            if (count <= 0) return
            val sweep = 360f * count / total
            drawArc(arcColor, angle, sweep, false, topLeft, arcSize,
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round))
            angle += sweep
        }
        arc(running, c1); arc(stopped, c2); arc(disabled, c3)
        val textPaint = android.graphics.Paint().apply {
            textSize = size.minDimension * 0.26f
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
            color = c1Argb
        }
        drawContext.canvas.nativeCanvas.drawText(
            "$running", w / 2f, h / 2f + textPaint.textSize * 0.35f, textPaint
        )
    }
}

// ── 半圆仪表盘 ──────────────────────────────────────────────────────────────
@Composable
private fun ArcGauge(value: Float, color: Color, label: String, sublabel: String, modifier: Modifier = Modifier) {
    val animValue by animateFloatAsState(value.coerceIn(0f, 1f), tween(600), label = "gauge")
    val bg = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    Box(modifier, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val stroke = size.minDimension * 0.13f
            val inset = stroke / 2f
            val topLeft = Offset(inset, inset)
            val arcSize = Size(w - inset * 2f, h - inset * 2f)
            drawArc(bg, -210f, 240f, false, topLeft, arcSize,
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
            drawArc(color, -210f, 240f * animValue, false, topLeft, arcSize,
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold, color = color, fontSize = 11.sp)
            Text(sublabel, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(6.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold, color = color)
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
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val startedMsg = stringResource(R.string.console_running_success)
    val stoppedMsg = stringResource(R.string.console_stopped_success)
    val disabledMsg = stringResource(R.string.console_disabled_success)
    val uninstalledMsg = stringResource(R.string.console_uninstalled_success)
    val failedMsg = stringResource(R.string.console_failed_generic)
    val cacheClearedMsg = stringResource(R.string.console_detail_cache_cleared)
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
            delay(1500L)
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

    fun clearCache() {
        scope.launch {
            busy = true
            try {
                withContext(Dispatchers.IO) {
                    File(core.appContext.filesDir, "modules/$moduleId/data/cache").deleteRecursively()
                    File(core.appContext.cacheDir, "modules/$moduleId").deleteRecursively()
                }
                showMessage(cacheClearedMsg)
            } catch (_: Throwable) {
                showMessage(failedMsg)
            } finally {
                busy = false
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

    fun openSystemAppInfo() {
        try {
            val pkg = manifest?.packageName ?: return
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", pkg, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Throwable) {
            showMessage(failedMsg)
        }
    }

    val m = manifest
    if (m == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.console_home_loading))
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ── 模块身份卡 ─────────────────────────────────────────────────
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(2.dp),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().height(5.dp).background(stateColor(state)))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        Modifier.size(52.dp).clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            m.name.take(1).uppercase(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(m.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        StatusChip(stateColor(state), stateLabel(state))
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    DetailInfoRow("包名", m.packageName, mono = true)
                    DetailInfoRow("版本", "v${m.version}")
                    DetailInfoRow("运行时", m.runtime.wire)
                    DetailInfoRow("ID", m.id, mono = true)
                    if (m.runtime == ModuleRuntimeType.SHADOW) {
                        DetailInfoRow("信任级别", stringResource(R.string.console_detail_trusted), warn = true)
                    }
                    if (m.runtime == ModuleRuntimeType.BUILTIN) {
                        DetailInfoRow("说明", stringResource(R.string.console_detail_builtin_note))
                    }
                }
            }
        }

        // ── 操作区 ─────────────────────────────────────────────────────
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(1.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SectionHeader(stringResource(R.string.console_detail_actions))
                when (state) {
                    ModuleState.RUNNING -> PrimaryButton(
                        text = stringResource(R.string.console_btn_stop),
                        loading = busy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            haptic.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            run {
                                val r = core.stop(moduleId)
                                if (r is StopResult.Stopped) stoppedMsg else failedMsg
                            }
                        },
                    )
                    ModuleState.DISABLED -> PrimaryButton(
                        text = stringResource(R.string.console_btn_reenable),
                        loading = busy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            run {
                                if (core.enable(moduleId)) {
                                    val r = core.start(moduleId)
                                    if (r is StartResult.Started) startedMsg else failedMsg
                                } else failedMsg
                            }
                        },
                    )
                    ModuleState.ENABLED, ModuleState.STOPPED,
                    ModuleState.VERIFIED, ModuleState.INSTALLED -> PrimaryButton(
                        text = stringResource(R.string.console_btn_start),
                        loading = busy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            haptic.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            run {
                                val r = core.start(moduleId)
                                if (r is StartResult.Started) startedMsg else failedMsg
                            }
                        },
                    )
                    else -> Unit
                }
                if (state != ModuleState.DISABLED && state != ModuleState.UNKNOWN) {
                    SecondaryButton(
                        text = stringResource(R.string.console_detail_open_ui),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                        onClick = { onOpenModule(moduleId) },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state == ModuleState.RUNNING || state == ModuleState.ENABLED || state == ModuleState.STOPPED) {
                        SecondaryButton(
                            text = stringResource(R.string.console_btn_disable),
                            modifier = Modifier.weight(1f),
                            enabled = !busy,
                            onClick = { showDisableConfirm = true },
                        )
                    }
                    SecondaryButton(
                        text = stringResource(R.string.console_detail_cache_clear),
                        modifier = Modifier.weight(1f),
                        enabled = !busy,
                        onClick = { clearCache() },
                    )
                }
                if (m.runtime == ModuleRuntimeType.EXTERNAL_APK) {
                    DangerButton(
                        text = stringResource(R.string.console_detail_app_info),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                        onClick = { openSystemAppInfo() },
                    )
                } else if (m.runtime != ModuleRuntimeType.BUILTIN && state != ModuleState.UNINSTALLING) {
                    DangerButton(
                        text = stringResource(R.string.console_btn_uninstall),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                        onClick = { showUninstall = true },
                    )
                }
            }
        }

        // ── 能力与权限 ─────────────────────────────────────────────────
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(1.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                SectionHeader(stringResource(R.string.console_detail_capabilities))
                if (m.capabilities.isEmpty()) {
                    Text(
                        stringResource(R.string.console_none),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    m.capabilities.forEach { c ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(6.dp).clip(RoundedCornerShape(2.dp))
                                    .background(if (c in granted) successColor() else errorColor())
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                c.id,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                if (c in granted) stringResource(R.string.console_detail_granted)
                                else stringResource(R.string.console_detail_denied),
                                fontSize = 12.sp,
                                color = if (c in granted) successColor() else errorColor(),
                            )
                        }
                    }
                }
                if (m.permissions.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    SectionHeader(stringResource(R.string.console_detail_permissions))
                    m.permissions.forEach { perm ->
                        Text(
                            perm,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 1.dp),
                        )
                    }
                }
            }
        }
    }

    if (showDisableConfirm) {
        AlertDialog(
            onDismissRequest = { showDisableConfirm = false },
            title = { Text(stringResource(R.string.console_disable_title)) },
            text = { Text(stringResource(R.string.console_btn_disable) + " " + m.name) },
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

@Composable
private fun DetailInfoRow(label: String, value: String, mono: Boolean = false, warn: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(72.dp),
        )
        Text(
            value,
            style = if (mono) MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    else MaterialTheme.typography.bodySmall,
            color = if (warn) warnColor() else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

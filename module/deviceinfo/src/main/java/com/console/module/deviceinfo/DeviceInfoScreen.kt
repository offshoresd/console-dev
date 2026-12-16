package com.console.module.deviceinfo

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.console.framework.api.DeviceInfoProvider
import com.console.framework.api.DeviceInfoSnapshot
import com.console.framework.api.PermissionGrant
import kotlinx.coroutines.*
import java.util.Locale

// ── 内部数据模型 ──────────────────────────────────────────────────────────────
private data class Field(val label: String, val value: String, val clickableUrl: String? = null)
private data class Group(
    val key: String,
    val title: String,
    val fields: List<Field>,
    val note: String? = null,
    val statusLabel: String? = null,
    val statusColor: Color? = null,
    val icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Default.Info,
)

private fun fmtBytes(b: Long): String =
    if (b <= 0) "—" else String.format(Locale.US, "%.1f GB", b / 1_073_741_824.0)

// ── 主屏 ─────────────────────────────────────────────────────────────────────
@Composable
fun DeviceInfoScreen(provider: DeviceInfoProvider, modifier: Modifier = Modifier) {
    val context   = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptic    = LocalHapticFeedback.current
    val copiedLabel = stringResource(R.string.deviceinfo_copied)
    var snapshot  by remember { mutableStateOf<DeviceInfoSnapshot?>(null) }
    var error     by remember { mutableStateOf<String?>(null) }
    var loading   by remember { mutableStateOf(true) }
    var showFp    by remember { mutableStateOf(false) }
    val collapsed = remember { mutableStateMapOf<String, Boolean>() }
    val scope     = rememberCoroutineScope()

    fun refreshOnce() { scope.launch {
        loading = true
        try { snapshot = provider.snapshot(); error = null }
        catch (t: Throwable) { error = t.message ?: t.javaClass.simpleName }
        finally { loading = false }
    } }

    LaunchedEffect(Unit) {
        while (isActive) {
            try { snapshot = provider.snapshot(); error = null }
            catch (t: Throwable) { if (snapshot == null) error = t.message ?: t.javaClass.simpleName }
            loading = false
            delay(1000L)
        }
    }

    val groups = snapshot?.let { buildGroups(it, showFp) } ?: emptyList()
    val s = snapshot

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // ── 顶部工具栏 ──────────────────────────────────────────────────────
        item {
            Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (s?.stale == true) {
                        Icon(Icons.Default.Warning, null,
                            tint = Color(0xFFF9AB00), modifier = Modifier.size(16.dp))
                    }
                    Text(
                        stringResource(R.string.deviceinfo_title),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    // 指纹开关
                    FilterChip(
                        selected = showFp,
                        onClick = { showFp = !showFp },
                        label = { Text(stringResource(R.string.deviceinfo_fp_show),
                            style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(Icons.Default.Fingerprint, null, Modifier.size(14.dp))
                        },
                    )
                    // 刷新按钮（带旋转动画）
                    var refreshing by remember { mutableStateOf(false) }
                    val angle by animateFloatAsState(
                        if (refreshing) 360f else 0f,
                        animationSpec = tween(500), label = "rotate"
                    )
                    IconButton(onClick = {
                        refreshing = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        refreshOnce()
                        scope.launch { delay(600); refreshing = false }
                    }) {
                        Icon(Icons.Default.Refresh, null,
                            modifier = Modifier.graphicsLayer { rotationZ = angle })
                    }
                }
            }
        }

        // ── 加载 / 错误态 ──────────────────────────────────────────────────
        if (snapshot == null && loading) {
            item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.deviceinfo_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (error != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Row(Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ErrorOutline, null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.deviceinfo_failed) + ": $error",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f))
                        TextButton(onClick = { refreshOnce() }) {
                            Text(stringResource(R.string.deviceinfo_refresh))
                        }
                    }
                }
            }
        }

        // ── 关键指标快览卡片行 ─────────────────────────────────────────────
        if (s != null) {
            item {
                MetricRow(snapshot = s, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }

        // ── 分组卡片 ───────────────────────────────────────────────────────
        items(groups, key = { it.key }) { g ->
            val isCollapsed = collapsed[g.key] != false  // 默认折叠
            GroupCard(
                group = g,
                collapsed = isCollapsed,
                onToggle = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    collapsed[g.key] = !isCollapsed
                },
                onCopy = { value ->
                    clipboard.setText(AnnotatedString(value))
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    Toast.makeText(context, copiedLabel, Toast.LENGTH_SHORT).show()
                },
                onLink = { url ->
                    try {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (_: Exception) {}
                },
            )
        }
    }
}

// ── 顶部关键指标快览 ──────────────────────────────────────────────────────────
@Composable
private fun MetricRow(snapshot: DeviceInfoSnapshot, modifier: Modifier = Modifier) {
    val s = snapshot
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MetricCard(
            icon = Icons.Default.BatteryChargingFull,
            value = "${s.battery.level}%",
            label = stringResource(R.string.deviceinfo_battery),
            color = when {
                s.battery.level > 60 -> Color(0xFF188038)
                s.battery.level > 20 -> Color(0xFFF9AB00)
                else -> Color(0xFFD93025)
            },
            modifier = Modifier.weight(1f),
        )
        MetricCard(
            icon = Icons.Default.Memory,
            value = fmtBytes(s.hardware.memAvailable),
            label = stringResource(R.string.deviceinfo_mem_avail),
            color = Color(0xFF1A73E8),
            modifier = Modifier.weight(1f),
        )
        MetricCard(
            icon = Icons.Default.Storage,
            value = fmtBytes(s.storage.availableBytes),
            label = stringResource(R.string.deviceinfo_storage_avail),
            color = Color(0xFF7B1FA2),
            modifier = Modifier.weight(1f),
        )
        MetricCard(
            icon = Icons.Default.Android,
            value = "API ${s.system.sdkInt}",
            label = "Android ${s.system.androidVersion}",
            color = Color(0xFF34A853),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MetricCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.08f)),
        elevation = CardDefaults.cardElevation(0.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
            Text(value, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1)
        }
    }
}

// ── 分组折叠卡片 ──────────────────────────────────────────────────────────────
@Composable
private fun GroupCard(
    group: Group,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onCopy: (String) -> Unit,
    onLink: (String) -> Unit,
) {
    val animColor by animateColorAsState(
        if (!collapsed) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        else Color.Transparent,
        label = "header_bg"
    )
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp),
    ) {
        Column {
            // 组标题行
            Row(
                modifier = Modifier.fillMaxWidth()
                    .background(animColor, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .clickable { onToggle() }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(group.icon, null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(group.title, fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f))
                group.statusLabel?.let { label ->
                    val chipColor = group.statusColor ?: MaterialTheme.colorScheme.primary
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(chipColor.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(chipColor))
                        Text(label, fontSize = 11.sp, color = chipColor,
                            style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.width(8.dp))
                }
                AnimatedContent(
                    targetState = collapsed,
                    transitionSpec = {
                        fadeIn() togetherWith fadeOut()
                    },
                    label = "arrow",
                ) { c ->
                    Icon(
                        if (c) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                        null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // 展开内容
            AnimatedVisibility(
                visible = !collapsed,
                enter = expandVertically(spring(Spring.DampingRatioMediumBouncy)) + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    group.note?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFF9AB00),
                            modifier = Modifier.padding(bottom = 8.dp))
                    }
                    group.fields.forEachIndexed { i, f ->
                        if (i > 0) HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                        FieldRow(
                            field = f,
                            onCopy = { onCopy(f.value) },
                            onLink = { f.clickableUrl?.let { onLink(it) } },
                        )
                    }
                }
            }
        }
    }
}

// ── 字段行 ────────────────────────────────────────────────────────────────────
@Composable
private fun FieldRow(
    field: Field,
    onCopy: () -> Unit,
    onLink: () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "field_scale")
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                field.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (field.clickableUrl != null) {
                Text(
                    field.value,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onLink() },
                )
            } else {
                Text(
                    field.value,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        IconButton(
            onClick = {
                pressed = true
                onCopy()
            },
            modifier = Modifier.size(32.dp),
        ) {
            Icon(Icons.Default.ContentCopy, null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LaunchedEffect(pressed) {
            if (pressed) { delay(200); pressed = false }
        }
    }
}

// ── 分组数据构建 ──────────────────────────────────────────────────────────────
@Composable
private fun buildGroups(s: DeviceInfoSnapshot, showFp: Boolean): List<Group> {
    val mask = s.system.fingerprint.split("/").take(3).joinToString("/") + "/…"
    val fp   = if (showFp) s.system.fingerprint else mask

    val okColor   = Color(0xFF188038)
    val warnColor = Color(0xFFF9AB00)
    val idleColor = Color(0xFF9AA0A6)

    val shizukuOk = s.shizuku.binderAlive && s.shizuku.permission.name == "GRANTED"
    val dhizukuOk = s.dhizuku.deviceOwnerActive

    val permRows = buildList {
        for ((k, v) in s.permissions.runtime)  add(Field(k.substringAfterLast('.'), v.name))
        for ((k, v) in s.permissions.special)  add(Field(k, v.name))
        for ((k, v) in s.permissions.appOps)   add(Field(k, v.toString()))
    }

    return listOf(
        Group("device", stringResource(R.string.deviceinfo_group_device),
            icon = Icons.Default.PhoneAndroid,
            fields = listOf(
                Field("manufacturer", s.device.manufacturer),
                Field("brand", s.device.brand),
                Field("model", s.device.model),
                Field("device", s.device.device),
                Field("hardware", s.device.hardware),
            )),
        Group("system", stringResource(R.string.deviceinfo_group_system),
            icon = Icons.Default.Android,
            fields = listOf(
                Field("Android", s.system.androidVersion),
                Field("SDK", s.system.sdkInt.toString()),
                Field("securityPatch", s.system.securityPatch),
                Field("buildId", s.system.buildId),
                Field("buildType", s.system.buildType),
                Field("fingerprint", fp),
            )),
        Group("hardware", stringResource(R.string.deviceinfo_group_hardware),
            icon = Icons.Default.Memory,
            fields = listOf(
                Field("CPU ABI", s.hardware.cpuAbis.joinToString(", ")),
                Field("cores", s.hardware.coreCount.toString()),
                Field("RAM total", fmtBytes(s.hardware.memTotal)),
                Field("RAM avail", fmtBytes(s.hardware.memAvailable)),
                Field("kernel", s.hardware.kernelVersion),
            )),
        Group("storage", stringResource(R.string.deviceinfo_group_storage),
            icon = Icons.Default.Storage,
            fields = listOf(
                Field("total", fmtBytes(s.storage.totalBytes)),
                Field("available", fmtBytes(s.storage.availableBytes)),
            )),
        Group("battery", stringResource(R.string.deviceinfo_group_battery),
            icon = Icons.Default.BatteryChargingFull,
            fields = listOf(
                Field("level", "${s.battery.level}%"),
                Field("charging", s.battery.charging.toString()),
                Field("temperature", String.format(Locale.US, "%.1f °C", s.battery.temperature)),
                Field("voltage", "${s.battery.voltage} mV"),
            )),
        Group("display", stringResource(R.string.deviceinfo_group_display),
            icon = Icons.Default.Tv,
            fields = listOf(
                Field("resolution", "${s.display.width} × ${s.display.height}"),
                Field("density", "${s.display.densityDpi} dpi"),
                Field("refreshRate", String.format(Locale.US, "%.1f Hz", s.display.refreshRate)),
            )),
        Group("locale", stringResource(R.string.deviceinfo_group_locale),
            icon = Icons.Default.Language,
            fields = listOf(
                Field("language", s.locale.language),
                Field("country", s.locale.country),
                Field("timezone", s.locale.timeZoneId),
            )),
        Group("root", stringResource(R.string.deviceinfo_group_root),
            icon = Icons.Default.Security,
            note = stringResource(R.string.deviceinfo_root_note),
            statusLabel = if (s.rootStatus.detected) stringResource(R.string.deviceinfo_detected)
                          else stringResource(R.string.deviceinfo_not_detected),
            statusColor = if (s.rootStatus.detected) warnColor else idleColor,
            fields = listOf(
                Field("detected", s.rootStatus.detected.toString()),
                Field("method", s.rootStatus.method.name),
                Field("confidence", s.rootStatus.confidence.name),
                Field("hints", s.rootStatus.rawHints.joinToString(", ").ifEmpty { "—" }),
            )),
        Group("shizuku", "Shizuku",
            icon = Icons.Default.Terminal,
            statusLabel = if (shizukuOk) stringResource(R.string.deviceinfo_connected)
                          else stringResource(R.string.deviceinfo_not_activated),
            statusColor = if (shizukuOk) okColor else idleColor,
            fields = listOf(
                Field("installed", s.shizuku.installed.toString()),
                Field("version", s.shizuku.versionCode?.toString() ?: "—"),
                Field("binder", s.shizuku.binderAlive.toString()),
                Field("permission", s.shizuku.permission.name),
                Field("mode", s.shizuku.mode.name),
            )),
        Group("dhizuku", "Dhizuku",
            icon = Icons.Default.AdminPanelSettings,
            statusLabel = if (dhizukuOk) stringResource(R.string.deviceinfo_connected)
                          else stringResource(R.string.deviceinfo_not_activated),
            statusColor = if (dhizukuOk) okColor else idleColor,
            fields = listOf(
                Field("installed", s.dhizuku.installed.toString()),
                Field("version", s.dhizuku.versionCode?.toString() ?: "—"),
                Field("deviceOwner", s.dhizuku.deviceOwnerActive.toString()),
                Field("scopes", s.dhizuku.delegatedScopes.joinToString(", ").ifEmpty { "—" }),
            )),
        Group("permissions", stringResource(R.string.deviceinfo_group_permissions),
            icon = Icons.Default.Lock,
            fields = permRows),
        Group("console", stringResource(R.string.deviceinfo_group_console),
            icon = Icons.Default.Dashboard,
            fields = listOf(
                Field("modules", s.console.moduleCount.toString()),
                Field("policy", s.console.policyVersion),
                Field("killSwitch", s.console.killSwitch.toString()),
                Field("backends", s.console.backendMatrix.entries.joinToString(", ") {
                    "${it.key.wire}=${it.value}"
                }),
            )),
    )
}

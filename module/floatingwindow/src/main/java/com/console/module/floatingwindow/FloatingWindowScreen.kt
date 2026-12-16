package com.console.module.floatingwindow

import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloatingWindowScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val store = remember { FloatingWindowStore(context) }
    val commands = remember(context) { FloatingWindowCommands(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    // ── 状态 ────────────────────────────────────────────────────────────────
    var width     by remember { mutableFloatStateOf(store.widthDp().toFloat()) }
    var height    by remember { mutableFloatStateOf(store.heightDp().toFloat()) }
    var opacity   by remember { mutableFloatStateOf(store.opacity()) }
    var corner    by remember { mutableFloatStateOf(store.cornerRadius().toFloat()) }
    var shadow    by remember { mutableStateOf(store.showShadow()) }
    var doubleTap by remember { mutableStateOf(store.doubleTapMax()) }
    var permission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    val windowState by FloatingWindowService.windowState.collectAsState()
    val showing = windowState != FloatingWindowService.WindowState.HIDDEN
    var cards by remember { mutableStateOf(store.loadCards()) }
    var editingCard by remember { mutableStateOf<FloatingWindowStore.QuickCard?>(null) }
    var showCardEditor by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            permission = Settings.canDrawOverlays(context)
            delay(1500L)
        }
    }

    // ── 状态芯片颜色 ─────────────────────────────────────────────────────────
    val statusColor by animateColorAsState(
        when {
            !permission -> Color(0xFFF9AB00)
            windowState == FloatingWindowService.WindowState.MINIMIZED -> Color(0xFF8AB4F8)
            showing     -> Color(0xFF188038)
            else        -> Color(0xFF9AA0A6)
        }, label = "status_color"
    )
    val statusText = when {
        !permission -> stringResource(R.string.floatingwindow_permission_required)
        windowState == FloatingWindowService.WindowState.MINIMIZED -> stringResource(R.string.floatingwindow_status_minimized)
        showing     -> stringResource(R.string.floatingwindow_status_showing)
        else        -> stringResource(R.string.floatingwindow_status_hidden)
    }
    val statusIcon = when {
        !permission -> Icons.Default.Warning
        showing     -> Icons.Default.Visibility
        else        -> Icons.Default.VisibilityOff
    }

    fun showSnack(msg: String) = scope.launch { snackbar.showSnackbar(msg) }
    val savedMsg   = stringResource(R.string.floatingwindow_saved)
    val shownMsg   = stringResource(R.string.floatingwindow_shown)
    val hiddenMsg  = stringResource(R.string.floatingwindow_hidden)
    val failedMsg  = stringResource(R.string.floatingwindow_start_failed)

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
        Column(modifier.fillMaxSize().padding(pad)) {

            // ── 顶部状态栏 ─────────────────────────────────────────────────
            Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 状态芯片
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(statusColor.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(statusIcon, null, tint = statusColor, modifier = Modifier.size(14.dp))
                            Text(statusText, fontSize = 12.sp, color = statusColor,
                                style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.weight(1f))
                        // 显示/隐藏按钮（带弹跳动画）
                        var btnPressed by remember { mutableStateOf(false) }
                        val btnScale by animateFloatAsState(
                            if (btnPressed) 0.92f else 1f,
                            spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessHigh),
                            label = "btn_scale"
                        )
                        Row(
                            modifier = Modifier.scale(btnScale),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (showing) {
                                OutlinedButton(
                                    onClick = {
                                        btnPressed = true
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        commands.hide()
                                        showSnack(hiddenMsg)
                                        scope.launch { delay(100); btnPressed = false }
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Icon(Icons.Default.VisibilityOff, null, Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.floatingwindow_hide),
                                        style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            if (permission) {
                                Button(
                                    onClick = {
                                        btnPressed = true
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        val ok = commands.show(
                                            FloatingWindowConfig(
                                                widthDp = width.roundToInt(),
                                                heightDp = height.roundToInt(),
                                            )
                                        )
                                        showSnack(if (ok) shownMsg else failedMsg)
                                        scope.launch { delay(100); btnPressed = false }
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Icon(Icons.Default.Visibility, null, Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.floatingwindow_show),
                                        style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                    // 权限提示
                    AnimatedVisibility(!permission) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                stringResource(R.string.floatingwindow_permission_required),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFF9AB00),
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalButton(
                                onClick = {
                                    try { context.startActivity(commands.overlayPermissionIntent()) }
                                    catch (_: Exception) {}
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(8.dp),
                            ) { Text(stringResource(R.string.floatingwindow_grant),
                                style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
            }

            // ── 滚动内容区 ─────────────────────────────────────────────────
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {

                // ── 快捷卡片区 ─────────────────────────────────────────────
                SectionHeader(stringResource(R.string.floatingwindow_section_cards))
                Text(
                    stringResource(R.string.floatingwindow_cards_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(cards, key = { it.id }) { card ->
                        QuickCardChip(
                            card = card,
                            active = store.activeCardId() == card.id,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                store.setActiveCardId(card.id)
                            },
                            onEdit = { editingCard = card; showCardEditor = true },
                        )
                    }
                    if (cards.size < FloatingWindowStore.MAX_CARDS) {
                        item {
                            OutlinedIconButton(
                                onClick = {
                                    editingCard = null
                                    showCardEditor = true
                                },
                                modifier = Modifier.size(72.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Default.Add, null, Modifier.size(22.dp))
                            }
                        }
                    }
                }

                HorizontalDivider()

                // ── 窗口尺寸 ───────────────────────────────────────────────
                SectionHeader(stringResource(R.string.floatingwindow_section_size))
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(1.dp),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SliderRow(
                            label = stringResource(R.string.floatingwindow_width),
                            value = width, unit = "dp",
                            range = 160f..1024f,
                            onValueChange = { width = it },
                            onDone = { store.saveBounds(width.roundToInt(), height.roundToInt()); showSnack(savedMsg) },
                        )
                        SliderRow(
                            label = stringResource(R.string.floatingwindow_height),
                            value = height, unit = "dp",
                            range = 200f..2048f,
                            onValueChange = { height = it },
                            onDone = { store.saveBounds(width.roundToInt(), height.roundToInt()); showSnack(savedMsg) },
                        )
                    }
                }

                // ── 外观 ───────────────────────────────────────────────────
                SectionHeader(stringResource(R.string.floatingwindow_section_appearance))
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(1.dp),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SliderRow(
                            label = stringResource(R.string.floatingwindow_opacity),
                            value = opacity, unit = "%",
                            range = 0.3f..1f,
                            displayTransform = { (it * 100).roundToInt().toString() },
                            onValueChange = { opacity = it },
                            onDone = { store.setOpacity(opacity); showSnack(savedMsg) },
                        )
                        SliderRow(
                            label = stringResource(R.string.floatingwindow_corner),
                            value = corner, unit = "dp",
                            range = 0f..24f,
                            onValueChange = { corner = it },
                            onDone = { store.setCornerRadius(corner.roundToInt()); showSnack(savedMsg) },
                        )
                        SwitchRow(
                            label = stringResource(R.string.floatingwindow_shadow),
                            checked = shadow,
                            onCheckedChange = {
                                shadow = it
                                store.setShowShadow(it)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showSnack(savedMsg)
                            },
                        )
                        SwitchRow(
                            label = stringResource(R.string.floatingwindow_double_tap_max),
                            checked = doubleTap,
                            onCheckedChange = {
                                doubleTap = it
                                store.setDoubleTapMax(it)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showSnack(savedMsg)
                            },
                        )
                        TextButton(
                            onClick = {
                                width = 340f; height = 460f; opacity = 1f; corner = 0f; shadow = true
                                store.saveBounds(340, 460)
                                store.setOpacity(1f); store.setCornerRadius(0); store.setShowShadow(true)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showSnack(savedMsg)
                            },
                        ) {
                            Icon(Icons.Default.RestartAlt, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.floatingwindow_reset),
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }

    // ── 卡片编辑 Bottom Sheet ──────────────────────────────────────────────
    if (showCardEditor) {
        CardEditorSheet(
            initial = editingCard,
            onDismiss = { showCardEditor = false },
            onSave = { card ->
                showCardEditor = false
                val updated = if (editingCard != null)
                    cards.map { if (it.id == card.id) card else it }
                else cards + card
                cards = updated
                store.saveCards(updated)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                showSnack(savedMsg)
            },
            onDelete = { id ->
                showCardEditor = false
                val updated = cards.filter { it.id != id }
                cards = updated
                store.saveCards(updated)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                showSnack(savedMsg)
            },
        )
    }
}

// ── 快捷卡片芯片 ──────────────────────────────────────────────────────────────
@Composable
private fun QuickCardChip(
    card: FloatingWindowStore.QuickCard,
    active: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
) {
    val accent = remember(card.accentHex) {
        try { Color(android.graphics.Color.parseColor(card.accentHex)) }
        catch (_: Exception) { Color(0xFF1A73E8) }
    }
    val scale by animateFloatAsState(if (active) 1.05f else 1f, label = "card_scale")
    Card(
        modifier = Modifier.size(72.dp).scale(scale),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (active) accent.copy(alpha = 0.15f)
                             else MaterialTheme.colorScheme.surface,
        ),
        border = if (active) BorderStroke(1.5.dp, accent) else null,
        onClick = onClick,
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(card.icon, fontSize = 20.sp)
                Text(
                    card.title,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    color = if (active) accent else MaterialTheme.colorScheme.onSurface,
                )
            }
            // 长按编辑小点
            Box(
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                    .size(16.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onEdit() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Edit, null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(9.dp))
            }
        }
    }
}

// ── 卡片编辑 Sheet ─────────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardEditorSheet(
    initial: FloatingWindowStore.QuickCard?,
    onDismiss: () -> Unit,
    onSave: (FloatingWindowStore.QuickCard) -> Unit,
    onDelete: (String) -> Unit,
) {
    var title    by remember { mutableStateOf(initial?.title ?: "") }
    var subtitle by remember { mutableStateOf(initial?.subtitle ?: "") }
    var icon     by remember { mutableStateOf(initial?.icon ?: "⊡") }
    var accent   by remember { mutableStateOf(initial?.accentHex ?: "#1A73E8") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(if (initial != null) R.string.floatingwindow_card_edit
                               else R.string.floatingwindow_card_add),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            OutlinedTextField(
                value = title, onValueChange = { title = it.take(16) },
                label = { Text(stringResource(R.string.floatingwindow_card_title)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
            )
            OutlinedTextField(
                value = subtitle, onValueChange = { subtitle = it.take(32) },
                label = { Text(stringResource(R.string.floatingwindow_card_subtitle)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = icon, onValueChange = { if (it.length <= 2) icon = it },
                    label = { Text(stringResource(R.string.floatingwindow_card_icon)) },
                    singleLine = true, modifier = Modifier.width(90.dp),
                    shape = RoundedCornerShape(10.dp),
                )
                OutlinedTextField(
                    value = accent, onValueChange = { accent = it.take(7) },
                    label = { Text(stringResource(R.string.floatingwindow_card_accent)) },
                    singleLine = true, modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    trailingIcon = {
                        val c = try { Color(android.graphics.Color.parseColor(accent)) }
                                catch (_: Exception) { Color.Gray }
                        Box(Modifier.size(20.dp).clip(CircleShape).background(c))
                    },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (initial != null) {
                    OutlinedButton(
                        onClick = { onDelete(initial.id) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Default.DeleteOutline, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.floatingwindow_card_delete),
                            style = MaterialTheme.typography.labelMedium)
                    }
                }
                Button(
                    onClick = {
                        if (title.isNotBlank()) onSave(
                            FloatingWindowStore.QuickCard(
                                id        = initial?.id ?: "card_${System.currentTimeMillis()}",
                                title     = title.trim(),
                                subtitle  = subtitle.trim(),
                                icon      = icon.ifBlank { "⊡" },
                                accentHex = accent.ifBlank { "#1A73E8" },
                            )
                        )
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(stringResource(R.string.floatingwindow_card_save),
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

// ── 通用组件 ──────────────────────────────────────────────────────────────────
@Composable
private fun SliderRow(
    label: String,
    value: Float,
    unit: String,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onDone: () -> Unit,
    displayTransform: (Float) -> String = { it.roundToInt().toString() },
) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                "${displayTransform(value)} $unit",
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            onValueChangeFinished = onDone,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            thumbContent = if (checked) ({
                Icon(Icons.Default.Check, null, modifier = Modifier.size(12.dp))
            }) else null,
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(3.dp, 14.dp).clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 0.5.sp,
        )
    }
}

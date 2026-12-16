package com.console.module.notifyshortcut

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ── 排序模式 ──────────────────────────────────────────────────────────────────
private enum class SortMode { CUSTOM, AZ, ZA }

private data class AppItem(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotifyShortcutScreen(modifier: Modifier = Modifier) {
    val context    = LocalContext.current
    val store      = remember { ShortcutStore(context) }
    var entries    by remember { mutableStateOf(store.load()) }
    var permission by remember { mutableStateOf(ShortcutNotificationService.hasNotificationPermission(context)) }
    val running    by ShortcutNotificationService.running.collectAsState()
    var sortMode   by remember { mutableStateOf(SortMode.CUSTOM) }
    var query      by remember { mutableStateOf("") }
    var showPicker by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<NotificationShortcutEntry?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deletedLabel = stringResource(R.string.notifyshortcut_deleted)
    val undoLabel    = stringResource(R.string.notifyshortcut_undo)
    val startError   = stringResource(R.string.notifyshortcut_start_failed)

    val launchFail = stringResource(R.string.notifyshortcut_app_missing)
    fun launchApp(pkg: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) {
            scope.launch { snackbarHostState.showSnackbar(launchFail) }
            return
        }
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) {
            scope.launch { snackbarHostState.showSnackbar(launchFail) }
        }
    }

    // 权限 + 通知状态轮询
    LaunchedEffect(Unit) {
        while (true) {
            permission = ShortcutNotificationService.hasNotificationPermission(context)
            ShortcutNotificationService.refreshRunning(context)
            delay(2000L)
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permission = granted
        if (granted && entries.isNotEmpty())
            ShortcutNotificationService.requestStart(context, entries)
    }

    fun applyList(list: List<NotificationShortcutEntry>) {
        val n = store.normalize(list)
        store.save(n)
        entries = n
        if (n.isEmpty()) ShortcutNotificationService.requestStop(context)
        else ShortcutNotificationService.requestStart(context, n)
    }

    fun delete(target: NotificationShortcutEntry) {
        val before = entries
        applyList(entries.filterNot { it.packageName == target.packageName })
        scope.launch {
            val res = snackbarHostState.showSnackbar(deletedLabel, undoLabel, duration = SnackbarDuration.Short)
            if (res == SnackbarResult.ActionPerformed) applyList(before)
        }
    }

    fun move(from: Int, to: Int) {
        if (to !in entries.indices) return
        val list = entries.toMutableList().also { it.add(to, it.removeAt(from)) }
        applyList(list)
    }

    // 展示列表按排序过滤
    val displayEntries = remember(entries, sortMode, query) {
        val filtered = if (query.isBlank()) entries
                       else entries.filter { it.title.contains(query, ignoreCase = true) ||
                                             it.packageName.contains(query, ignoreCase = true) }
        when (sortMode) {
            SortMode.CUSTOM -> filtered
            SortMode.AZ     -> filtered.sortedBy { it.title.lowercase() }
            SortMode.ZA     -> filtered.sortedByDescending { it.title.lowercase() }
        }
    }

    // 状态颜色
    val statusColor = when {
        !permission -> Color(0xFFF9AB00)
        running     -> Color(0xFF188038)
        else        -> Color(0xFF9AA0A6)
    }
    val statusText = when {
        !permission -> stringResource(R.string.notifyshortcut_permission_missing)
        running     -> stringResource(R.string.notifyshortcut_running)
        else        -> stringResource(R.string.notifyshortcut_stopped)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (entries.size < ShortcutStore.MAX_ENTRIES) {
                ExtendedFloatingActionButton(
                    onClick = { showPicker = true },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.notifyshortcut_add)) },
                )
            }
        },
    ) { pad ->
        Column(
            modifier = modifier.fillMaxSize().padding(pad),
        ) {
            // ── 顶部状态栏 ─────────────────────────────────────────────────
            Surface(
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    // 状态行
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        // 状态芯片
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(statusColor.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(statusColor))
                            Text(statusText, fontSize = 12.sp, color = statusColor,
                                style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.weight(1f))
                        // 启停按钮
                        if (permission && entries.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = {
                                    if (running) ShortcutNotificationService.requestStop(context)
                                    else if (!ShortcutNotificationService.requestStart(context, entries))
                                        scope.launch { snackbarHostState.showSnackbar(startError) }
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    stringResource(if (running) R.string.notifyshortcut_stop else R.string.notifyshortcut_start),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }

                    // 权限提示
                    AnimatedVisibility(!permission) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null,
                                tint = Color(0xFFF9AB00), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.notifyshortcut_permission_missing),
                                fontSize = 12.sp,
                                color = Color(0xFFF9AB00),
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= 33)
                                        permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) { Text(stringResource(R.string.notifyshortcut_grant),
                                style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                }
            }

            // ── 搜索 + 排序工具栏 ──────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = {
                        Text(stringResource(R.string.notifyshortcut_search),
                            style = MaterialTheme.typography.bodySmall)
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null,
                            modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Close, contentDescription = null,
                                    modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    textStyle = MaterialTheme.typography.bodySmall,
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                )

                // 排序按钮组
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                ) {
                    SortMode.entries.forEach { mode ->
                        val selected = sortMode == mode
                        val icon = when (mode) {
                            SortMode.CUSTOM -> Icons.Default.DragIndicator
                            SortMode.AZ     -> Icons.Default.SortByAlpha
                            SortMode.ZA     -> Icons.Default.Sort
                        }
                        val label = when (mode) {
                            SortMode.CUSTOM -> "自定义"
                            SortMode.AZ     -> "A→Z"
                            SortMode.ZA     -> "Z→A"
                        }
                        Box(
                            modifier = Modifier
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                )
                                .clickable { sortMode = mode }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                icon, contentDescription = label,
                                tint = if (selected) MaterialTheme.colorScheme.primary
                                       else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // ── 条目列表 ───────────────────────────────────────────────────
            if (displayEntries.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Default.NotificationsNone, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp),
                        )
                        Text(
                            if (query.isNotEmpty()) stringResource(R.string.notifyshortcut_no_results)
                            else stringResource(R.string.notifyshortcut_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(displayEntries, key = { _, e -> e.packageName }) { index, e ->
                        val realIndex = entries.indexOfFirst { it.packageName == e.packageName }
                        EntryCard(
                            entry = e,
                            index = index,
                            isMain = realIndex == 0,
                            canMoveUp = sortMode == SortMode.CUSTOM && realIndex > 0,
                            canMoveDown = sortMode == SortMode.CUSTOM && realIndex < entries.lastIndex,
                            onMoveUp = { move(realIndex, realIndex - 1) },
                            onMoveDown = { move(realIndex, realIndex + 1) },
                            onDelete = { pendingDelete = e },
                            onLaunch = { launchApp(e.packageName) },
                        )
                    }
                }
            }
        }
    }

    // ── 确认删除对话框 ─────────────────────────────────────────────────────
    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null) },
            title = { Text(stringResource(R.string.notifyshortcut_confirm_delete)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(target.title, fontWeight = FontWeight.Medium)
                    Text(target.packageName,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(onClick = { pendingDelete = null; delete(target) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error)) {
                    Text(stringResource(R.string.notifyshortcut_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.notifyshortcut_cancel))
                }
            },
        )
    }

    // ── App 选择器 Bottom Sheet ────────────────────────────────────────────
    if (showPicker) {
        AppPickerSheet(
            excluded = entries.map { it.packageName }.toSet(),
            onDismiss = { showPicker = false },
            onPick = { pkg, label ->
                showPicker = false
                applyList(entries + NotificationShortcutEntry(
                    requestCode = entries.size,
                    packageName = pkg,
                    title = label,
                ))
            },
        )
    }
}

// ── 单条目卡面 ─────────────────────────────────────────────────────────────────
@Composable
private fun EntryCard(
    entry: NotificationShortcutEntry,
    index: Int,
    isMain: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
    onLaunch: () -> Unit,
) {
    val accentColor = if (isMain) MaterialTheme.colorScheme.primary
                     else MaterialTheme.colorScheme.secondary

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧序号徽章
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .fillMaxHeight()
                    .background(accentColor.copy(alpha = 0.08f))
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (isMain) "主" else "${index + 1}",
                    color = accentColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                )
            }

            // 内容区（点击直接启动对应应用）
            Column(
                modifier = Modifier.weight(1f).clickable(onClick = onLaunch)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        entry.title,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isMain) {
                        Text(
                            "主",
                            fontSize = 10.sp,
                            color = accentColor,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(accentColor.copy(alpha = 0.1f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(
                    entry.packageName,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // 操作区
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                if (canMoveUp || canMoveDown) {
                    Column {
                        IconButton(onClick = onMoveUp, enabled = canMoveUp,
                            modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = if (canMoveUp) MaterialTheme.colorScheme.onSurfaceVariant
                                       else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
                        }
                        IconButton(onClick = onMoveDown, enabled = canMoveDown,
                            modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = if (canMoveDown) MaterialTheme.colorScheme.onSurfaceVariant
                                       else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
                        }
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null,
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

// ── App 选择器 ────────────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPickerSheet(
    excluded: Set<String>,
    onDismiss: () -> Unit,
    onPick: (String, String) -> Unit,
) {
    val context = LocalContext.current
    var search    by remember { mutableStateOf("") }
    var sortAZ    by remember { mutableStateOf(true) }

    val allApps = remember {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { AppItem(it.activityInfo.packageName, it.loadLabel(pm).toString(), null) }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName && it.packageName !in excluded }
    }

    val displayed = remember(allApps, search, sortAZ) {
        val f = if (search.isBlank()) allApps
                else allApps.filter { it.label.contains(search, ignoreCase = true) ||
                                      it.packageName.contains(search, ignoreCase = true) }
        if (sortAZ) f.sortedBy { it.label.lowercase() }
        else        f.sortedByDescending { it.label.lowercase() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, dragHandle = { BottomSheetDefaults.DragHandle() }) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            // 标题 + 计数
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.notifyshortcut_pick_app),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${displayed.size} 个应用",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // 搜索框 + A-Z/Z-A
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = {
                        Text(stringResource(R.string.notifyshortcut_search),
                            style = MaterialTheme.typography.bodySmall)
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null,
                            modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (search.isNotEmpty()) IconButton(onClick = { search = "" },
                            modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, contentDescription = null,
                                modifier = Modifier.size(16.dp))
                        }
                    },
                    textStyle = MaterialTheme.typography.bodySmall,
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                )
                // A-Z / Z-A 切换
                FilledTonalIconButton(
                    onClick = { sortAZ = !sortAZ },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        if (sortAZ) Icons.Default.SortByAlpha else Icons.Default.Sort,
                        contentDescription = if (sortAZ) "A→Z" else "Z→A",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))

            if (displayed.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.notifyshortcut_no_results),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 480.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(displayed, key = { it.packageName }) { app ->
                        ListItem(
                            headlineContent = {
                                Text(app.label, fontWeight = FontWeight.Medium,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                Text(app.packageName, fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            leadingContent = {
                                Box(
                                    modifier = Modifier.size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        app.label.take(1).uppercase(),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                    )
                                }
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onPick(app.packageName, app.label) },
                        )
                    }
                }
            }
        }
    }
}

package com.console.module.applauncher

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import java.security.MessageDigest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

private enum class SortMode { NAME, RECENT }
private data class AppItem(val packageName: String, val label: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppLauncherScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val haptic  = LocalHapticFeedback.current
    val scope   = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var allApps   by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    var loading   by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var query     by remember { mutableStateOf("") }
    var sort      by remember { mutableStateOf(SortMode.NAME) }
    var launching by remember { mutableStateOf<String?>(null) }
    val launchFailMsg = stringResource(R.string.applauncher_launch_failed)
    val recentList = remember { mutableStateListOf<String>() }

    // 手动输入包名 -> 生成桌面快捷方式
    var showPkgDialog by remember { mutableStateOf(false) }
    var pkgInput by remember { mutableStateOf("") }
    var pkgError by remember { mutableStateOf<String?>(null) }
    var pinBusy by remember { mutableStateOf(false) }
    val pinOkMsg = stringResource(R.string.applauncher_pin_requested)
    val pinFailMsg = stringResource(R.string.applauncher_pin_failed)
    val pinUnsupportedMsg = stringResource(R.string.applauncher_pin_unsupported)
    val pkgInvalidMsg = stringResource(R.string.applauncher_pkg_invalid)
    val pkgMissingMsg = stringResource(R.string.applauncher_pkg_missing)

    fun pinByPackage(raw: String) {
        val pkg = raw.trim()
        val pattern = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
        if (!pattern.matches(pkg)) { pkgError = pkgInvalidMsg; return }
        if (pinBusy) return
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            scope.launch { snackbar.showSnackbar(pinUnsupportedMsg) }
            return
        }
        val pm = context.packageManager
        val launchIntent = pm.getLaunchIntentForPackage(pkg)
        if (launchIntent == null) { pkgError = pkgMissingMsg; return }
        pkgError = null
        pinBusy = true
        scope.launch {
            var ok = false
            try {
                val label = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (_: Exception) { pkg }
                val id = "custom_" + MessageDigest.getInstance("SHA-256")
                    .digest(pkg.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
                val iconDrawable = try { pm.getApplicationIcon(pkg) } catch (_: Exception) { null }
                val bitmap = iconDrawable?.let { d ->
                    val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    d.setBounds(0, 0, 96, 96)
                    d.draw(canvas)
                    bmp
                }
                val intent = Intent(launchIntent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val info = ShortcutInfoCompat.Builder(context, id)
                    .setShortLabel(label.take(40))
                    .setIntent(intent)
                    .apply { if (bitmap != null) setIcon(IconCompat.createWithBitmap(bitmap)) }
                    .build()
                ok = ShortcutManagerCompat.requestPinShortcut(context, info, null)
            } catch (_: Exception) {
                ok = false
            } finally {
                pinBusy = false
            }
            if (ok) {
                snackbar.showSnackbar(pinOkMsg)
                showPkgDialog = false
                pkgInput = ""
            } else {
                snackbar.showSnackbar(pinFailMsg)
            }
        }
    }

    suspend fun loadApps() {
        val pm = context.packageManager
        allApps = withContext(Dispatchers.IO) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .map { AppItem(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
                .distinctBy { it.packageName }
                .filter { it.packageName != context.packageName }
                .sortedBy { it.label.lowercase() }
        }
    }

    LaunchedEffect(Unit) {
        loading = true
        loadApps()
        loading = false
    }

    val displayed = remember(allApps, query, sort, recentList.toList()) {
        val filtered = if (query.isBlank()) allApps
                       else allApps.filter {
                           it.label.contains(query, ignoreCase = true) ||
                           it.packageName.contains(query, ignoreCase = true)
                       }
        when (sort) {
            SortMode.NAME   -> filtered.sortedBy { it.label.lowercase() }
            SortMode.RECENT -> filtered.sortedBy { a ->
                val idx = recentList.indexOf(a.packageName)
                if (idx >= 0) idx else Int.MAX_VALUE
            }
        }
    }

    fun launch(pkg: String) {
        if (launching != null) return
        launching = pkg
        scope.launch {
            delay(80)
            try {
                val intent = context.packageManager.getLaunchIntentForPackage(pkg)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    recentList.remove(pkg); recentList.add(0, pkg)
                    if (recentList.size > 20) recentList.removeAt(recentList.lastIndex)
                } else { snackbar.showSnackbar(launchFailMsg) }
            } catch (_: Exception) { snackbar.showSnackbar(launchFailMsg) }
            finally { delay(400); launching = null }
        }
    }

    fun openAppInfo(pkg: String) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", pkg, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {}
    }

    // 下拉刷新状态（手动实现，避免 PullToRefreshState API 版本差异）
    var pullOffset by remember { mutableFloatStateOf(0f) }
    val PULL_THRESHOLD = 160f

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showPkgDialog = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text(stringResource(R.string.applauncher_shortcut_add)) },
                expanded = true,
            )
        },
    ) { pad ->
        Box(modifier.fillMaxSize().padding(pad)) {
            Column(Modifier.fillMaxSize()) {
                // ── 刷新指示器 ───────────────────────────────────────────────
                AnimatedVisibility(refreshing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                // ── 顶部工具栏 ───────────────────────────────────────────────
                Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                placeholder = {
                                    Text(stringResource(R.string.applauncher_search),
                                        style = MaterialTheme.typography.bodySmall)
                                },
                                leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(18.dp)) },
                                trailingIcon = {
                                    if (query.isNotEmpty()) {
                                        IconButton(onClick = { query = "" }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.Close, null, Modifier.size(16.dp))
                                        }
                                    }
                                },
                                textStyle = MaterialTheme.typography.bodySmall,
                                shape = RoundedCornerShape(10.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            )
                            FilterChip(
                                selected = sort == SortMode.NAME,
                                onClick = { sort = SortMode.NAME },
                                label = { Text(stringResource(R.string.applauncher_sort_name),
                                    style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = {
                                    if (sort == SortMode.NAME)
                                        Icon(Icons.Default.SortByAlpha, null, Modifier.size(14.dp))
                                },
                            )
                            FilterChip(
                                selected = sort == SortMode.RECENT,
                                onClick = { sort = SortMode.RECENT },
                                label = { Text(stringResource(R.string.applauncher_sort_recent),
                                    style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = {
                                    if (sort == SortMode.RECENT)
                                        Icon(Icons.Default.History, null, Modifier.size(14.dp))
                                },
                            )
                        }
                        if (!loading) {
                            Text("${displayed.size} / ${allApps.size} 个应用",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }

                // ── 网格 ────────────────────────────────────────────────────
                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    displayed.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Apps, null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(56.dp))
                            Text(stringResource(R.string.applauncher_empty),
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (!refreshing) {
                                FilledTonalButton(onClick = {
                                    scope.launch { refreshing = true; loadApps(); refreshing = false }
                                }) { Text(stringResource(R.string.applauncher_refresh)) }
                            }
                        }
                    }
                    else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                        val colCount = when {
                            maxWidth < 360.dp -> 2
                            maxWidth < 600.dp -> 3
                            else              -> 4
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(colCount),
                            modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                                detectTapGestures() // absorb taps outside items
                            },
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(displayed, key = { it.packageName }) { app ->
                                AppGridItem(
                                    app = app,
                                    isLaunching = launching == app.packageName,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        launch(app.packageName)
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        openAppInfo(app.packageName)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPkgDialog) {
        AlertDialog(
            onDismissRequest = { if (!pinBusy) showPkgDialog = false },
            title = { Text(stringResource(R.string.applauncher_shortcut_add)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.applauncher_pkg_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = pkgInput,
                        onValueChange = { pkgInput = it; pkgError = null },
                        singleLine = true,
                        isError = pkgError != null,
                        placeholder = { Text("com.example.app", style = MaterialTheme.typography.bodySmall) },
                        supportingText = {
                            if (pkgError != null) Text(pkgError!!)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { pinByPackage(pkgInput) },
                    enabled = !pinBusy && pkgInput.isNotBlank(),
                ) { Text(stringResource(R.string.applauncher_pin_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showPkgDialog = false }) {
                    Text(stringResource(R.string.applauncher_cancel))
                }
            },
        )
    }

}


@Composable
private fun AppGridItem(
    app: AppItem,
    isLaunching: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scale by animateFloatAsState(
        if (isLaunching) 0.93f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow),
        label = "grid_scale",
    )
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .scale(scale)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = { onLongClick() },
                )
            }
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (isLaunching) {
                CircularProgressIndicator(modifier = Modifier.size(36.dp), strokeWidth = 3.dp)
            } else {
                Box(
                    modifier = Modifier.size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        app.label.take(1).uppercase(),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                app.label,
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

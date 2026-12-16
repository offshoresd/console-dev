package com.console.module.applauncher

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var allApps by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SortMode.NAME) }
    var launching by remember { mutableStateOf<String?>(null) }
    val launchFailMsg = stringResource(R.string.applauncher_launch_failed)
    val recentList = remember { mutableStateListOf<String>() }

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

    // 过滤 + 排序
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

    // 自适应列数
    val density = LocalDensity.current
    val cols = remember { derivedStateOf { 3 } } // 默认3列，实际按 BoxWithConstraints 计算

    fun launch(pkg: String) {
        if (launching != null) return
        launching = pkg
        scope.launch {
            delay(80) // 防抖
            try {
                val intent = context.packageManager.getLaunchIntentForPackage(pkg)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    recentList.remove(pkg)
                    recentList.add(0, pkg)
                    if (recentList.size > 20) recentList.removeAt(recentList.lastIndex)
                } else {
                    snackbar.showSnackbar(launchFailMsg)
                }
            } catch (e: Exception) {
                snackbar.showSnackbar(launchFailMsg)
            } finally {
                delay(400)
                launching = null
            }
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

    val pullState = rememberPullToRefreshState()
    if (pullState.isRefreshing) {
        LaunchedEffect(Unit) {
            refreshing = true
            loadApps()
            refreshing = false
            pullState.endRefresh()
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
        Box(modifier.fillMaxSize().padding(pad)) {
            PullToRefreshBox(
                state = pullState,
                isRefreshing = refreshing,
                onRefresh = { pullState.startRefresh() },
                modifier = Modifier.fillMaxSize(),
            ) {
                Column(Modifier.fillMaxSize()) {
                    // ── 顶部工具栏 ───────────────────────────────────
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
                                    leadingIcon = {
                                        Icon(Icons.Default.Search, null, Modifier.size(18.dp))
                                    },
                                    trailingIcon = {
                                        if (query.isNotEmpty()) {
                                            IconButton(onClick = { query = "" },
                                                modifier = Modifier.size(32.dp)) {
                                                Icon(Icons.Default.Close, null, Modifier.size(16.dp))
                                            }
                                        }
                                    },
                                    textStyle = MaterialTheme.typography.bodySmall,
                                    shape = RoundedCornerShape(10.dp),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                )
                                // 排序切换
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
                            // 计数
                            if (!loading) {
                                Text(
                                    "${displayed.size} / ${allApps.size} 个应用",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }

                    // ── 网格 ────────────────────────────────────────
                    when {
                        loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                        displayed.isEmpty() -> Box(
                            Modifier.fillMaxSize(), contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Default.Apps, null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(56.dp))
                                Text(stringResource(R.string.applauncher_empty),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                contentPadding = PaddingValues(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(displayed, key = { it.packageName }) { app ->
                                    AppGridItem(
                                        app = app,
                                        isLaunching = launching == app.packageName,
                                        onClick = { launch(app.packageName) },
                                        onLongClick = { openAppInfo(app.packageName) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppGridItem(
    app: AppItem,
    isLaunching: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scale by animateFloatAsState(if (isLaunching) 0.93f else 1f, label = "scale")
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .scale(scale)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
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

@Composable
private fun animateFloatAsState(
    targetValue: Float,
    label: String,
): State<Float> = androidx.compose.animation.core.animateFloatAsState(
    targetValue = targetValue,
    animationSpec = androidx.compose.animation.core.spring(
        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
        stiffness = androidx.compose.animation.core.Spring.StiffnessLow,
    ),
    label = label,
)

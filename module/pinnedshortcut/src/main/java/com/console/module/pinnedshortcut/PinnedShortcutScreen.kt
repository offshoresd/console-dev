package com.console.module.pinnedshortcut

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import kotlinx.coroutines.*
import java.security.MessageDigest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PinnedShortcutScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val supported = remember { ShortcutManagerCompat.isRequestPinShortcutSupported(context) }
    var query by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var pinning by remember { mutableStateOf<String?>(null) }
    var lastPinned by remember { mutableStateOf<String?>(null) }

    // 加载应用列表
    LaunchedEffect(Unit) {
        loading = true
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
                .distinctBy { it.packageName }
                .filter { it.packageName != context.packageName }
                .sortedBy { it.label.lowercase() }
        }
        loading = false
    }

    val displayed = remember(apps, query) {
        if (query.isBlank()) apps
        else apps.filter {
            it.label.contains(query, ignoreCase = true) ||
            it.packageName.contains(query, ignoreCase = true)
        }
    }

    fun pinApp(pkg: String, label: String) {
        if (!supported) {
            scope.launch { snackbar.showSnackbar(context.getString(R.string.pinnedshortcut_unsupported)) }
            return
        }
        if (pinning != null) return
        pinning = pkg
        scope.launch {
            try {
                val pm = context.packageManager
                val id = "app_" + MessageDigest.getInstance("SHA-256")
                    .digest(pkg.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
                val iconDrawable = try { pm.getApplicationIcon(pkg) } catch (_: Exception) { null }
                val bitmap = iconDrawable?.let { d ->
                    val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    d.setBounds(0, 0, 96, 96)
                    d.draw(canvas)
                    bmp
                }
                val proxyIntent = Intent(context, ShortcutProxyActivity::class.java).apply {
                    action = Intent.ACTION_MAIN
                    putExtra("target_package", pkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val info = ShortcutInfoCompat.Builder(context, id)
                    .setShortLabel(label.take(40))
                    .setIntent(proxyIntent)
                    .apply {
                        if (bitmap != null) setIcon(IconCompat.createWithBitmap(bitmap))
                    }
                    .build()
                val requested = ShortcutManagerCompat.requestPinShortcut(context, info, null)
                if (requested) {
                    lastPinned = pkg
                    snackbar.showSnackbar(context.getString(R.string.pinnedshortcut_requested))
                } else {
                    snackbar.showSnackbar(context.getString(R.string.pinnedshortcut_failed))
                }
            } catch (e: Exception) {
                snackbar.showSnackbar(context.getString(R.string.pinnedshortcut_failed))
            } finally {
                pinning = null
            }
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
        Column(modifier.fillMaxSize().padding(pad)) {
            // ── 状态头 ─────────────────────────────────────────────
            Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val chipColor = if (supported) Color(0xFF188038) else Color(0xFFF9AB00)
                    val chipText = stringResource(
                        if (supported) R.string.pinnedshortcut_supported else R.string.pinnedshortcut_unsupported
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(chipColor.copy(alpha = 0.12f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            if (supported) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = chipColor,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(chipText, fontSize = 12.sp, color = chipColor,
                            style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.weight(1f))
                    if (!loading) {
                        Text(
                            "${apps.size} 个应用",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // ── 搜索框 ──────────────────────────────────────────────
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                singleLine = true,
                placeholder = {
                    Text(stringResource(R.string.pinnedshortcut_search),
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

            // ── 列表内容 ────────────────────────────────────────────
            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (displayed.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.SearchOff, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp))
                        Text(stringResource(R.string.pinnedshortcut_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(displayed, key = { it.packageName }) { app ->
                        val isPinning = pinning == app.packageName
                        val justPinned = lastPinned == app.packageName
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
                                    modifier = Modifier.size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        app.label.take(1).uppercase(),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold, fontSize = 18.sp,
                                    )
                                }
                            },
                            trailingContent = {
                                AnimatedContent(
                                    targetState = when {
                                        isPinning -> "loading"
                                        justPinned -> "done"
                                        else -> "idle"
                                    },
                                    label = "pin_state",
                                ) { state ->
                                    when (state) {
                                        "loading" -> CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        "done" -> Icon(Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = Color(0xFF188038),
                                            modifier = Modifier.size(20.dp))
                                        else -> FilledTonalButton(
                                            onClick = { pinApp(app.packageName, app.label) },
                                            enabled = supported && pinning == null,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        ) {
                                            Icon(Icons.Default.PushPin, contentDescription = null,
                                                modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.pinnedshortcut_pin),
                                                style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface),
                        )
                    }
                }
            }
        }
    }
}

data class AppEntry(val packageName: String, val label: String)

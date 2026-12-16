package com.console.module.notifyshortcut

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val COLOR_OK = Color(0xFF188038)
private val COLOR_WARN = Color(0xFFF9AB00)
private val COLOR_IDLE = Color(0xFF9AA0A6)

@Composable
fun NotifyShortcutScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember { ShortcutStore(context) }
    var entries by remember { mutableStateOf(store.load()) }
    var permissionGranted by remember { mutableStateOf(ShortcutNotificationService.hasNotificationPermission(context)) }
    val running by ShortcutNotificationService.running.collectAsState()
    var pendingDelete by remember { mutableStateOf<NotificationShortcutEntry?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deletedLabel = stringResource(R.string.notifyshortcut_deleted)
    val undoLabel = stringResource(R.string.notifyshortcut_undo)

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        if (granted && entries.isNotEmpty()) ShortcutNotificationService.requestStart(context, entries)
    }

    fun apply(list: List<NotificationShortcutEntry>) {
        val normalized = store.normalize(list)
        store.save(normalized)
        entries = normalized
        if (normalized.isEmpty()) {
            ShortcutNotificationService.requestStop(context)
        } else {
            ShortcutNotificationService.requestStart(context, normalized)
        }
    }

    fun delete(target: NotificationShortcutEntry) {
        val before = entries
        apply(entries.filterNot { it.packageName == target.packageName })
        scope.launch {
            val res = snackbarHostState.showSnackbar(
                message = deletedLabel,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short,
            )
            if (res == SnackbarResult.ActionPerformed) apply(before)
        }
    }

    val statusColor = when {
        !permissionGranted -> COLOR_WARN
        running -> COLOR_OK
        else -> COLOR_IDLE
    }
    val statusText = when {
        !permissionGranted -> stringResource(R.string.notifyshortcut_permission_missing)
        running -> stringResource(R.string.notifyshortcut_running)
        else -> stringResource(R.string.notifyshortcut_stopped)
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { pad ->
        LazyColumn(
            modifier = modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor))
                    Spacer(Modifier.width(8.dp))
                    Text(statusText, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Text(
                        stringResource(R.string.notifyshortcut_title),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            if (!permissionGranted) {
                item {
                    Card {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.notifyshortcut_permission_missing),
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f),
                            )
                            Button(onClick = {
                                if (Build.VERSION.SDK_INT >= 33) {
                                    permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }) { Text(stringResource(R.string.notifyshortcut_grant)) }
                        }
                    }
                }
            }

            item {
                Column {
                    Button(
                        onClick = { showPicker = true },
                        enabled = entries.size < ShortcutStore.MAX_ENTRIES,
                    ) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.notifyshortcut_add))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.notifyshortcut_add))
                    }
                    if (entries.size >= ShortcutStore.MAX_ENTRIES) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.notifyshortcut_limit),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (permissionGranted && entries.isNotEmpty()) {
                item {
                    val startError = stringResource(R.string.notifyshortcut_start_failed)
                    TextButton(onClick = {
                        if (running) {
                            ShortcutNotificationService.requestStop(context)
                        } else if (!ShortcutNotificationService.requestStart(context, entries)) {
                            scope.launch { snackbarHostState.showSnackbar(startError) }
                        }
                    }) {
                        Text(stringResource(if (running) R.string.notifyshortcut_stop else R.string.notifyshortcut_start))
                    }
                }
            }

            if (entries.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.notifyshortcut_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            itemsIndexed(entries, key = { _, e -> e.packageName }) { index, e ->
                Card {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (index == 0) "${e.title} · ${stringResource(R.string.notifyshortcut_main)}" else e.title,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                e.packageName,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = {
                                if (index > 0) {
                                    val list = entries.toMutableList()
                                    val tmp = list[index - 1]
                                    list[index - 1] = list[index]
                                    list[index] = tmp
                                    apply(list)
                                }
                            },
                            enabled = index > 0,
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = stringResource(R.string.notifyshortcut_move_up))
                        }
                        IconButton(
                            onClick = {
                                if (index < entries.size - 1) {
                                    val list = entries.toMutableList()
                                    val tmp = list[index + 1]
                                    list[index + 1] = list[index]
                                    list[index] = tmp
                                    apply(list)
                                }
                            },
                            enabled = index < entries.size - 1,
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = stringResource(R.string.notifyshortcut_move_down))
                        }
                        IconButton(onClick = { pendingDelete = e }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.notifyshortcut_delete))
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.notifyshortcut_confirm_delete)) },
            text = { Text(target.title) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    delete(target)
                }) { Text(stringResource(R.string.notifyshortcut_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.notifyshortcut_cancel))
                }
            },
        )
    }

    if (showPicker) {
        val pm = context.packageManager
        val apps = remember {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, 0)
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                .distinctBy { it.first }
                .filter { it.first != context.packageName }
                .sortedBy { it.second.lowercase() }
        }
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text(stringResource(R.string.notifyshortcut_pick_app)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(apps, key = { it.first }) { (pkg, label) ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showPicker = false
                                    apply(
                                        entries.filterNot { it.packageName == pkg } + NotificationShortcutEntry(
                                            requestCode = entries.size,
                                            packageName = pkg,
                                            title = label,
                                        )
                                    )
                                }
                                .padding(vertical = 12.dp)
                        ) {
                            Text(label, fontWeight = FontWeight.Medium)
                            Text(
                                pkg,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text(stringResource(R.string.notifyshortcut_cancel))
                }
            },
            dismissButton = null,
        )
    }
}

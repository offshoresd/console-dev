package com.console.module.deviceinfo

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.console.framework.api.DeviceInfoProvider
import com.console.framework.api.DeviceInfoSnapshot
import com.console.framework.api.PermissionGrant
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

private data class Field(val label: String, val value: String, val clickableUrl: String? = null)
private data class Group(val key: String, val title: String, val fields: List<Field>, val note: String? = null, val status: String? = null)

private fun fmtBytes(b: Long): String =
    if (b <= 0) "—" else String.format(Locale.US, "%.1f GB", b / 1073741824.0)

@Composable
fun DeviceInfoScreen(provider: DeviceInfoProvider, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val copiedLabel = stringResource(R.string.deviceinfo_copied)
    var snapshot by remember { mutableStateOf<DeviceInfoSnapshot?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var showFingerprint by remember { mutableStateOf(false) }
    val collapsed = remember { mutableStateMapOf<String, Boolean>() }
    val scope = rememberCoroutineScope()

    fun refreshOnce() {
        scope.launch {
            loading = true
            try {
                snapshot = provider.snapshot()
                error = null
            } catch (t: Throwable) {
                error = t.message ?: t.javaClass.simpleName
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            try {
                snapshot = provider.snapshot()
                error = null
            } catch (t: Throwable) {
                if (snapshot == null) error = t.message ?: t.javaClass.simpleName
            }
            loading = false
            delay(1000L)
        }
    }

    val groups = snapshot?.let { buildGroups(it, showFingerprint) } ?: emptyList()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.deviceinfo_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = showFingerprint,
                    onCheckedChange = { showFingerprint = it },
                )
                Text(stringResource(R.string.deviceinfo_fp_show), fontSize = 12.sp)
                IconButton(onClick = { refreshOnce() }) {
                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.deviceinfo_refresh))
                }
            }
        }
        if (snapshot == null && loading && error == null) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.deviceinfo_loading))
                }
            }
        }
        if (error != null) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.deviceinfo_failed) + ": " + error,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = { refreshOnce() }) { Text(stringResource(R.string.deviceinfo_refresh)) }
                }
            }
        }
        snapshot?.let { s ->
            if (s.stale) {
                item { Text(stringResource(R.string.deviceinfo_stale), color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        }
        items(groups, key = { it.key }) { g ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth()) {
                    val isCollapsed = collapsed[g.key] == true
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { collapsed[g.key] = !isCollapsed }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(g.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        g.status?.let {
                            Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(8.dp))
                        }
                        Icon(
                            if (isCollapsed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                            contentDescription = null,
                        )
                    }
                    if (!isCollapsed) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                            g.note?.let {
                                Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            for (f in g.fields) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(f.label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            f.value,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 14.sp,
                                        )
                                    }
                                    IconButton(onClick = {
                                        clipboard.setText(AnnotatedString(f.value))
                                        Toast.makeText(context, copiedLabel, Toast.LENGTH_SHORT).show()
                                    }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.deviceinfo_copy))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun buildGroups(s: DeviceInfoSnapshot, showFingerprint: Boolean): List<Group> {
    val mask = s.system.fingerprint.split("/").take(3).joinToString("/")
    val fp = if (showFingerprint) s.system.fingerprint else mask
    val permRows = ArrayList<Field>()
    for ((k, v) in s.permissions.runtime) permRows.add(Field(k.substringAfterLast('.'), v.name))
    for ((k, v) in s.permissions.special) permRows.add(Field(k, v.name))
    for ((k, v) in s.permissions.appOps) permRows.add(Field(k, v.toString()))

    val rootStatus = if (s.rootStatus.detected) stringResource(R.string.deviceinfo_detected)
    else stringResource(R.string.deviceinfo_not_detected)

    val shizukuConnected = s.shizuku.binderAlive && s.shizuku.permission.name == "GRANTED"
    val shizukuStatus = if (shizukuConnected) stringResource(R.string.deviceinfo_connected)
    else stringResource(R.string.deviceinfo_not_activated)
    val dhizukuStatus = if (s.dhizuku.deviceOwnerActive) stringResource(R.string.deviceinfo_connected)
    else stringResource(R.string.deviceinfo_not_activated)

    return listOf(
        Group(
            "device", stringResource(R.string.deviceinfo_group_device),
            listOf(
                Field("manufacturer", s.device.manufacturer),
                Field("brand", s.device.brand),
                Field("model", s.device.model),
                Field("device", s.device.device),
                Field("product", s.device.product),
                Field("board", s.device.board),
                Field("hardware", s.device.hardware),
            ),
        ),
        Group(
            "system", stringResource(R.string.deviceinfo_group_system),
            listOf(
                Field("androidVersion", s.system.androidVersion),
                Field("sdkInt", s.system.sdkInt.toString()),
                Field("securityPatch", s.system.securityPatch),
                Field("buildId", s.system.buildId),
                Field("buildDisplay", s.system.buildDisplay),
                Field("buildTags", s.system.buildTags),
                Field("buildType", s.system.buildType),
                Field("fingerprint", fp),
            ),
        ),
        Group(
            "hardware", stringResource(R.string.deviceinfo_group_hardware),
            listOf(
                Field("cpuAbis", s.hardware.cpuAbis.joinToString(",")),
                Field("abi32", s.hardware.abi32.joinToString(",")),
                Field("abi64", s.hardware.abi64.joinToString(",")),
                Field("kernelVersion", s.hardware.kernelVersion),
                Field("coreCount", s.hardware.coreCount.toString()),
                Field("memTotal", fmtBytes(s.hardware.memTotal)),
                Field("memAvailable", fmtBytes(s.hardware.memAvailable)),
            ),
        ),
        Group(
            "storage", stringResource(R.string.deviceinfo_group_storage),
            listOf(
                Field("totalBytes", fmtBytes(s.storage.totalBytes)),
                Field("availableBytes", fmtBytes(s.storage.availableBytes)),
            ),
        ),
        Group(
            "battery", stringResource(R.string.deviceinfo_group_battery),
            listOf(
                Field("level", "${s.battery.level}%"),
                Field("charging", s.battery.charging.toString()),
                Field("temperature", String.format(Locale.US, "%.1f °C", s.battery.temperature)),
                Field("voltage", "${s.battery.voltage} mV"),
            ),
        ),
        Group(
            "display", stringResource(R.string.deviceinfo_group_display),
            listOf(
                Field("width", s.display.width.toString()),
                Field("height", s.display.height.toString()),
                Field("densityDpi", s.display.densityDpi.toString()),
                Field("density", s.display.density.toString()),
                Field("refreshRate", String.format(Locale.US, "%.1f Hz", s.display.refreshRate)),
            ),
        ),
        Group(
            "locale", stringResource(R.string.deviceinfo_group_locale),
            listOf(
                Field("language", s.locale.language),
                Field("country", s.locale.country),
                Field("timeZoneId", s.locale.timeZoneId),
                Field("utcOffsetMs", s.locale.utcOffsetMs.toString()),
            ),
        ),
        Group(
            "root", stringResource(R.string.deviceinfo_group_root),
            listOf(
                Field("detected", s.rootStatus.detected.toString()),
                Field("method", s.rootStatus.method.name),
                Field("confidence", s.rootStatus.confidence.name),
                Field("rawHints", s.rootStatus.rawHints.joinToString(", ")),
            ),
            note = stringResource(R.string.deviceinfo_root_note),
            status = rootStatus,
        ),
        Group(
            "shizuku", stringResource(R.string.deviceinfo_group_shizuku),
            listOf(
                Field("installed", s.shizuku.installed.toString()),
                Field("versionCode", s.shizuku.versionCode?.toString() ?: "—"),
                Field("binderAlive", s.shizuku.binderAlive.toString()),
                Field("permission", s.shizuku.permission.name),
                Field("mode", s.shizuku.mode.name),
            ),
            status = shizukuStatus,
        ),
        Group(
            "dhizuku", stringResource(R.string.deviceinfo_group_dhizuku),
            listOf(
                Field("installed", s.dhizuku.installed.toString()),
                Field("versionCode", s.dhizuku.versionCode?.toString() ?: "—"),
                Field("deviceOwnerActive", s.dhizuku.deviceOwnerActive.toString()),
                Field("delegatedScopes", s.dhizuku.delegatedScopes.joinToString(",")),
            ),
            status = dhizukuStatus,
        ),
        Group("permissions", stringResource(R.string.deviceinfo_group_permissions), permRows),
        Group(
            "console", stringResource(R.string.deviceinfo_group_console),
            listOf(
                Field("moduleCount", s.console.moduleCount.toString()),
                Field(
                    "backendMatrix",
                    s.console.backendMatrix.entries.joinToString(", ") { "${it.key.wire}=${it.value}" },
                ),
                Field("policyVersion", s.console.policyVersion),
                Field("killSwitch", s.console.killSwitch.toString()),
            ),
        ),
    )
}

package com.console.framework.admin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.console.framework.api.AuditEntry
import com.console.framework.api.DeviceInfoSnapshot
import com.console.framework.api.ModuleFilter
import com.console.framework.api.ModuleManifest
import com.console.framework.core.ConsoleCore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@Composable
private fun ChoiceButtons(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for ((value, label) in options) {
            if (value == selected) {
                Button(onClick = { onSelect(value) }) { Text(label) }
            } else {
                OutlinedButton(onClick = { onSelect(value) }) { Text(label) }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    core: ConsoleCore,
    themeValue: String,
    onThemeChange: (String) -> Unit,
    fontScale: Int,
    onFontScaleChange: (Int) -> Unit,
    onEnterAdmin: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableStateOf(ConsolePrefs.refresh(context)) }
    var haptics by remember { mutableStateOf(ConsolePrefs.haptics(context)) }
    var copyToast by remember { mutableStateOf(ConsolePrefs.copyToast(context)) }
    var snap by remember { mutableStateOf<DeviceInfoSnapshot?>(null) }
    var versionTaps by remember { mutableIntStateOf(0) }
    val currentLang = context.resources.configuration.locales[0].language

    LaunchedEffect(Unit) {
        while (true) {
            snap = try {
                core.deviceInfo.snapshot()
            } catch (_: Throwable) {
                null
            }
            delay(2000L)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    stringResource(R.string.console_settings_language),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                ChoiceButtons(
                    options = listOf("zh" to "简体中文", "en" to "English"),
                    selected = if (currentLang == "zh") "zh" else "en",
                    onSelect = { lang ->
                        ConsolePrefs.setLanguage(context, lang)
                        findActivity(context)?.recreate()
                    },
                )
            }
        }

        Card {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    stringResource(R.string.console_settings_theme),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                ChoiceButtons(
                    options = listOf(
                        "light" to stringResource(R.string.console_settings_theme_light),
                        "dark" to stringResource(R.string.console_settings_theme_dark),
                        "system" to stringResource(R.string.console_settings_theme_system),
                    ),
                    selected = themeValue,
                    onSelect = { v ->
                        ConsolePrefs.setTheme(context, v)
                        onThemeChange(v)
                    },
                )
            }
        }

        Card {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    stringResource(R.string.console_settings_refresh),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                ChoiceButtons(
                    options = listOf(
                        "frame" to stringResource(R.string.console_settings_refresh_frame),
                        "200ms" to stringResource(R.string.console_settings_refresh_200),
                        "1s" to stringResource(R.string.console_settings_refresh_1s),
                        "5s" to stringResource(R.string.console_settings_refresh_5s),
                        "pause" to stringResource(R.string.console_settings_refresh_pause),
                    ),
                    selected = refresh,
                    onSelect = {
                        refresh = it
                        ConsolePrefs.setRefresh(context, it)
                    },
                )
            }
        }

        Card {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    stringResource(R.string.console_settings_font_scale) + "  ${fontScale}%",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                )
                Slider(
                    value = fontScale.toFloat(),
                    onValueChange = { onFontScaleChange(it.roundToInt()) },
                    valueRange = 80f..150f,
                    steps = 13,
                    onValueChangeFinished = { ConsolePrefs.setFontScale(context, fontScale) },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.console_settings_haptics),
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = haptics, onCheckedChange = {
                        haptics = it
                        ConsolePrefs.setHaptics(context, it)
                    })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.console_settings_copy_toast),
                        modifier = Modifier.weight(1f),
                    )
                    Switch(checked = copyToast, onCheckedChange = {
                        copyToast = it
                        ConsolePrefs.setCopyToast(context, it)
                    })
                }
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = {
                    val defaults = 100
                    onFontScaleChange(defaults)
                    ConsolePrefs.setFontScale(context, defaults)
                    haptics = true
                    ConsolePrefs.setHaptics(context, true)
                    copyToast = true
                    ConsolePrefs.setCopyToast(context, true)
                }) { Text(stringResource(R.string.console_btn_reset)) }
            }
        }

        Card {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    stringResource(R.string.console_settings_backends),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                val shi = snap?.shizuku
                val dh = snap?.dhizuku
                StatusLabel(
                    color = successColor(),
                    text = "${stringResource(R.string.console_settings_backend_normal)} " +
                        stringResource(R.string.console_home_connected),
                )
                StatusLabel(
                    color = if (shi?.binderAlive == true) successColor() else MaterialTheme.colorScheme.outline,
                    text = "${stringResource(R.string.console_settings_backend_shizuku)} " +
                        if (shi?.binderAlive == true) stringResource(R.string.console_home_connected)
                        else stringResource(R.string.console_home_not_activated),
                )
                StatusLabel(
                    color = if (dh?.deviceOwnerActive == true) successColor() else MaterialTheme.colorScheme.outline,
                    text = "${stringResource(R.string.console_settings_backend_dhizuku)} " +
                        if (dh?.deviceOwnerActive == true) stringResource(R.string.console_home_connected)
                        else stringResource(R.string.console_home_not_activated),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.console_settings_backend_guide),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Card {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    stringResource(R.string.console_settings_about),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.console_settings_about_version),
                    modifier = Modifier.then(
                        Modifier.padding(0.dp)
                    ),
                )
                // 09 §2.1 管理入口：连续点击版本号 5 次进入 admin
                Text(
                    stringResource(R.string.console_admin_enter_hint),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                TextButton(onClick = {
                    versionTaps++
                    if (versionTaps >= 5) {
                        versionTaps = 0
                        onEnterAdmin()
                    }
                }) { Text(stringResource(R.string.console_settings_about_version)) }
                Text(
                    stringResource(R.string.console_settings_about_docs),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun AdminScreen(core: ConsoleCore, showMessage: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var hidden by remember { mutableStateOf<List<ModuleManifest>>(emptyList()) }
    var audit by remember { mutableStateOf<List<AuditEntry>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val killDone = stringResource(R.string.console_admin_kill_done)
    val failedMsg = stringResource(R.string.console_failed_generic)

    LaunchedEffect(Unit) {
        while (true) {
            try {
                hidden = core.registry.list(ModuleFilter(includeHidden = true)).filter { it.hidden }
                val now = System.currentTimeMillis()
                audit = core.audit.query(null, 0L, now).takeLast(30).reversed()
            } catch (_: Throwable) {
            }
            delay(1500L)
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
                        stringResource(R.string.console_admin_hidden),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (hidden.isEmpty()) {
                        Text(
                            stringResource(R.string.console_admin_no_hidden),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        for (m in hidden) {
                            Text("${m.name} · ${m.id}", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        item {
            Card {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(
                        stringResource(R.string.console_admin_policy) + " 1.0.0",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    ConsoleButton(
                        text = stringResource(R.string.console_admin_kill),
                        loading = busy,
                        onClick = {
                            scope.launch {
                                busy = true
                                try {
                                    core.emergencyStopAll()
                                    showMessage(killDone)
                                } catch (t: Throwable) {
                                    showMessage(t.message ?: failedMsg)
                                } finally {
                                    busy = false
                                }
                            }
                        },
                    )
                }
            }
        }
        item {
            Text(
                stringResource(R.string.console_admin_audit),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (audit.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.console_admin_audit_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(audit) { e ->
            Card {
                Column(Modifier.fillMaxWidth().padding(8.dp)) {
                    Text(
                        String.format(
                            Locale.US, "%tH:%tM:%tS",
                            java.util.Date(e.timestamp), java.util.Date(e.timestamp), java.util.Date(e.timestamp),
                        ) + "  " + e.action,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                    )
                    Text(
                        "${e.moduleId ?: "-"} · ${e.capability ?: "-"} · ${e.result}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

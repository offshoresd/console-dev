package com.console.module.floatingwindow

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val COLOR_OK = Color(0xFF188038)
private val COLOR_WARN = Color(0xFFF9AB00)
private val COLOR_IDLE = Color(0xFF9AA0A6)

@Composable
fun FloatingWindowScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember { FloatingWindowStore(context) }
    val facade = remember { FloatingWindowFacadeImpl }
    var width by remember { mutableFloatStateOf(store.widthDp().toFloat()) }
    var height by remember { mutableFloatStateOf(store.heightDp().toFloat()) }
    var doubleTap by remember { mutableStateOf(store.doubleTapMax()) }
    var permission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var showing by remember { mutableStateOf(store.readShowing()) }

    LaunchedEffect(Unit) {
        while (true) {
            permission = Settings.canDrawOverlays(context)
            showing = store.readShowing()
            delay(1000L)
        }
    }

    val dotColor = when {
        !permission -> COLOR_WARN
        showing -> COLOR_OK
        else -> COLOR_IDLE
    }
    val statusText = when {
        !permission -> stringResource(R.string.floatingwindow_permission_required)
        showing -> stringResource(R.string.floatingwindow_status_showing)
        else -> stringResource(R.string.floatingwindow_status_hidden)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(PaddingValues(16.dp)),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
            Spacer(Modifier.width(8.dp))
            Text(statusText, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.floatingwindow_title), fontWeight = FontWeight.SemiBold)
        }

        if (!permission) {
            Card {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.floatingwindow_permission_required),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = {
                        try {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    android.net.Uri.parse("package:" + context.packageName),
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (_: Throwable) {
                        }
                    }) { Text(stringResource(R.string.floatingwindow_grant)) }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val r = facade.show(
                        FloatingWindowConfig(
                            title = "悬浮窗",
                            widthDp = width.roundToInt(),
                            heightDp = height.roundToInt(),
                        )
                    )
                    showing = r is ShowResult.Shown
                },
                enabled = permission,
            ) { Text(stringResource(R.string.floatingwindow_show)) }

            OutlinedButton(onClick = {
                facade.hide()
                showing = false
            }, enabled = showing) { Text(stringResource(R.string.floatingwindow_hide)) }
        }

        Card {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    stringResource(R.string.floatingwindow_section_size),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    "${stringResource(R.string.floatingwindow_width)}: ${width.roundToInt()} dp",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                )
                Slider(
                    value = width,
                    onValueChange = { width = it },
                    valueRange = 160f..1024f,
                    steps = 107,
                    onValueChangeFinished = {
                        store.saveBounds(width.roundToInt(), height.roundToInt())
                    },
                )
                Text(
                    "${stringResource(R.string.floatingwindow_height)}: ${height.roundToInt()} dp",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                )
                Slider(
                    value = height,
                    onValueChange = { height = it },
                    valueRange = 200f..2048f,
                    steps = 230,
                    onValueChangeFinished = {
                        store.saveBounds(width.roundToInt(), height.roundToInt())
                    },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.floatingwindow_double_tap_max),
                        modifier = Modifier.weight(1f),
                        fontSize = 14.sp,
                    )
                    Switch(
                        checked = doubleTap,
                        onCheckedChange = {
                            doubleTap = it
                            store.setDoubleTapMax(it)
                        },
                    )
                }
                TextButton(onClick = {
                    width = 340f
                    height = 460f
                    store.saveBounds(340, 460)
                }) { Text(stringResource(R.string.floatingwindow_reset)) }
            }
        }
    }
}

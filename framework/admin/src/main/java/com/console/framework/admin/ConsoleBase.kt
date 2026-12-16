package com.console.framework.admin

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme

/** 07 §3.2 颜色令牌（仅此两套）。 */
object ConsoleTokens {
    val LightBg = Color(0xFFF8F9FA)
    val LightSurface = Color(0xFFFFFFFF)
    val LightOnBg = Color(0xFF202124)
    val LightSecondary = Color(0xFF5F6368)
    val LightOutline = Color(0xFFDADCE0)
    val LightAccent = Color(0xFF1A73E8)
    val LightTerminal = Color(0xFF188038)

    val DarkBg = Color(0xFF202124)
    val DarkSurface = Color(0xFF292A2D)
    val DarkOnBg = Color(0xFFE8EAED)
    val DarkSecondary = Color(0xFF9AA0A6)
    val DarkOutline = Color(0xFF3C4043)
    val DarkAccent = Color(0xFF8AB4F8)
    val DarkTerminal = Color(0xFF81C995)

    val WarnLight = Color(0xFFF9AB00)
    val WarnDark = Color(0xFFFDD663)
    val ErrorLight = Color(0xFFD93025)
    val ErrorDark = Color(0xFFF28B82)
}

fun consoleColorScheme(dark: Boolean): ColorScheme = if (!dark) {
    lightColorScheme(
        primary = ConsoleTokens.LightAccent,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD2E3FC),
        onPrimaryContainer = ConsoleTokens.LightOnBg,
        background = ConsoleTokens.LightBg,
        onBackground = ConsoleTokens.LightOnBg,
        surface = ConsoleTokens.LightSurface,
        onSurface = ConsoleTokens.LightOnBg,
        surfaceVariant = ConsoleTokens.LightBg,
        onSurfaceVariant = ConsoleTokens.LightSecondary,
        outline = ConsoleTokens.LightOutline,
        error = ConsoleTokens.ErrorLight,
        onError = Color.White,
    )
} else {
    darkColorScheme(
        primary = ConsoleTokens.DarkAccent,
        onPrimary = Color(0xFF202124),
        primaryContainer = Color(0xFF1F3A5F),
        onPrimaryContainer = ConsoleTokens.DarkOnBg,
        background = ConsoleTokens.DarkBg,
        onBackground = ConsoleTokens.DarkOnBg,
        surface = ConsoleTokens.DarkSurface,
        onSurface = ConsoleTokens.DarkOnBg,
        surfaceVariant = ConsoleTokens.DarkBg,
        onSurfaceVariant = ConsoleTokens.DarkSecondary,
        outline = ConsoleTokens.DarkOutline,
        error = ConsoleTokens.ErrorDark,
        onError = Color(0xFF202124),
    )
}

/** 框架设置持久化（语言/主题/刷新频率/字体缩放/触感/复制提示，09 §2.3）。 */
object ConsolePrefs {
    private const val FILE = "console_prefs"

    private fun p(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun language(c: Context): String = p(c).getString("language", "system") ?: "system"
    fun setLanguage(c: Context, v: String) = p(c).edit().putString("language", v).apply()

    fun theme(c: Context): String = p(c).getString("theme", "system") ?: "system"
    fun setTheme(c: Context, v: String) = p(c).edit().putString("theme", v).apply()

    fun refresh(c: Context): String = p(c).getString("refresh", "1s") ?: "1s"
    fun setRefresh(c: Context, v: String) = p(c).edit().putString("refresh", v).apply()

    fun fontScale(c: Context): Int = p(c).getInt("font_scale", 100).coerceIn(80, 150)
    fun setFontScale(c: Context, v: Int) = p(c).edit().putInt("font_scale", v.coerceIn(80, 150)).apply()

    fun haptics(c: Context): Boolean = p(c).getBoolean("haptics", true)
    fun setHaptics(c: Context, v: Boolean) = p(c).edit().putBoolean("haptics", v).apply()

    fun copyToast(c: Context): Boolean = p(c).getBoolean("copy_toast", true)
    fun setCopyToast(c: Context, v: Boolean) = p(c).edit().putBoolean("copy_toast", v).apply()
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).clip(CircleShape).background(color))
}

/** 状态点 + 文案（09 §2.4）。 */
@Composable
fun StatusLabel(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusDot(color)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * 四态按钮（09 §2.2）：normal / disabled / pressed(内置) / loading。
 */
@Composable
fun ConsoleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    filled: Boolean = true,
) {
    val content: @Composable () -> Unit = {
        if (loading) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text)
    }
    if (filled) {
        Button(onClick = onClick, enabled = enabled && !loading, modifier = modifier) { content() }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled && !loading, modifier = modifier) { content() }
    }
}

fun findActivity(context: Context?): Activity? {
    var c = context
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

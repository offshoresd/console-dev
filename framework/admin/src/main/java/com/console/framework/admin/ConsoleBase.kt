package com.console.framework.admin

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ── 颜色令牌 ──────────────────────────────────────────────────────────────────
object ConsoleTokens {
    // 亮色
    val LightBg        = Color(0xFFF1F3F4)
    val LightSurface   = Color(0xFFFFFFFF)
    val LightSurface2  = Color(0xFFF8F9FA)
    val LightOnBg      = Color(0xFF202124)
    val LightSecondary = Color(0xFF5F6368)
    val LightOutline   = Color(0xFFDADCE0)
    val LightAccent    = Color(0xFF1A73E8)
    val LightAccent2   = Color(0xFF4285F4)
    val LightTerminal  = Color(0xFF188038)

    // 暗色
    val DarkBg         = Color(0xFF1A1B1E)
    val DarkSurface    = Color(0xFF232428)
    val DarkSurface2   = Color(0xFF2D2F33)
    val DarkOnBg       = Color(0xFFE8EAED)
    val DarkSecondary  = Color(0xFF9AA0A6)
    val DarkOutline    = Color(0xFF3C4043)
    val DarkAccent     = Color(0xFF8AB4F8)
    val DarkAccent2    = Color(0xFF669DF6)
    val DarkTerminal   = Color(0xFF81C995)

    // 语义色
    val WarnLight  = Color(0xFFF9AB00)
    val WarnDark   = Color(0xFFFDD663)
    val ErrorLight = Color(0xFFD93025)
    val ErrorDark  = Color(0xFFF28B82)

    // 渐变：标题栏
    fun headerGradientLight() = Brush.verticalGradient(
        listOf(Color(0xFFE8F0FE), Color(0xFFF1F3F4))
    )
    fun headerGradientDark() = Brush.verticalGradient(
        listOf(Color(0xFF1F2937), Color(0xFF1A1B1E))
    )
}

fun consoleColorScheme(dark: Boolean): ColorScheme = if (!dark) lightColorScheme(
    primary            = ConsoleTokens.LightAccent,
    onPrimary          = Color.White,
    primaryContainer   = Color(0xFFD2E3FC),
    onPrimaryContainer = ConsoleTokens.LightOnBg,
    secondary          = ConsoleTokens.LightAccent2,
    background         = ConsoleTokens.LightBg,
    onBackground       = ConsoleTokens.LightOnBg,
    surface            = ConsoleTokens.LightSurface,
    onSurface          = ConsoleTokens.LightOnBg,
    surfaceVariant     = ConsoleTokens.LightSurface2,
    onSurfaceVariant   = ConsoleTokens.LightSecondary,
    outline            = ConsoleTokens.LightOutline,
    error              = ConsoleTokens.ErrorLight,
    onError            = Color.White,
) else darkColorScheme(
    primary            = ConsoleTokens.DarkAccent,
    onPrimary          = Color(0xFF1A1B1E),
    primaryContainer   = Color(0xFF1F3A5F),
    onPrimaryContainer = ConsoleTokens.DarkOnBg,
    secondary          = ConsoleTokens.DarkAccent2,
    background         = ConsoleTokens.DarkBg,
    onBackground       = ConsoleTokens.DarkOnBg,
    surface            = ConsoleTokens.DarkSurface,
    onSurface          = ConsoleTokens.DarkOnBg,
    surfaceVariant     = ConsoleTokens.DarkSurface2,
    onSurfaceVariant   = ConsoleTokens.DarkSecondary,
    outline            = ConsoleTokens.DarkOutline,
    error              = ConsoleTokens.ErrorDark,
    onError            = Color(0xFF1A1B1E),
)

// ── 设置持久化 ─────────────────────────────────────────────────────────────────
object ConsolePrefs {
    private const val FILE = "console_prefs"
    private fun p(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun language(c: Context): String  = p(c).getString("language", "system") ?: "system"
    fun setLanguage(c: Context, v: String) = p(c).edit().putString("language", v).apply()
    fun theme(c: Context): String     = p(c).getString("theme", "system") ?: "system"
    fun setTheme(c: Context, v: String) = p(c).edit().putString("theme", v).apply()
    fun refresh(c: Context): String   = p(c).getString("refresh", "1s") ?: "1s"
    fun setRefresh(c: Context, v: String) = p(c).edit().putString("refresh", v).apply()
    fun fontScale(c: Context): Int    = p(c).getInt("font_scale", 100).coerceIn(80, 150)
    fun setFontScale(c: Context, v: Int) = p(c).edit().putInt("font_scale", v.coerceIn(80,150)).apply()
    fun haptics(c: Context): Boolean  = p(c).getBoolean("haptics", true)
    fun setHaptics(c: Context, v: Boolean) = p(c).edit().putBoolean("haptics", v).apply()
    fun copyToast(c: Context): Boolean = p(c).getBoolean("copy_toast", true)
    fun setCopyToast(c: Context, v: Boolean) = p(c).edit().putBoolean("copy_toast", v).apply()
}

// ── 颜色语义工具 ───────────────────────────────────────────────────────────────
@Composable fun successColor(): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (dark) ConsoleTokens.DarkTerminal else ConsoleTokens.LightTerminal
}
@Composable fun warnColor(): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (dark) ConsoleTokens.WarnDark else ConsoleTokens.WarnLight
}
@Composable fun errorColor(): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (dark) ConsoleTokens.ErrorDark else ConsoleTokens.ErrorLight
}
@Composable fun accentColor(): Color = MaterialTheme.colorScheme.primary

// ── 状态指示器：色块 + 文字 ────────────────────────────────────────────────────
@Composable
fun StatusChip(color: Color, label: String, modifier: Modifier = Modifier) {
    val animColor by animateColorAsState(color, label = "chip_color")
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(animColor.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(animColor)
        )
        Text(
            label,
            fontSize = 12.sp,
            color = animColor,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/** 旧版兼容（ConsoleRoot.kt 内部调用） */
@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(8.dp).clip(CircleShape).background(color))
}

@Composable
fun StatusLabel(color: Color, text: String) {
    StatusChip(color = color, label = text)
}

// ── 卡面：带左侧强调线 ─────────────────────────────────────────────────────────
@Composable
fun AccentCard(
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(accentColor)
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                content = content,
            )
        }
    }
}

// ── 信息行（label + value 单行） ───────────────────────────────────────────────
@Composable
fun InfoRow(label: String, value: String, mono: Boolean = false, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(100.dp),
        )
        Text(
            value,
            style = if (mono) MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    else MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

// ── 分区标题 ───────────────────────────────────────────────────────────────────
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(bottom = 6.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(3.dp, 14.dp)
                .clip(RoundedCornerShape(2.dp))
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

// ── 按钮三级 ───────────────────────────────────────────────────────────────────
/** 主要动作（实心）*/
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp),
                color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

/** 次要动作（描边）*/
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

/** 危险动作（红色描边）*/
@Composable
fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val color = errorColor()
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.border(1.dp, color.copy(alpha = if (enabled) 0.6f else 0.3f), RoundedCornerShape(10.dp)),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = color,
            disabledContentColor = color.copy(alpha = 0.4f),
        ),
        border = null,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

/** 旧版兼容 */
@Composable
fun ConsoleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    filled: Boolean = true,
) {
    if (filled) PrimaryButton(text, onClick, modifier, enabled, loading)
    else SecondaryButton(text, onClick, modifier, enabled, loading)
}

// ── 弹簧缩放点击反馈 ───────────────────────────────────────────────────────────
@Composable
fun Modifier.bounceTap(pressed: Boolean): Modifier {
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "bounce",
    )
    return this.scale(scale)
}

fun findActivity(context: Context?): Activity? {
    var c = context
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

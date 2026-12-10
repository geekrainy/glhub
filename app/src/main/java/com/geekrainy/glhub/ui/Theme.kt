package com.geekrainy.glhub.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

private val LightScheme = lightColorScheme(
    primary = Color(0xFF12628F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCFE5F6),
    onPrimaryContainer = Color(0xFF00263C),
    secondary = Color(0xFFA87718),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFBEBC7),
    onSecondaryContainer = Color(0xFF33240A),
    tertiary = Color(0xFF2F6D55),
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF14202B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14202B),
    surfaceVariant = Color(0xFFEDF2F7),
    onSurfaceVariant = Color(0xFF4A5B6B),
    outline = Color(0xFFB4C1CC),
    outlineVariant = Color(0xFFDCE4EB),
    error = Color(0xFFB3261E),
    // Material3 的分层表面色：弹窗、底部面板、下拉菜单都从这里取色。
    // 不显式给的话会退回默认的紫灰色系，和这套蓝灰主题打架。
    surfaceDim = Color(0xFFDDE4EB),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAFCFE),
    surfaceContainer = Color(0xFFF2F5F9),
    surfaceContainerHigh = Color(0xFFEDF1F6),
    surfaceContainerHighest = Color(0xFFE7EDF3),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF8DCBF2),
    onPrimary = Color(0xFF00344F),
    primaryContainer = Color(0xFF0B4A6E),
    onPrimaryContainer = Color(0xFFCFE5F6),
    secondary = Color(0xFFE7C578),
    onSecondary = Color(0xFF3E2E05),
    secondaryContainer = Color(0xFF574314),
    onSecondaryContainer = Color(0xFFFBEBC7),
    tertiary = Color(0xFF9AD3B6),
    background = Color(0xFF0E151B),
    onBackground = Color(0xFFE3E9EF),
    surface = Color(0xFF151E25),
    onSurface = Color(0xFFE3E9EF),
    surfaceVariant = Color(0xFF212D36),
    onSurfaceVariant = Color(0xFFB6C4D0),
    outline = Color(0xFF44535F),
    outlineVariant = Color(0xFF2A3742),
    error = Color(0xFFF2B8B5),
    surfaceDim = Color(0xFF0B1116),
    surfaceBright = Color(0xFF1D2831),
    surfaceContainerLowest = Color(0xFF0A0F14),
    surfaceContainerLow = Color(0xFF131B22),
    surfaceContainer = Color(0xFF18212A),
    surfaceContainerHigh = Color(0xFF1E2831),
    surfaceContainerHighest = Color(0xFF25303A),
)

/** 预设主题色的色种子，ARGB Long（0xAARRGGBB）。默认色不在列表里，用 null 表示。 */
data class AccentChoice(val argb: Long, val name: String)

/**
 * 代表性高亮色，取自知名 App 的品牌色，默认色单独用 null 表示。
 * 只放一行能排下的数量（含默认共 6 个）。
 */
object AccentPresets {
    val colors = listOf(
        AccentChoice(0xFF1677FFL, "支付宝蓝"),  // 支付宝
        AccentChoice(0xFF07C160L, "微信绿"),    // 微信
        AccentChoice(0xFFFF5000L, "淘宝橙"),    // 淘宝
        AccentChoice(0xFFE1251BL, "京东红"),    // 京东
        AccentChoice(0xFFFB7299L, "哔哩粉"),    // 哔哩哔哩
    )
}

// ---- 颜色工具 ----

/** 相对亮度（0..1），用来决定前景用黑还是白 */
private fun luminance(c: Color): Float =
    0.2126f * linear(c.red) + 0.7152f * linear(c.green) + 0.0722f * linear(c.blue)

private fun linear(channel: Float): Float =
    if (channel <= 0.04045f) channel / 12.92f else ((channel + 0.055f) / 1.055f).let { it * it * it }

/** 让 seed 在浅色主题下足够深、深色主题下足够亮，保证文字对比度 */
private fun adjustSeed(seed: Color, dark: Boolean): Color {
    val lum = luminance(seed)
    return if (dark) {
        if (lum < 0.28f) lerp(seed, Color.White, (0.28f - lum) * 0.85f) else seed
    } else {
        if (lum > 0.42f) lerp(seed, Color.Black, (lum - 0.42f) * 0.75f) else seed
    }
}

/**
 * 从色种子派生整套配色。
 *
 * - primary 用 seed 本身（按明暗微调亮度），浅色/深色分别保证对比度；
 * - onPrimary 按亮度自动取黑或白；
 * - primaryContainer 用 seed 与背景/表面色混合：浅色偏淡、深色偏暗；
 * - background / surface 等中性色轻微染上主色调，形成配套的「背景风格」，
 *   但混入比例很低（≤8%），不会盖过内容或破坏原有层次。
 */
private fun schemeFromAccent(seed: Color, dark: Boolean): ColorScheme {
    val base = if (dark) DarkScheme else LightScheme
    val primary = adjustSeed(seed, dark)
    val onPrimary = if (luminance(primary) > 0.42f) Color(0xFF0A1016) else Color.White
    // 前景要求更高对比，容器色按 0.55/0.4 混中性色
    val primaryContainer = if (dark)
        lerp(primary, base.surface, 0.68f)
    else
        lerp(primary, Color.White, 0.86f)
    val onPrimaryContainer = if (dark)
        lerp(primary, Color.White, 0.72f)
    else
        lerp(primary, Color.Black, 0.64f)

    // 背景风格：极低比例地把主色调染进中性表面
    val tint = if (dark) 0.07f else 0.045f
    fun tinted(neutral: Color, ratio: Float = tint) = lerp(neutral, primary, ratio)

    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        // 次级/三级色跟着主色走一点，整套配色更统一
        secondary = lerp(base.secondary, primary, 0.35f),
        secondaryContainer = lerp(primary, base.surface, if (dark) 0.78f else 0.90f),
        tertiary = lerp(base.tertiary, primary, 0.25f),
        tertiaryContainer = lerp(primary, base.surface, if (dark) 0.82f else 0.92f),
        background = tinted(base.background),
        onBackground = base.onBackground,
        surface = tinted(base.surface, tint * 0.6f),
        surfaceVariant = tinted(base.surfaceVariant, tint * 1.1f),
        surfaceDim = tinted(base.surfaceDim, tint * 0.7f),
        surfaceBright = tinted(base.surfaceBright, tint * 0.5f),
        surfaceContainerLowest = tinted(base.surfaceContainerLowest, tint * 0.4f),
        surfaceContainerLow = tinted(base.surfaceContainerLow, tint * 0.6f),
        surfaceContainer = tinted(base.surfaceContainer, tint * 0.9f),
        surfaceContainerHigh = tinted(base.surfaceContainerHigh, tint),
        surfaceContainerHighest = tinted(base.surfaceContainerHighest, tint * 1.2f),
    )
}

@Composable
fun GlhubTheme(
    dark: Boolean = isSystemInDarkTheme(),
    /** 主题色种子（ARGB Long）；null 用默认蓝色 */
    accentArgb: Long? = null,
    content: @Composable () -> Unit,
) {
    val scheme = if (accentArgb == null) {
        if (dark) DarkScheme else LightScheme
    } else {
        schemeFromAccent(Color(accentArgb), dark)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

package com.yixiang.xiangqi.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.core.view.WindowCompat
import com.yixiang.xiangqi.R
import com.yixiang.xiangqi.data.ThemeMode
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/** Bundled subset of LXGW WenKai (OFL 1.1) used for pieces, the river and display headings. */
val YixiangKai = FontFamily(Font(R.font.yixiang_kai_subset))

val LocalMotionEnabled = compositionLocalOf { true }
val LocalYixiangDark = compositionLocalOf { false }

/**
 * Brand palette: celadon green primary (distinct from the red error colour and the
 * vermilion / ink pieces), with the surfaces and text roles of Miuix kept intact.
 */
private val YixiangLightColors = lightColorScheme(
    primary = Color(0xFF176E66),
    onPrimary = Color.White,
    primaryVariant = Color(0xFF176E66),
    onPrimaryVariant = Color(0xFFB5E3DD),
    primaryContainer = Color(0xFF2C8F85),
    onPrimaryContainer = Color.White,
    disabledPrimary = Color(0xFFB9DED9),
    disabledOnPrimary = Color(0xFFF0FAF8),
    disabledPrimaryButton = Color(0xFFB9DED9),
    disabledOnPrimaryButton = Color.White,
    disabledPrimarySlider = Color(0xFFA6D3CE),
    tertiaryContainer = Color(0xFFE3F2F0),
    onTertiaryContainer = Color(0xFF176E66),
    tertiaryContainerVariant = Color(0xFFE3F2F0),
)

private val YixiangDarkColors = darkColorScheme(
    primary = Color(0xFF5FC9BC),
    onPrimary = Color(0xFF062A26),
    primaryVariant = Color(0xFF3EA99D),
    onPrimaryVariant = Color(0xFF062A26),
    primaryContainer = Color(0xFF2B7F76),
    onPrimaryContainer = Color.White,
    disabledPrimary = Color(0xFF21423F),
    disabledOnPrimary = Color(0xFF627F7C),
    disabledPrimaryButton = Color(0xFF21423F),
    disabledOnPrimaryButton = Color(0xFF627F7C),
    disabledPrimarySlider = Color(0xFF335652),
    tertiaryContainer = Color(0xFF11302D),
    onTertiaryContainer = Color(0xFF5FC9BC),
    tertiaryContainerVariant = Color(0xFF163B37),
)

@Composable
fun YixiangTheme(
    mode: ThemeMode,
    motionEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val miuixMode = when (mode) {
        ThemeMode.SYSTEM -> ColorSchemeMode.System
        ThemeMode.LIGHT -> ColorSchemeMode.Light
        ThemeMode.DARK -> ColorSchemeMode.Dark
    }
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val controller = remember(miuixMode) {
        ThemeController(
            colorSchemeMode = miuixMode,
            lightColors = YixiangLightColors,
            darkColors = YixiangDarkColors,
        )
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(
        LocalMotionEnabled provides motionEnabled,
        LocalYixiangDark provides dark,
    ) {
        MiuixTheme(controller = controller, content = content)
    }
}

/** Board colours (centralised tokens; no per-component literals). */
data class BoardPalette(
    val top: Color,
    val bottom: Color,
    val grid: Color,
    val gridStrong: Color,
    val riverText: Color,
    val coordinate: Color,
    val pieceFaceLight: Color,
    val pieceFace: Color,
    val pieceRim: Color,
    val pieceShadow: Color,
    val redInk: Color,
    val blackInk: Color,
    val highlight: Color,
)

fun boardPalette(dark: Boolean, highlight: Color): BoardPalette = if (dark) {
    BoardPalette(
        top = Color(0xFF2E2925),
        bottom = Color(0xFF1F1B18),
        grid = Color(0xFFB9A88F).copy(alpha = 0.55f),
        gridStrong = Color(0xFFD8C7AC).copy(alpha = 0.75f),
        riverText = Color(0xFFC7B594).copy(alpha = 0.65f),
        coordinate = Color(0xFFC7B594).copy(alpha = 0.6f),
        pieceFaceLight = Color(0xFF52483D),
        pieceFace = Color(0xFF362F28),
        pieceRim = Color(0xFF7C6B55),
        pieceShadow = Color.Black.copy(alpha = 0.55f),
        redInk = Color(0xFFF0786C),
        blackInk = Color(0xFFEDE4D6),
        highlight = highlight,
    )
} else {
    BoardPalette(
        top = Color(0xFFF6EAD5),
        bottom = Color(0xFFEEDCBD),
        grid = Color(0xFF8B6A45).copy(alpha = 0.62f),
        gridStrong = Color(0xFF7A5A38).copy(alpha = 0.85f),
        riverText = Color(0xFF94714A).copy(alpha = 0.7f),
        coordinate = Color(0xFF8B6A45).copy(alpha = 0.8f),
        pieceFaceLight = Color(0xFFFFFDF6),
        pieceFace = Color(0xFFF1E3C8),
        pieceRim = Color(0xFFB99B6E),
        pieceShadow = Color(0xFF4A3520).copy(alpha = 0.35f),
        redInk = Color(0xFFB3342A),
        blackInk = Color(0xFF2A2620),
        highlight = highlight,
    )
}

/** Dark flag derived from the resolved Miuix surface, used for non-theme drawings. */
fun isDarkSurface(color: Color): Boolean = color.luminance() < 0.5f

/** Semantic colour for a move-quality tag (never colour alone: tags always carry a label). */
@Composable
fun qualityColor(quality: com.yixiang.xiangqi.game.MoveQuality): Color {
    val dark = LocalYixiangDark.current
    val scheme = MiuixTheme.colorScheme
    return when (quality) {
        com.yixiang.xiangqi.game.MoveQuality.BEST -> scheme.primary
        com.yixiang.xiangqi.game.MoveQuality.GOOD -> if (dark) Color(0xFF74C493) else Color(0xFF2E7D4F)
        com.yixiang.xiangqi.game.MoveQuality.OK -> scheme.onSurfaceVariantSummary
        com.yixiang.xiangqi.game.MoveQuality.INACCURATE -> if (dark) Color(0xFFE0BD63) else Color(0xFF966A00)
        com.yixiang.xiangqi.game.MoveQuality.MISTAKE -> scheme.error
        com.yixiang.xiangqi.game.MoveQuality.BLUNDER -> scheme.error
    }
}

/** Side colours for red / black player chrome and the evaluation bar. */
data class SidePalette(val red: Color, val black: Color)

fun sidePalette(dark: Boolean): SidePalette = if (dark) {
    SidePalette(red = Color(0xFFF0786C), black = Color(0xFFD9D2C7))
} else {
    SidePalette(red = Color(0xFFB3342A), black = Color(0xFF2A2620))
}

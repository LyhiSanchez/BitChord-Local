package com.music.bitchord.ui.theme

import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * High-chroma luminous Pastel Rainbow gradient matching the BitChord Local app icon:
 * Sky Blue / Periwinkle -> Vibrant Lavender / Violet -> Warm Coral Peach -> Bright Rose / Magenta Pink.
 */
val PastelRainbowColors: List<Color> = listOf(
    Color(0xFF6BB2FF), // Sky Blue / Periwinkle
    Color(0xFFA87BFF), // Vibrant Lavender / Violet
    Color(0xFFFF8C82), // Warm Coral Peach
    Color(0xFFFF5EA8), // Bright Rose / Magenta Pink
)

/** Dark-mode alias (uses the exact high-chroma icon gradient stops). */
val PastelRainbowDarkColors: List<Color> = PastelRainbowColors

/**
 * Light-mode foreground stops: same vibrant high-chroma icon spectrum,
 * slightly deepened (~12% darker) only where needed for crisp Light-mode legibility
 * while keeping the exact Sky Blue -> Lavender -> Coral Peach -> Rose Pink identity.
 */
val PastelRainbowLightColors: List<Color> = listOf(
    Color(0xFF3E8EF7), // Vivid Sky Blue
    Color(0xFF8A56F5), // Vivid Lavender
    Color(0xFFEC5E54), // Vivid Coral Peach
    Color(0xFFE03486), // Vivid Rose Magenta
)

/**
 * Unified accent token supporting both solid accent colors and vibrant Pastel Rainbow mode.
 * Exposed via [LocalAccentBrushSpec] so every module (`sharedUi` and `app`) can tint
 * active under-glass nav items, sliding glass pills, active buttons, chips, sliders,
 * and subtle top/bottom glow masks consistently.
 */
@Immutable
data class AccentBrushSpec(
    val isRainbow: Boolean = false,
    val isMonochrome: Boolean = false,
    val darkTheme: Boolean = true,
    val solidColor: Color = Color(0xFFFA2D48),
    val onSolidColor: Color = Color.White,
) {
    /** Vivid foreground colors for icons, labels, active strokes, and sliders. */
    val foregroundColors: List<Color>
        get() = when {
            isRainbow -> if (darkTheme) PastelRainbowDarkColors else PastelRainbowLightColors
            else -> listOf(solidColor, solidColor)
        }

    /** Luminous icon-matched spectrum for buttons, swatches, and ambient edge glows. */
    val glowColors: List<Color>
        get() = when {
            isRainbow -> PastelRainbowColors
            else -> listOf(solidColor, solidColor)
        }

    /** Horizontal/diagonal vivid brush for active icons, labels, and sliders. */
    fun horizontalBrush(alpha: Float = 1f): Brush =
        if (isRainbow) {
            Brush.linearGradient(
                colors = foregroundColors.map { it.copy(alpha = it.alpha * alpha) },
            )
        } else {
            SolidColor(solidColor.copy(alpha = solidColor.alpha * alpha))
        }

    /** Diagonal icon-matched brush for buttons, FABs, and swatch badges. */
    fun linearBrush(alpha: Float = 1f): Brush =
        if (isRainbow) {
            Brush.linearGradient(
                colors = glowColors.map { it.copy(alpha = it.alpha * alpha) },
            )
        } else {
            SolidColor(solidColor.copy(alpha = solidColor.alpha * alpha))
        }

    /** Horizontal luminous glow brush for viewport edge masks and card light catches. */
    fun glowHorizontalBrush(alpha: Float): Brush =
        if (isRainbow) {
            Brush.horizontalGradient(glowColors.map { it.copy(alpha = alpha) })
        } else {
            SolidColor(solidColor.copy(alpha = alpha))
        }

    /** Sweep brush for circular swatches and rings. */
    fun sweepBrush(): Brush =
        if (isRainbow) {
            Brush.sweepGradient(glowColors + glowColors.first())
        } else {
            SolidColor(solidColor)
        }
}

val LocalAccentBrushSpec = staticCompositionLocalOf { AccentBrushSpec() }

/** Liquid Glass clarity (`0f` = Tinted ↔ `1f` = 100% Clear, default `1f`). */
val LocalGlassClarity = staticCompositionLocalOf { 1f }

/** Whether decorative specular glass outlines/borders are shown (default `true`). */
val LocalGlassOutlines = staticCompositionLocalOf { true }

/**
 * Applies [spec]'s vibrant Pastel Rainbow diagonal gradient across drawn content using
 * an offscreen GPU `SrcIn` pass when [enabled] and [AccentBrushSpec.isRainbow] are true.
 * Zero extra work when using a solid accent color.
 */
fun Modifier.accentForegroundBrush(
    spec: AccentBrushSpec,
    enabled: Boolean = true,
    alpha: Float = 1f,
): Modifier = if (enabled && spec.isRainbow) {
    this
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.linearGradient(
                    colors = spec.foregroundColors.map { it.copy(alpha = it.alpha * alpha) },
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
                blendMode = BlendMode.SrcIn,
            )
        }
} else {
    this
}

/**
 * Adds a delicate Liquid Glass light-catch mask along the top and bottom edges of a card
 * plus a subtle translucent specular border. Works at 60fps via `drawWithCache`.
 */
@Composable
fun Modifier.luminousGlassCardBorder(
    shape: Shape,
    darkTheme: Boolean,
    accent: AccentBrushSpec = LocalAccentBrushSpec.current,
    topEdgeHeight: Dp = 18.dp,
    bottomEdgeHeight: Dp = 16.dp,
    borderWidth: Dp = 0.75.dp,
): Modifier {
    val rimBrush = if (accent.isRainbow) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (darkTheme) 0.30f else 0.74f),
            0.35f to PastelRainbowColors[0].copy(alpha = if (darkTheme) 0.22f else 0.22f),
            0.70f to PastelRainbowColors[3].copy(alpha = if (darkTheme) 0.20f else 0.18f),
            1f to Color.White.copy(alpha = if (darkTheme) 0.22f else 0.56f),
        )
    } else {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (darkTheme) 0.28f else 0.70f),
            0.45f to Color.White.copy(alpha = if (darkTheme) 0.08f else 0.18f),
            1f to Color.White.copy(alpha = if (darkTheme) 0.18f else 0.45f),
        )
    }

    return this
        .drawWithCache {
            val topH = topEdgeHeight.toPx().coerceAtMost(size.height * 0.42f)
            val bottomH = bottomEdgeHeight.toPx().coerceAtMost(size.height * 0.38f)
            val topHighlight = Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (darkTheme) 0.20f else 0.36f),
                0.35f to Color.White.copy(alpha = if (darkTheme) 0.06f else 0.12f),
                1f to Color.Transparent,
                startY = 0f,
                endY = topH,
            )
            val bottomHighlight = Brush.verticalGradient(
                0f to Color.Transparent,
                0.65f to Color.White.copy(alpha = if (darkTheme) 0.05f else 0.09f),
                1f to Color.White.copy(alpha = if (darkTheme) 0.14f else 0.22f),
                startY = size.height - bottomH,
                endY = size.height,
            )
            val hairlineTop = Brush.horizontalGradient(
                if (accent.isRainbow) {
                    PastelRainbowColors.map { it.copy(alpha = if (darkTheme) 0.34f else 0.28f) }
                } else {
                    listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = if (darkTheme) 0.32f else 0.65f),
                        Color.Transparent,
                    )
                },
            )
            val hairlineBottom = Brush.horizontalGradient(
                if (accent.isRainbow) {
                    PastelRainbowColors.reversed().map { it.copy(alpha = if (darkTheme) 0.24f else 0.20f) }
                } else {
                    listOf(
                        Color.Transparent,
                        accent.solidColor.copy(alpha = if (darkTheme) 0.20f else 0.16f),
                        Color.Transparent,
                    )
                },
            )
            onDrawWithContent {
                drawContent()
                drawRect(brush = topHighlight, topLeft = Offset.Zero, size = Size(size.width, topH))
                drawRect(
                    brush = bottomHighlight,
                    topLeft = Offset(0f, size.height - bottomH),
                    size = Size(size.width, bottomH),
                )
                val linePx = 1.dp.toPx()
                drawRect(brush = hairlineTop, topLeft = Offset.Zero, size = Size(size.width, linePx))
                drawRect(
                    brush = hairlineBottom,
                    topLeft = Offset(0f, size.height - linePx),
                    size = Size(size.width, linePx),
                )
            }
        }
        .border(borderWidth, rimBrush, shape)
}

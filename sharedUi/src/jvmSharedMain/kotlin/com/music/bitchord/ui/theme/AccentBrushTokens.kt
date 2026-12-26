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
 * Harmonious Pastel Rainbow spectrum for Dark Mode surfaces (black / charcoal glass).
 * High luminance (> 0.65) gives strong WCAG AA/AAA readability for icons and labels
 * without harsh neon saturation.
 */
val PastelRainbowDarkColors: List<Color> = listOf(
    Color(0xFFF8BBD0), // Pastel pink
    Color(0xFFFFCCBC), // Soft peach
    Color(0xFFFFF3B0), // Butter yellow
    Color(0xFFB9F3D6), // Soft mint
    Color(0xFFB5E2FA), // Sky blue
    Color(0xFFD7C4FF), // Pastel lavender
)

/**
 * Harmonious Pastel Rainbow spectrum tuned for Light Mode surfaces (white / frosted light glass).
 * Deeper pastel values keep WCAG AA legibility (~4.5:1 to 6.2:1 against white)
 * while staying soft and cohesive with the Liquid Glass palette.
 */
val PastelRainbowLightColors: List<Color> = listOf(
    Color(0xFFC84B78), // Rose pastel
    Color(0xFFC45E3B), // Warm peach
    Color(0xFF9A7418), // Soft honey
    Color(0xFF20825D), // Sage mint
    Color(0xFF2B6CB0), // Sky cerulean
    Color(0xFF6B4EAA), // Soft iris lavender
)

/**
 * Unified accent token supporting both solid accent colors and Pastel Rainbow mode.
 * Exposed via [LocalAccentBrushSpec] so every module (`sharedUi` and `app`) can tint
 * active navigation tabs, sliding glass pills, segmented controls, toggles, sliders,
 * and luminous edge masks consistently.
 */
@Immutable
data class AccentBrushSpec(
    val isRainbow: Boolean = false,
    val isMonochrome: Boolean = false,
    val darkTheme: Boolean = true,
    val solidColor: Color = Color(0xFFFA2D48),
    val onSolidColor: Color = Color.White,
) {
    /** Colors used for foreground icons, labels, active strokes, and filled pills. */
    val foregroundColors: List<Color>
        get() = when {
            isRainbow -> if (darkTheme) PastelRainbowDarkColors else PastelRainbowLightColors
            else -> listOf(solidColor, solidColor)
        }

    /** Soft luminous pastel colors used for ambient edge glows and specular glass catches. */
    val glowColors: List<Color>
        get() = when {
            isRainbow -> PastelRainbowDarkColors
            else -> listOf(solidColor, solidColor)
        }

    /** Horizontal brush for active icons, labels, sliders, and filled accent controls. */
    fun horizontalBrush(alpha: Float = 1f): Brush =
        if (isRainbow) {
            Brush.horizontalGradient(foregroundColors.map { it.copy(alpha = it.alpha * alpha) })
        } else {
            SolidColor(solidColor.copy(alpha = solidColor.alpha * alpha))
        }

    /** Diagonal brush for buttons, FABs, and swatch badges. */
    fun linearBrush(alpha: Float = 1f): Brush =
        if (isRainbow) {
            Brush.linearGradient(foregroundColors.map { it.copy(alpha = it.alpha * alpha) })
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
            Brush.sweepGradient(foregroundColors + foregroundColors.first())
        } else {
            SolidColor(solidColor)
        }
}

val LocalAccentBrushSpec = staticCompositionLocalOf { AccentBrushSpec() }

/**
 * Applies [spec]'s Pastel Rainbow gradient across drawn content using an offscreen
 * GPU `SrcIn` pass when [enabled] and [AccentBrushSpec.isRainbow] are true.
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
                brush = spec.horizontalBrush(alpha),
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
            0f to Color.White.copy(alpha = if (darkTheme) 0.30f else 0.72f),
            0.35f to (if (darkTheme) PastelRainbowDarkColors[5] else PastelRainbowLightColors[5]).copy(
                alpha = if (darkTheme) 0.16f else 0.18f,
            ),
            0.70f to (if (darkTheme) PastelRainbowDarkColors[0] else PastelRainbowLightColors[0]).copy(
                alpha = if (darkTheme) 0.14f else 0.14f,
            ),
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
                    PastelRainbowDarkColors.map { it.copy(alpha = if (darkTheme) 0.28f else 0.22f) }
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
                    PastelRainbowDarkColors.reversed().map { it.copy(alpha = if (darkTheme) 0.20f else 0.16f) }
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
                // Soft top glass light catch
                drawRect(brush = topHighlight, topLeft = Offset.Zero, size = Size(size.width, topH))
                // Soft bottom glass light catch
                drawRect(
                    brush = bottomHighlight,
                    topLeft = Offset(0f, size.height - bottomH),
                    size = Size(size.width, bottomH),
                )
                // Specular top & bottom 1px light lines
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

/*
 * Vendored from Kyant0/backdrop v2.0.0 (io.github.kyant0:backdrop)
 * https://github.com/Kyant0/backdrop — Copyright 2025 Kyant0, Apache License 2.0
 *
 * Vendored so the library ships as source with this app (binary AARs compiled
 * against older Compose broke at runtime) and to add a backdrop resolution
 * scale for cheaper effect rendering. KMP expect/actual declarations were
 * merged into this single Android source set. Package renamed accordingly.
 */
package com.music.bitchord.ui.components.backdrop.effects

import androidx.annotation.FloatRange
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.fastCoerceAtLeast
import androidx.compose.ui.util.fastCoerceAtMost
import com.music.bitchord.ui.components.backdrop.BackdropEffectScope
import com.music.bitchord.ui.components.backdrop.internal.LiquidGlassEdgeRefractionShaderString
import com.music.bitchord.ui.components.backdrop.internal.LiquidGlassPillRefractionShaderString
import com.music.bitchord.ui.components.backdrop.internal.RoundedRectRefractionShaderString
import com.music.bitchord.ui.components.backdrop.internal.RoundedRectRefractionWithDispersionShaderString
import com.music.bitchord.ui.components.backdrop.internal.RuntimeShaderEffect
import com.music.bitchord.ui.components.backdrop.isRuntimeShaderSupported

/**
 * Strong optical AGSL lens refraction for the draggable Liquid Glass selection pill.
 * Reuses a cached [android.graphics.RuntimeShader] instance and only updates uniforms
 * per frame (zero shader reallocations).
 */
fun BackdropEffectScope.liquidGlassPillRefraction(
    refractionStrength: Float,
    dispersionPx: Float,
    zoom: Float,
    bevelFraction: Float = 0.25f,
    dragProgress: Float = 0f,
    rimIntensity: Float = 1f,
    isDark: Boolean = true,
) {
    if (!isRuntimeShaderSupported()) return
    val w = size.width
    val h = size.height
    if (w <= 1f || h <= 1f) return

    val pad = padding
    val layerW = w + pad * 2f
    val layerH = h + pad * 2f
    val cornerRadius = cornerRadii?.firstOrNull() ?: (minOf(w, h) * 0.5f)
    val shader = obtainRuntimeShader(
        "LiquidGlassPillRefraction",
        LiquidGlassPillRefractionShaderString,
    )
    shader.apply {
        setFloatUniform("resolution", layerW, layerH)
        setFloatUniform("pillRect", pad, pad, pad + w, pad + h)
        setFloatUniform("cornerRadius", cornerRadius)
        setFloatUniform("refractionStrength", refractionStrength.fastCoerceAtLeast(0f))
        setFloatUniform("dispersion", dispersionPx.fastCoerceAtLeast(0f))
        setFloatUniform("zoom", zoom.fastCoerceAtLeast(1f))
        setFloatUniform("bevelFraction", bevelFraction.coerceIn(0.14f, 0.40f))
        setFloatUniform("dragProgress", dragProgress.coerceIn(0f, 1f))
        setFloatUniform("rimIntensity", rimIntensity.coerceIn(0f, 1f))
        setFloatUniform("isDark", if (isDark) 1f else 0f)
    }
    effect(RuntimeShaderEffect(shader, "content"))
}

/**
 * Lighter AGSL edge-refraction border for the outer floating dock and mini-player pill,
 * gently bending scrolling content along the curved top/bottom glass edges.
 */
fun BackdropEffectScope.liquidGlassEdgeRefraction(
    refractionStrength: Float,
    dispersionPx: Float,
    bevelFraction: Float = 0.20f,
    rimIntensity: Float = 0.75f,
    isDark: Boolean = true,
) {
    if (!isRuntimeShaderSupported()) return
    if (refractionStrength <= 0f) return
    val w = size.width
    val h = size.height
    if (w <= 1f || h <= 1f) return

    val pad = padding
    val layerW = w + pad * 2f
    val layerH = h + pad * 2f
    val cornerRadius = cornerRadii?.firstOrNull() ?: (minOf(w, h) * 0.5f)
    val shader = obtainRuntimeShader(
        "LiquidGlassEdgeRefraction",
        LiquidGlassEdgeRefractionShaderString,
    )
    shader.apply {
        setFloatUniform("resolution", layerW, layerH)
        setFloatUniform("pillRect", pad, pad, pad + w, pad + h)
        setFloatUniform("cornerRadius", cornerRadius)
        setFloatUniform("refractionStrength", refractionStrength.fastCoerceAtLeast(0f))
        setFloatUniform("dispersion", dispersionPx.fastCoerceAtLeast(0f))
        setFloatUniform("bevelFraction", bevelFraction.coerceIn(0.10f, 0.32f))
        setFloatUniform("rimIntensity", rimIntensity.coerceIn(0f, 1f))
        setFloatUniform("isDark", if (isDark) 1f else 0f)
    }
    effect(RuntimeShaderEffect(shader, "content"))
}

fun BackdropEffectScope.lens(
    @FloatRange(from = 0.0) refractionHeight: Float,
    @FloatRange(from = 0.0) refractionAmount: Float,
    depthEffect: Boolean = false,
    chromaticAberration: Boolean = false,
    magnification: Float = 1f,
) {
    if (!isRuntimeShaderSupported()) return
    if (refractionHeight <= 0f || refractionAmount <= 0f) return

    if (padding > 0f) {
        padding = (padding - refractionHeight).fastCoerceAtLeast(0f)
    }

    val cornerRadii = cornerRadii
    val effect =
        if (cornerRadii != null) {
            val shader =
                if (!chromaticAberration) {
                    obtainRuntimeShader(
                        "Refraction",
                        RoundedRectRefractionShaderString
                    )
                } else {
                    obtainRuntimeShader(
                        "RefractionWithDispersion",
                        RoundedRectRefractionWithDispersionShaderString
                    )
                }
            shader.apply {
                setFloatUniform("size", size.width, size.height)
                setFloatUniform("offset", -padding, -padding)
                setFloatUniform("cornerRadii", cornerRadii)
                setFloatUniform("refractionHeight", refractionHeight)
                setFloatUniform("refractionAmount", -refractionAmount)
                setFloatUniform("depthEffect", if (depthEffect) 1f else 0f)
                if (chromaticAberration) {
                    setFloatUniform("chromaticAberration", 1f)
                    setFloatUniform("magnification", magnification)
                }
            }
            RuntimeShaderEffect(shader, "content")
        } else {
            throwUnsupportedSDFException()
        }
    effect(effect)
}

// Vendored change: support for io.github.kyant0:shapes' RoundedRectangularShape was
// dropped so the vendored sources have no external dependency; this app only passes
// CornerBasedShape here.
private val BackdropEffectScope.cornerRadii: FloatArray?
    get() = when (val shape = shape) {
        is AbsoluteRoundedCornerShape -> {
            val size = size
            val maxRadius = size.minDimension / 2f
            val topLeft = shape.topStart.toPx(size, this)
            val topRight = shape.topEnd.toPx(size, this)
            val bottomRight = shape.bottomEnd.toPx(size, this)
            val bottomLeft = shape.bottomStart.toPx(size, this)
            floatArrayOf(
                topLeft.fastCoerceAtMost(maxRadius),
                topRight.fastCoerceAtMost(maxRadius),
                bottomRight.fastCoerceAtMost(maxRadius),
                bottomLeft.fastCoerceAtMost(maxRadius)
            )
        }

        is CornerBasedShape -> {
            val size = size
            val maxRadius = size.minDimension / 2f
            val isLtr = layoutDirection == LayoutDirection.Ltr
            val topLeft =
                if (isLtr) shape.topStart.toPx(size, this)
                else shape.topEnd.toPx(size, this)
            val topRight =
                if (isLtr) shape.topEnd.toPx(size, this)
                else shape.topStart.toPx(size, this)
            val bottomRight =
                if (isLtr) shape.bottomEnd.toPx(size, this)
                else shape.bottomStart.toPx(size, this)
            val bottomLeft =
                if (isLtr) shape.bottomStart.toPx(size, this)
                else shape.bottomEnd.toPx(size, this)
            floatArrayOf(
                topLeft.fastCoerceAtMost(maxRadius),
                topRight.fastCoerceAtMost(maxRadius),
                bottomRight.fastCoerceAtMost(maxRadius),
                bottomLeft.fastCoerceAtMost(maxRadius)
            )
        }

        else -> null
    }

private fun throwUnsupportedSDFException(): Nothing {
    throw UnsupportedOperationException(
        "Only RoundedRectangularShape or CornerBasedShape is supported in lens effects."
    )
}

package com.music.bitchord.ui.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.graphics.fadingEdges
import com.music.bitchord.ui.haptics.HapticsSettings
import com.music.bitchord.ui.player.PlayerSettings
import com.music.bitchord.ui.theme.LocalAccentBrushSpec
import com.music.bitchord.ui.theme.PastelRainbowDarkColors
import com.music.bitchord.ui.theme.accentForegroundBrush
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Unified Liquid Glass sliding-pill segmented control used across Explore,
 * Library (`Songs / Albums / Artists / Folders`), Replay (`Weekly / Monthly / Yearly / Lifetime`),
 * and Settings.
 *
 * Features:
 * - Both tap and smooth horizontal drag across segments with spring snap & haptic ticks.
 * - Single source of truth for the live pill bounds (`pillRect`), driving both the
 *   refracted glass pill capsule and the dual-pass Base + Accent label overlay.
 * - Real-time overlap-driven Accent tinting (solid color or Pastel Rainbow gradient)
 *   as the glass pill glides across labels during drag or spring transition.
 */
@Composable
fun PillSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Segments shown but not offered: their labels dimmed, taps ignored. */
    disabled: Set<Int> = emptySet(),
) {
    if (options.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val darkTheme = !light
    val accent = LocalAccentBrushSpec.current

    val trackColor = if (light) {
        Color(0xFF8E8E98).copy(alpha = 0.14f)
    } else {
        Color(0xFF767680).copy(alpha = 0.22f)
    }
    val trackRim = remember(light) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (light) 0.68f else 0.24f),
            0.5f to (if (light) Color.Black else Color.White).copy(alpha = 0.06f),
            1f to Color.White.copy(alpha = if (light) 0.44f else 0.14f),
        )
    }

    val baseLabelColor = (if (light) Color(0xFF1C1C1E) else Color.White).copy(alpha = 0.72f)
    val accentLabelColor = when {
        accent.isMonochrome -> if (light) Color.Black else Color.White
        else -> accent.solidColor
    }
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val selected = selectedIndex.takeIf { it in options.indices }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentDisabled by rememberUpdatedState(disabled)
    val currentEnabled by rememberUpdatedState(enabled)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(TrackShape)
            .background(trackColor)
            .border(0.75.dp, trackRim, TrackShape),
    ) {
        val inset = with(density) { TRACK_PADDING.toPx() }
        val labelPadding = with(density) { LABEL_PADDING.toPx() }
        val viewport = constraints.maxWidth.toFloat()
        val room = viewport - inset * 2f
        val natural = remember(options, style, measurer, density) {
            options.map { label ->
                measurer.measure(label, style, maxLines = 1, softWrap = false).size.width + labelPadding * 2f
            }
        }
        val needed = natural.sum()
        val scrolls = needed > room
        val widths = when {
            scrolls -> natural
            natural.max() * options.size <= room -> List(options.size) { room / options.size }
            else -> natural.map { it + (room - needed) / options.size }
        }
        val starts = widths.runningFold(inset) { start, width -> start + width }
        val contentWidth = if (scrolls) needed + inset * 2f else viewport

        var isDragging by remember { mutableStateOf(false) }
        var dragCenterX by remember { mutableFloatStateOf(0f) }
        var lastHapticIdx by remember { mutableIntStateOf(selected ?: -1) }

        LaunchedEffect(selected) {
            if (!isDragging) {
                lastHapticIdx = selected ?: -1
            }
        }

        // Resolve which segment index a horizontal X coordinate falls into.
        fun indexForX(x: Float): Int {
            for (i in options.indices) {
                if (x <= starts[i] + widths[i]) return i
            }
            return options.lastIndex
        }

        val targetStart = when {
            isDragging -> {
                val idx = indexForX(dragCenterX)
                val w = widths[idx]
                (dragCenterX - w / 2f).coerceIn(inset, (contentWidth - inset - w).coerceAtLeast(inset))
            }
            selected != null -> starts[selected]
            else -> 0f
        }
        val targetWidth = when {
            isDragging -> widths[indexForX(dragCenterX)]
            selected != null -> widths[selected]
            else -> 0f
        }

        val motion: AnimationSpec<Float> = if (reduceAnimation || isDragging) {
            snap()
        } else {
            spring(dampingRatio = PILL_DAMPING, stiffness = PILL_STIFFNESS)
        }
        val pillStart by animateFloatAsState(targetStart, motion, label = "segmentStart")
        val pillWidth by animateFloatAsState(targetWidth, motion, label = "segmentWidth")

        val scroll = rememberScrollState()
        val placed = remember { booleanArrayOf(false) }
        LaunchedEffect(selected, natural, viewport) {
            if (!scrolls || selected == null) return@LaunchedEffect
            val max = snapshotFlow { scroll.maxValue }.first { it > 0 }
            val centred = (starts[selected] + widths[selected] / 2f - viewport / 2f).roundToInt().coerceIn(0, max)
            if (placed[0] && !reduceAnimation) scroll.animateScrollTo(centred) else scroll.scrollTo(centred)
            placed[0] = true
        }

        val pillFillModifier = when {
            accent.isRainbow -> Modifier.background(
                accent.glowHorizontalBrush(alpha = if (darkTheme) 0.18f else 0.14f),
            )
            accent.isMonochrome -> Modifier.background(
                if (light) Color.White.copy(alpha = 0.86f) else Color.White.copy(alpha = 0.18f),
            )
            else -> Modifier.background(
                accent.solidColor.copy(alpha = if (darkTheme) 0.18f else 0.14f),
            )
        }

        Box(
            Modifier
                .fillMaxWidth()
                .then(
                    if (scrolls) {
                        val fadePx = with(density) { EDGE_FADE.toPx() }
                        Modifier
                            .fadingEdges(
                                EDGE_FADE,
                                start = { scroll.value / fadePx },
                                end = { (scroll.maxValue - scroll.value) / fadePx },
                            )
                            .horizontalScroll(scroll)
                    } else {
                        Modifier
                    },
                ),
        ) {
            Box(
                Modifier
                    .width(with(density) { contentWidth.toDp() })
                    .padding(vertical = TRACK_PADDING)
                    .then(
                        if (!scrolls && enabled) {
                            Modifier.pointerInput(options.size, contentWidth) {
                                detectHorizontalDragGestures(
                                    onDragStart = { offset ->
                                        if (!currentEnabled) return@detectHorizontalDragGestures
                                        isDragging = true
                                        dragCenterX = offset.x.coerceIn(inset, contentWidth - inset)
                                        val idx = indexForX(dragCenterX)
                                        lastHapticIdx = idx
                                    },
                                    onDragCancel = {
                                        isDragging = false
                                    },
                                    onDragEnd = {
                                        if (isDragging) {
                                            val idx = indexForX(dragCenterX)
                                            isDragging = false
                                            if (idx !in currentDisabled && idx != currentSelected) {
                                                currentOnSelect(idx)
                                            }
                                        }
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        if (!isDragging) return@detectHorizontalDragGestures
                                        change.consume()
                                        dragCenterX = (dragCenterX + dragAmount).coerceIn(inset, contentWidth - inset)
                                        val idx = indexForX(dragCenterX)
                                        if (idx != lastHapticIdx && idx !in currentDisabled) {
                                            if (HapticsSettings.enabled) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            lastHapticIdx = idx
                                        }
                                    },
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                val clarity = com.music.bitchord.ui.theme.LocalGlassClarity.current
                val showOutlines = com.music.bitchord.ui.theme.LocalGlassOutlines.current
                val clearFactor = 1f - 0.50f * clarity

                // Liquid Glass sliding pill rendered BEHIND the labels (0f blur on text).
                if (selected != null || isDragging) {
                    val dragStretch = if (isDragging) 1.05f else {
                        val lag = if (targetWidth > 0f) (abs(targetStart - pillStart) / targetWidth).coerceIn(0f, 1f) else 0f
                        1f + lag * 0.08f
                    }
                    Box(
                        Modifier
                            .matchParentSize()
                            .layout { measurable, constraints ->
                                val width = pillWidth.roundToInt().coerceAtLeast(0)
                                val placeable = measurable.measure(Constraints.fixed(width, constraints.maxHeight))
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.place(pillStart.roundToInt(), 0)
                                }
                            }
                            .graphicsLayer {
                                scaleX = dragStretch
                                scaleY = 1f / (1f + (dragStretch - 1f) * 0.35f)
                            }
                            .clip(PillShape)
                            .then(pillFillModifier)
                            .drawWithContent {
                                drawContent()
                                if (size.width <= 1f || size.height <= 1f) return@drawWithContent
                                val radius = size.height / 2f
                                val corner = CornerRadius(radius, radius)

                                // Delicate top-to-bottom internal sheen
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.White.copy(alpha = (if (darkTheme) 0.14f else 0.44f) * clearFactor),
                                        0.5f to Color.White.copy(alpha = (if (darkTheme) 0.02f else 0.06f) * clearFactor),
                                        1f to Color.White.copy(alpha = (if (darkTheme) 0.07f else 0.18f) * clearFactor),
                                    ),
                                    cornerRadius = corner,
                                )

                                // Refracted curved-end highlight falloff at left & right edges
                                val edgeBand = (radius * 0.9f / size.width).coerceIn(0.08f, 0.30f)
                                val leftTint = if (accent.isRainbow) com.music.bitchord.ui.theme.PastelRainbowColors[0] else Color.White
                                val rightTint = if (accent.isRainbow) com.music.bitchord.ui.theme.PastelRainbowColors[3] else Color.White
                                drawRoundRect(
                                    brush = Brush.horizontalGradient(
                                        colorStops = arrayOf(
                                            0f to leftTint.copy(alpha = if (darkTheme) 0.22f else 0.44f),
                                            edgeBand to Color.Transparent,
                                            (1f - edgeBand) to Color.Transparent,
                                            1f to rightTint.copy(alpha = if (darkTheme) 0.22f else 0.44f),
                                        ),
                                    ),
                                    cornerRadius = corner,
                                )

                                // Thin specular rim (controlled by Glass Outlines)
                                if (showOutlines) {
                                    val strokePx = 0.85.dp.toPx()
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            0f to Color.White.copy(alpha = if (darkTheme) 0.36f else 0.85f),
                                            0.5f to Color.White.copy(alpha = if (darkTheme) 0.09f else 0.20f),
                                            1f to Color.White.copy(alpha = if (darkTheme) 0.20f else 0.52f),
                                        ),
                                        topLeft = Offset(strokePx / 2f, strokePx / 2f),
                                        size = Size(size.width - strokePx, size.height - strokePx),
                                        cornerRadius = corner,
                                        style = Stroke(width = strokePx),
                                    )
                                }
                            },
                    )
                }

                // Shared capsule path builder for mutually exclusive Difference/Intersect clipping.
                fun pillCapsulePath(height: Float): androidx.compose.ui.graphics.Path? {
                    val rect = Rect(
                        left = pillStart,
                        top = 0f,
                        right = pillStart + pillWidth,
                        bottom = height,
                    )
                    if (rect.width <= 1f || rect.height <= 1f) return null
                    val radius = rect.height / 2f
                    return androidx.compose.ui.graphics.Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                rect = rect,
                                cornerRadius = CornerRadius(radius, radius),
                            ),
                        )
                    }
                }

                // Pass 1 (Monochrome Base): inverse-clipped with ClipOp.Difference so ZERO
                // white/monochrome pixels ever bleed underneath the Accent label inside the pill.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .drawWithContent {
                            val path = if (selected != null || isDragging) pillCapsulePath(size.height) else null
                            if (path != null) {
                                clipPath(path, clipOp = androidx.compose.ui.graphics.ClipOp.Difference) {
                                    this@drawWithContent.drawContent()
                                }
                            } else {
                                this@drawWithContent.drawContent()
                            }
                        },
                ) {
                    options.forEachIndexed { index, label ->
                        Box(
                            modifier = Modifier
                                .atX(starts[index])
                                .width(with(density) { widths[index].toDp() })
                                .clickable(
                                    enabled = enabled && index !in disabled,
                                    interactionSource = null,
                                    indication = null,
                                ) {
                                    if (index != selected) {
                                        if (HapticsSettings.enabled) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onSelect(index)
                                    }
                                }
                                .padding(vertical = LABEL_VERTICAL_PADDING),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = style,
                                color = if (index in disabled) baseLabelColor.copy(alpha = DISABLED_LABEL_ALPHA) else baseLabelColor,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                // Pass 2 (Accent Overlay): mutually exclusive ClipOp.Intersect on exact same
                // capsule path with IDENTICAL text style, font weight, padding, and coordinates.
                if (selected != null || isDragging) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .drawWithContent {
                                val path = pillCapsulePath(size.height) ?: return@drawWithContent
                                clipPath(path, clipOp = androidx.compose.ui.graphics.ClipOp.Intersect) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                            .accentForegroundBrush(accent, enabled = true),
                    ) {
                        options.forEachIndexed { index, label ->
                            Box(
                                modifier = Modifier
                                    .atX(starts[index])
                                    .width(with(density) { widths[index].toDp() })
                                    .padding(vertical = LABEL_VERTICAL_PADDING),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = style,
                                    color = if (index in disabled) accentLabelColor.copy(alpha = DISABLED_LABEL_ALPHA) else accentLabelColor,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Placed [x] pixels along. */
private fun Modifier.atX(x: Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.place(IntOffset(x.roundToInt(), 0)) }
}

private val TrackShape = SquirclePillShape()
private val PillShape = SquirclePillShape()

private val TRACK_PADDING = 4.dp
/** Compact horizontal padding so 4 segments (e.g. Songs | Albums | Artists | Folders) fit evenly without scrolling. */
private val LABEL_PADDING = 12.dp
private val LABEL_VERTICAL_PADDING = 9.dp
private val EDGE_FADE = 28.dp
private const val PILL_DAMPING = 0.80f
private const val PILL_STIFFNESS = 480f
private const val DISABLED_LABEL_ALPHA = 0.3f

package com.music.bitchord.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AccentBrushContrastTest {

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = fg.luminance().toDouble()
        val l2 = bg.luminance().toDouble()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun pastelRainbowMatchesExactIconStops() {
        assertEquals(
            listOf(
                Color(0xFF6BB2FF),
                Color(0xFFA87BFF),
                Color(0xFFFF8C82),
                Color(0xFFFF5EA8),
            ),
            PastelRainbowColors,
        )
    }

    @Test
    fun pastelRainbowDarkColorsMeetHighContrastOnDarkGlass() {
        val darkGlass = Color(0xFF141418)
        PastelRainbowDarkColors.forEachIndexed { idx, color ->
            val ratio = contrastRatio(color, darkGlass)
            assertTrue(
                ratio >= 5.5,
                "PastelRainbowDarkColors[$idx] contrast ratio $ratio is below 5.5 against dark glass",
            )
        }
    }

    @Test
    fun pastelRainbowLightColorsMeetCrispContrastOnLightGlass() {
        val lightGlass = Color(0xFFF6F6FA)
        PastelRainbowLightColors.forEachIndexed { idx, color ->
            val ratio = contrastRatio(color, lightGlass)
            assertTrue(
                ratio >= 3.0,
                "PastelRainbowLightColors[$idx] contrast ratio $ratio is below 3.0 against light glass",
            )
        }
    }
}

package com.flowbench.companion

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.flowbench.companion.data.ThemeColor
import com.flowbench.companion.ui.theme.scheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeColorTest {
    @Test
    fun storedKeysRoundTripAndUnknownKeysUseOriginalBlue() {
        ThemeColor.entries.forEach { assertEquals(it, ThemeColor.fromKey(it.key)) }
        assertEquals(ThemeColor.BLUE, ThemeColor.fromKey(null))
        assertEquals(ThemeColor.BLUE, ThemeColor.fromKey("unknown"))
    }

    @Test
    fun accentTextHasReadableContrastInBothModes() {
        for (dark in listOf(false, true)) {
            for (color in ThemeColor.entries) {
                val scheme = color.scheme(dark)
                fun checkContrast(foreground: Color, background: Color) {
                    val a = foreground.luminance()
                    val b = background.luminance()
                    val ratio = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
                    assertTrue("$color dark=$dark: $foreground on $background has ratio $ratio", ratio >= 4.5f)
                }
                with(scheme) {
                    checkContrast(primary, surface)
                    checkContrast(onPrimary, primary)
                    checkContrast(onPrimaryContainer, primaryContainer)
                    checkContrast(onSecondary, secondary)
                    checkContrast(onSecondaryContainer, secondaryContainer)
                }
            }
        }
    }
}

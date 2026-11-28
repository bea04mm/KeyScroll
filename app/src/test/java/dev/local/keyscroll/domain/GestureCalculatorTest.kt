package dev.local.keyscroll.domain

import dev.local.keyscroll.model.ScrollConfig
import dev.local.keyscroll.model.ScrollDirection
import dev.local.keyscroll.model.ScrollPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests verifying vertical swipe coordinate direction, clamping, and safe screen bounds. */
class GestureCalculatorTest {

    @Test
    fun scrollDownSwipesUpwardInsideSafeBounds() {
        val config = ScrollConfig(
            preset = ScrollPreset.REELS_SWIPE,
            distancePercent = 50,
            durationMs = 220,
            swipeXPercent = 50
        )

        val spec = GestureCalculator.calculateSwipe(
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            direction = ScrollDirection.DOWN,
            config = config
        )

        assertEquals(540f, spec.startX, 0.01f)
        assertEquals(540f, spec.endX, 0.01f)
        assertTrue("Swipe down scroll must move finger upward", spec.startY > spec.endY)
        assertTrue(spec.endY >= 2400f * 0.12f - 0.01f)
        assertTrue(spec.startY <= 2400f * 0.86f + 0.01f)
        assertEquals(220L, spec.durationMs)
    }

    @Test
    fun scrollUpSwipesDownwardInsideSafeBounds() {
        val config = ScrollConfig(
            preset = ScrollPreset.READING_SCROLL,
            distancePercent = 34,
            durationMs = 420,
            swipeXPercent = 30
        )

        val spec = GestureCalculator.calculateSwipe(
            screenWidthPx = 1000,
            screenHeightPx = 2000,
            direction = ScrollDirection.UP,
            config = config
        )

        assertEquals(300f, spec.startX, 0.01f)
        assertTrue("Swipe up scroll must move finger downward", spec.startY < spec.endY)
        assertEquals(420L, spec.durationMs)
    }

    @Test
    fun extremeConfigValuesAreClampedSafely() {
        val config = ScrollConfig(
            distancePercent = 200,
            durationMs = 10,
            swipeXPercent = 5
        )

        val spec = GestureCalculator.calculateSwipe(
            screenWidthPx = 1000,
            screenHeightPx = 2000,
            direction = ScrollDirection.DOWN,
            config = config
        )

        assertEquals(200f, spec.startX, 0.01f)
        assertEquals(100L, spec.durationMs)
        assertTrue(spec.endY >= 2000f * 0.12f - 0.01f)
        assertTrue(spec.startY <= 2000f * 0.86f + 0.01f)
    }
}

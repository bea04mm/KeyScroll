package dev.local.keyscroll.domain

import dev.local.keyscroll.model.ScrollAxis
import dev.local.keyscroll.model.ScrollConfig
import dev.local.keyscroll.model.ScrollDirection
import dev.local.keyscroll.model.ScrollPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests verifying vertical and horizontal swipe direction, clamping, and safe screen bounds. */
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

    @Test
    fun bookPagesSwipesHorizontallyInsideSafeEdgeBackBounds() {
        val config = ScrollConfig(
            preset = ScrollPreset.BOOK_PAGES,
            axis = ScrollAxis.HORIZONTAL,
            distancePercent = ScrollPreset.BOOK_PAGES.distancePercent,
            durationMs = ScrollPreset.BOOK_PAGES.durationMs
        )

        val nextSpec = GestureCalculator.calculateSwipe(
            screenWidthPx = 1000,
            screenHeightPx = 2000,
            direction = ScrollDirection.DOWN,
            config = config
        )
        assertEquals(1000f, nextSpec.startY, 0.01f)
        assertEquals(1000f, nextSpec.endY, 0.01f)
        assertTrue("Next page must swipe right-to-left", nextSpec.startX > nextSpec.endX)
        assertTrue(nextSpec.endX >= 1000f * 0.14f - 0.01f)
        assertTrue(nextSpec.startX <= 1000f * 0.86f + 0.01f)
        assertEquals(280L, nextSpec.durationMs)

        val prevSpec = GestureCalculator.calculateSwipe(
            screenWidthPx = 1000,
            screenHeightPx = 2000,
            direction = ScrollDirection.UP,
            config = config
        )
        assertEquals(1000f, prevSpec.startY, 0.01f)
        assertEquals(1000f, prevSpec.endY, 0.01f)
        assertTrue("Previous page must swipe left-to-right", prevSpec.startX < prevSpec.endX)
        assertTrue(prevSpec.startX >= 1000f * 0.14f - 0.01f)
        assertTrue(prevSpec.endX <= 1000f * 0.86f + 0.01f)
    }
}

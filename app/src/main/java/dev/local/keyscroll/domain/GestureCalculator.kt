package dev.local.keyscroll.domain

import dev.local.keyscroll.model.ScrollConfig
import dev.local.keyscroll.model.ScrollDirection
import kotlin.math.max
import kotlin.math.min

/** Screen-space start/end coordinates and duration for a single synthetic swipe gesture. */
data class SwipeSpec(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val durationMs: Long
)

/**
 * Computes clamped vertical swipe paths inside a safe vertical window (`12%`–`86%` of height)
 * so synthesized swipes do not accidentally pull down the notification shade or trigger nav hints.
 */
object GestureCalculator {
    private const val MIN_Y_RATIO = 0.12f
    private const val MAX_Y_RATIO = 0.86f
    private const val MIN_DISTANCE_PERCENT = 15
    private const val MAX_DISTANCE_PERCENT = 74
    private const val MIN_X_PERCENT = 20
    private const val MAX_X_PERCENT = 80
    private const val MIN_DURATION_MS = 100
    private const val MAX_DURATION_MS = 1200

    /**
     * Computes touch swipe coordinates inside safe screen bounds (avoiding status bar and
     * system gesture/navigation bar). Scrolling DOWN moves the finger upward on screen;
     * scrolling UP moves the finger downward on screen.
     */
    fun calculateSwipe(
        screenWidthPx: Int,
        screenHeightPx: Int,
        direction: ScrollDirection,
        config: ScrollConfig
    ): SwipeSpec {
        val safeWidth = max(1, screenWidthPx).toFloat()
        val safeHeight = max(1, screenHeightPx).toFloat()

        val minY = safeHeight * MIN_Y_RATIO
        val maxY = safeHeight * MAX_Y_RATIO
        val centerY = (minY + maxY) * 0.5f

        val clampedDistanceRatio = config.distancePercent
            .coerceIn(MIN_DISTANCE_PERCENT, MAX_DISTANCE_PERCENT) / 100f
        val requestedHalfSpan = (safeHeight * clampedDistanceRatio) * 0.5f
        val maxPossibleHalfSpan = (maxY - minY) * 0.5f
        val halfSpan = min(requestedHalfSpan, maxPossibleHalfSpan)

        val xRatio = config.swipeXPercent.coerceIn(MIN_X_PERCENT, MAX_X_PERCENT) / 100f
        val x = safeWidth * xRatio

        val topY = centerY - halfSpan
        val bottomY = centerY + halfSpan

        val (startY, endY) = when (direction) {
            ScrollDirection.DOWN -> bottomY to topY
            ScrollDirection.UP -> topY to bottomY
        }

        val duration = config.durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS).toLong()

        return SwipeSpec(
            startX = x,
            startY = startY,
            endX = x,
            endY = endY,
            durationMs = duration
        )
    }
}

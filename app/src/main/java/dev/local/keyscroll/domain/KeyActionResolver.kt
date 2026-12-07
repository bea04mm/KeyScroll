package dev.local.keyscroll.domain

import dev.local.keyscroll.model.AndroidKeyCodes
import dev.local.keyscroll.model.DisplayRotations
import dev.local.keyscroll.model.ExternalTouchDecision
import dev.local.keyscroll.model.KeyDecision
import dev.local.keyscroll.model.KeyEventSnapshot
import dev.local.keyscroll.model.ScrollConfig
import dev.local.keyscroll.model.ScrollDirection
import dev.local.keyscroll.model.TriggerSource
import kotlin.math.abs

/**
 * Pure Kotlin resolver that maps hardware/Bluetooth key events to [KeyDecision] outcomes
 * and external touch-swipe ring gestures to [ExternalTouchDecision] outcomes.
 */
object KeyActionResolver {

    /**
     * Decides how an incoming hardware or Bluetooth key event should be handled.
     * Custom learned Bluetooth keys take priority over default mappings for external devices
     * without changing the phone's own Volume Up / Volume Down directions.
     */
    fun resolve(
        event: KeyEventSnapshot,
        config: ScrollConfig,
        isKeyguardLocked: Boolean,
        isLearningMode: Boolean,
        isScreenInteractive: Boolean = true
    ): KeyDecision {
        if (isLearningMode) {
            if (event.action == AndroidKeyCodes.ACTION_DOWN && event.repeatCount == 0) {
                return KeyDecision.CaptureLearningKey(keyCode = event.keyCode)
            }
            return KeyDecision.ConsumeOnly
        }

        if (!config.isScrollingEnabled || isKeyguardLocked || !isScreenInteractive) {
            return KeyDecision.PassThrough
        }

        val mappedDirection = resolveDirection(event, config) ?: return KeyDecision.PassThrough

        return when (event.action) {
            AndroidKeyCodes.ACTION_DOWN -> {
                if (event.repeatCount == 0 || config.holdToRepeat) {
                    KeyDecision.PerformScroll(mappedDirection)
                } else {
                    KeyDecision.ConsumeOnly
                }
            }

            AndroidKeyCodes.ACTION_UP -> KeyDecision.ConsumeOnly
            else -> KeyDecision.ConsumeOnly
        }
    }

    private const val MIN_EXTERNAL_SWIPE_PX = 48f

    /** Returns true when external ring touch events should be intercepted instead of delegated. */
    fun canInterceptExternalTouch(
        config: ScrollConfig,
        isKeyguardLocked: Boolean,
        isScreenInteractive: Boolean = true
    ): Boolean =
        config.isScrollingEnabled &&
            config.interceptExternalTouch &&
            !isKeyguardLocked &&
            isScreenInteractive

    /**
     * Resolves an external Bluetooth HID ring touch gesture across any screen orientation:
     * vertical swipes (`abs(deltaY) >= 48 px` after compensating for [displayRotationDegrees])
     * scroll at the user's selected speed, while stationary taps (such as a ring's double-tap
     * click) replay as normal screen clicks.
     */
    fun resolveExternalTouch(
        deltaX: Float,
        deltaY: Float,
        config: ScrollConfig,
        isKeyguardLocked: Boolean,
        isScreenInteractive: Boolean = true,
        displayRotationDegrees: Int = DisplayRotations.ROTATION_0
    ): ExternalTouchDecision {
        if (!canInterceptExternalTouch(config, isKeyguardLocked, isScreenInteractive)) {
            return ExternalTouchDecision.Ignore
        }

        if (abs(deltaX) < MIN_EXTERNAL_SWIPE_PX && abs(deltaY) < MIN_EXTERNAL_SWIPE_PX) {
            return ExternalTouchDecision.ReplayTapClick
        }

        // Android's TouchInputMapper rotates external digitizer axes with the display, turning
        // the ring's portrait Y swipe into horizontal deltaX when the device is in landscape.
        val naturalDeltaY = when (displayRotationDegrees) {
            DisplayRotations.ROTATION_90 -> deltaX
            DisplayRotations.ROTATION_180 -> -deltaY
            DisplayRotations.ROTATION_270 -> -deltaX
            else -> deltaY
        }
        val resolvedDeltaY = when {
            abs(naturalDeltaY) >= MIN_EXTERNAL_SWIPE_PX -> naturalDeltaY
            // Fallback when a landscape ROM keeps external touch coordinates unrotated.
            (displayRotationDegrees == DisplayRotations.ROTATION_90 ||
                displayRotationDegrees == DisplayRotations.ROTATION_270) &&
                abs(deltaY) >= MIN_EXTERNAL_SWIPE_PX -> deltaY
            else -> return ExternalTouchDecision.Ignore
        }

        val baseDirection = if (resolvedDeltaY > 0f) ScrollDirection.UP else ScrollDirection.DOWN
        return ExternalTouchDecision.PerformScroll(
            applyInversion(baseDirection, config.invertButtons)
        )
    }

    private fun resolveDirection(
        event: KeyEventSnapshot,
        config: ScrollConfig
    ): ScrollDirection? {
        if (!matchesTriggerSource(event.isExternalDevice, config.triggerSource)) {
            return null
        }

        // Custom learned Bluetooth keys override built-in defaults only for external devices
        // so mapping a ring/shutter (e.g. hold = VOLUME_DOWN) never flips phone volume keys.
        if (event.isExternalDevice) {
            if (config.customDownKeyCode != AndroidKeyCodes.NO_KEY &&
                event.keyCode == config.customDownKeyCode
            ) {
                return applyInversion(ScrollDirection.DOWN, config.invertButtons)
            }
            if (config.customUpKeyCode != AndroidKeyCodes.NO_KEY &&
                event.keyCode == config.customUpKeyCode
            ) {
                return applyInversion(ScrollDirection.UP, config.invertButtons)
            }
        }

        // D-Pad keys are restricted to external devices so phone navigation doesn't trigger swipes.
        val baseDirection = when (event.keyCode) {
            AndroidKeyCodes.KEYCODE_VOLUME_DOWN,
            AndroidKeyCodes.KEYCODE_PAGE_DOWN,
            AndroidKeyCodes.KEYCODE_MEDIA_NEXT -> ScrollDirection.DOWN

            AndroidKeyCodes.KEYCODE_VOLUME_UP,
            AndroidKeyCodes.KEYCODE_PAGE_UP,
            AndroidKeyCodes.KEYCODE_MEDIA_PREVIOUS -> ScrollDirection.UP

            AndroidKeyCodes.KEYCODE_DPAD_DOWN,
            AndroidKeyCodes.KEYCODE_DPAD_RIGHT -> if (event.isExternalDevice) ScrollDirection.DOWN else null

            AndroidKeyCodes.KEYCODE_DPAD_UP,
            AndroidKeyCodes.KEYCODE_DPAD_LEFT -> if (event.isExternalDevice) ScrollDirection.UP else null

            else -> null
        }
        return baseDirection?.let { applyInversion(it, config.invertButtons) }
    }

    private fun matchesTriggerSource(isExternal: Boolean, source: TriggerSource): Boolean =
        when (source) {
            TriggerSource.ALL_DEVICES -> true
            TriggerSource.EXTERNAL_ONLY -> isExternal
        }

    private fun applyInversion(direction: ScrollDirection, invert: Boolean): ScrollDirection {
        if (!invert) return direction
        return when (direction) {
            ScrollDirection.DOWN -> ScrollDirection.UP
            ScrollDirection.UP -> ScrollDirection.DOWN
        }
    }
}

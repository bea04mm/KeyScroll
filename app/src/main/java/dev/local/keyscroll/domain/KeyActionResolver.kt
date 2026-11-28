package dev.local.keyscroll.domain

import dev.local.keyscroll.model.AndroidKeyCodes
import dev.local.keyscroll.model.KeyDecision
import dev.local.keyscroll.model.KeyEventSnapshot
import dev.local.keyscroll.model.ScrollConfig
import dev.local.keyscroll.model.ScrollDirection
import dev.local.keyscroll.model.TriggerSource

/**
 * Pure Kotlin resolver that maps hardware/Bluetooth key events to [KeyDecision] outcomes.
 */
object KeyActionResolver {

    /**
     * Decides how an incoming hardware or Bluetooth key event should be handled.
     * Custom learned keys take priority over default Volume / Bluetooth remote mappings.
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
                return KeyDecision.CaptureLearningKey(
                    keyCode = event.keyCode,
                    deviceName = event.deviceName,
                    isExternal = event.isExternalDevice
                )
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

    private fun resolveDirection(
        event: KeyEventSnapshot,
        config: ScrollConfig
    ): ScrollDirection? {
        if (!matchesTriggerSource(event.isExternalDevice, config.triggerSource)) {
            return null
        }

        // Custom learned Bluetooth / hardware keys take precedence over built-in defaults
        // so single-button shutters (e.g., mapped to VOLUME_UP) can be assigned to Scroll Down.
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

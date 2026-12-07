package dev.local.keyscroll.domain

import dev.local.keyscroll.model.AndroidKeyCodes
import dev.local.keyscroll.model.DisplayRotations
import dev.local.keyscroll.model.ExternalTouchDecision
import dev.local.keyscroll.model.KeyDecision
import dev.local.keyscroll.model.KeyEventSnapshot
import dev.local.keyscroll.model.ScrollConfig
import dev.local.keyscroll.model.ScrollDirection
import dev.local.keyscroll.model.TriggerSource
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests covering key mapping, lockscreen/paused pass-through, hold-to-repeat, learning mode,
 * external-only custom overrides, and Touch-Swipe Bluetooth ring swipe/click resolution.
 */
class KeyActionResolverTest {

    @Test
    fun passesThroughWhenScrollingPausedOrLocked() {
        val event = KeyEventSnapshot(
            keyCode = AndroidKeyCodes.KEYCODE_VOLUME_DOWN,
            action = AndroidKeyCodes.ACTION_DOWN,
            repeatCount = 0,
            isExternalDevice = false
        )

        assertEquals(
            KeyDecision.PassThrough,
            KeyActionResolver.resolve(
                event = event,
                config = ScrollConfig(isScrollingEnabled = false),
                isKeyguardLocked = false,
                isLearningMode = false
            )
        )

        assertEquals(
            KeyDecision.PassThrough,
            KeyActionResolver.resolve(
                event = event,
                config = ScrollConfig(isScrollingEnabled = true),
                isKeyguardLocked = true,
                isLearningMode = false
            )
        )

        assertEquals(
            KeyDecision.PassThrough,
            KeyActionResolver.resolve(
                event = event,
                config = ScrollConfig(isScrollingEnabled = true),
                isKeyguardLocked = false,
                isLearningMode = false,
                isScreenInteractive = false
            )
        )
    }

    @Test
    fun volumeDownAndUpTriggerAndConsumeRelease() {
        val config = ScrollConfig(isScrollingEnabled = true)

        val downPress = KeyEventSnapshot(
            keyCode = AndroidKeyCodes.KEYCODE_VOLUME_DOWN,
            action = AndroidKeyCodes.ACTION_DOWN,
            repeatCount = 0,
            isExternalDevice = false
        )
        val downRelease = downPress.copy(action = AndroidKeyCodes.ACTION_UP)
        val downRepeat = downPress.copy(repeatCount = 1)

        assertEquals(
            KeyDecision.PerformScroll(ScrollDirection.DOWN),
            KeyActionResolver.resolve(downPress, config, isKeyguardLocked = false, isLearningMode = false)
        )
        assertEquals(
            KeyDecision.ConsumeOnly,
            KeyActionResolver.resolve(downRelease, config, isKeyguardLocked = false, isLearningMode = false)
        )
        assertEquals(
            KeyDecision.ConsumeOnly,
            KeyActionResolver.resolve(downRepeat, config, isKeyguardLocked = false, isLearningMode = false)
        )
    }

    @Test
    fun holdToRepeatAllowsRepeatedDownEvents() {
        val config = ScrollConfig(isScrollingEnabled = true, holdToRepeat = true)
        val repeatEvent = KeyEventSnapshot(
            keyCode = AndroidKeyCodes.KEYCODE_VOLUME_UP,
            action = AndroidKeyCodes.ACTION_DOWN,
            repeatCount = 2,
            isExternalDevice = false
        )

        assertEquals(
            KeyDecision.PerformScroll(ScrollDirection.UP),
            KeyActionResolver.resolve(repeatEvent, config, isKeyguardLocked = false, isLearningMode = false)
        )
    }

    @Test
    fun invertButtonsFlipsDirection() {
        val config = ScrollConfig(isScrollingEnabled = true, invertButtons = true)
        val volDown = KeyEventSnapshot(
            keyCode = AndroidKeyCodes.KEYCODE_VOLUME_DOWN,
            action = AndroidKeyCodes.ACTION_DOWN,
            repeatCount = 0,
            isExternalDevice = false
        )

        assertEquals(
            KeyDecision.PerformScroll(ScrollDirection.UP),
            KeyActionResolver.resolve(volDown, config, isKeyguardLocked = false, isLearningMode = false)
        )
    }

    @Test
    fun externalOnlyIgnoresInternalVolumeButtonsAndAcceptsBluetooth() {
        val config = ScrollConfig(
            isScrollingEnabled = true,
            triggerSource = TriggerSource.EXTERNAL_ONLY
        )
        val phoneVolDown = KeyEventSnapshot(
            keyCode = AndroidKeyCodes.KEYCODE_VOLUME_DOWN,
            action = AndroidKeyCodes.ACTION_DOWN,
            repeatCount = 0,
            isExternalDevice = false
        )
        val btPageDown = KeyEventSnapshot(
            keyCode = AndroidKeyCodes.KEYCODE_PAGE_DOWN,
            action = AndroidKeyCodes.ACTION_DOWN,
            repeatCount = 0,
            isExternalDevice = true
        )
        val btDpadUp = KeyEventSnapshot(
            keyCode = AndroidKeyCodes.KEYCODE_DPAD_UP,
            action = AndroidKeyCodes.ACTION_DOWN,
            repeatCount = 0,
            isExternalDevice = true
        )

        assertEquals(
            KeyDecision.PassThrough,
            KeyActionResolver.resolve(phoneVolDown, config, isKeyguardLocked = false, isLearningMode = false)
        )
        assertEquals(
            KeyDecision.PerformScroll(ScrollDirection.DOWN),
            KeyActionResolver.resolve(btPageDown, config, isKeyguardLocked = false, isLearningMode = false)
        )
        assertEquals(
            KeyDecision.PerformScroll(ScrollDirection.UP),
            KeyActionResolver.resolve(btDpadUp, config, isKeyguardLocked = false, isLearningMode = false)
        )
    }

    @Test
    fun customLearnedKeyOverridesDefaultVolumeUpForSingleButtonShutters() {
        val config = ScrollConfig(
            isScrollingEnabled = true,
            customDownKeyCode = AndroidKeyCodes.KEYCODE_VOLUME_UP
        )
        val shutterPress = KeyEventSnapshot(
            keyCode = AndroidKeyCodes.KEYCODE_VOLUME_UP,
            action = AndroidKeyCodes.ACTION_DOWN,
            repeatCount = 0,
            isExternalDevice = true
        )
        val phoneVolUp = shutterPress.copy(isExternalDevice = false)

        assertEquals(
            KeyDecision.PerformScroll(ScrollDirection.DOWN),
            KeyActionResolver.resolve(shutterPress, config, isKeyguardLocked = false, isLearningMode = false)
        )
        assertEquals(
            KeyDecision.PerformScroll(ScrollDirection.UP),
            KeyActionResolver.resolve(phoneVolUp, config, isKeyguardLocked = false, isLearningMode = false)
        )
    }

    @Test
    fun customLearnedRingUpKeyLeavesPhoneVolumeDownNormal() {
        val config = ScrollConfig(
            isScrollingEnabled = true,
            customUpKeyCode = AndroidKeyCodes.KEYCODE_VOLUME_DOWN
        )
        val ringHold = KeyEventSnapshot(
            keyCode = AndroidKeyCodes.KEYCODE_VOLUME_DOWN,
            action = AndroidKeyCodes.ACTION_DOWN,
            repeatCount = 0,
            isExternalDevice = true
        )
        val phoneVolDown = ringHold.copy(isExternalDevice = false)
        val phoneVolUp = KeyEventSnapshot(
            keyCode = AndroidKeyCodes.KEYCODE_VOLUME_UP,
            action = AndroidKeyCodes.ACTION_DOWN,
            repeatCount = 0,
            isExternalDevice = false
        )

        assertEquals(
            KeyDecision.PerformScroll(ScrollDirection.UP),
            KeyActionResolver.resolve(ringHold, config, isKeyguardLocked = false, isLearningMode = false)
        )
        assertEquals(
            KeyDecision.PerformScroll(ScrollDirection.DOWN),
            KeyActionResolver.resolve(phoneVolDown, config, isKeyguardLocked = false, isLearningMode = false)
        )
        assertEquals(
            KeyDecision.PerformScroll(ScrollDirection.UP),
            KeyActionResolver.resolve(phoneVolUp, config, isKeyguardLocked = false, isLearningMode = false)
        )
    }

    @Test
    fun learningModeCapturesAnyKeyPressEvenWhenPaused() {
        val config = ScrollConfig(isScrollingEnabled = false)
        val cameraButton = KeyEventSnapshot(
            keyCode = AndroidKeyCodes.KEYCODE_CAMERA,
            action = AndroidKeyCodes.ACTION_DOWN,
            repeatCount = 0,
            isExternalDevice = true
        )

        assertEquals(
            KeyDecision.CaptureLearningKey(keyCode = AndroidKeyCodes.KEYCODE_CAMERA),
            KeyActionResolver.resolve(cameraButton, config, isKeyguardLocked = false, isLearningMode = true)
        )
    }

    @Test
    fun externalTouchSwipeScrollsWhileStationaryTapReplaysClickAndRespectsState() {
        val enabledConfig = ScrollConfig(
            isScrollingEnabled = true,
            interceptExternalTouch = true
        )
        assertEquals(
            ExternalTouchDecision.PerformScroll(ScrollDirection.DOWN),
            KeyActionResolver.resolveExternalTouch(
                deltaX = 0f,
                deltaY = -900f,
                config = enabledConfig,
                isKeyguardLocked = false
            )
        )
        assertEquals(
            ExternalTouchDecision.PerformScroll(ScrollDirection.UP),
            KeyActionResolver.resolveExternalTouch(
                deltaX = 0f,
                deltaY = 400f,
                config = enabledConfig,
                isKeyguardLocked = false
            )
        )
        assertEquals(
            ExternalTouchDecision.PerformScroll(ScrollDirection.UP),
            KeyActionResolver.resolveExternalTouch(
                deltaX = 0f,
                deltaY = -900f,
                config = enabledConfig.copy(invertButtons = true),
                isKeyguardLocked = false
            )
        )
        assertEquals(
            ExternalTouchDecision.ReplayTapClick,
            KeyActionResolver.resolveExternalTouch(
                deltaX = 4f,
                deltaY = -6f,
                config = enabledConfig,
                isKeyguardLocked = false
            )
        )
        assertEquals(
            ExternalTouchDecision.Ignore,
            KeyActionResolver.resolveExternalTouch(
                deltaX = 300f,
                deltaY = 0f,
                config = enabledConfig,
                isKeyguardLocked = false
            )
        )
        assertEquals(
            ExternalTouchDecision.Ignore,
            KeyActionResolver.resolveExternalTouch(
                deltaX = 0f,
                deltaY = -900f,
                config = enabledConfig.copy(isScrollingEnabled = false),
                isKeyguardLocked = false
            )
        )
        assertEquals(
            ExternalTouchDecision.Ignore,
            KeyActionResolver.resolveExternalTouch(
                deltaX = 0f,
                deltaY = -900f,
                config = enabledConfig.copy(interceptExternalTouch = false),
                isKeyguardLocked = false
            )
        )
    }

    @Test
    fun externalTouchSwipeWorksInLandscapeAndReverseOrientations() {
        val enabledConfig = ScrollConfig(
            isScrollingEnabled = true,
            interceptExternalTouch = true
        )

        // Rotation 90 turns upward portrait swipe (Y: 2300 -> 500) into negative deltaX.
        assertEquals(
            ExternalTouchDecision.PerformScroll(ScrollDirection.DOWN),
            KeyActionResolver.resolveExternalTouch(
                deltaX = -880f,
                deltaY = 0f,
                config = enabledConfig,
                isKeyguardLocked = false,
                displayRotationDegrees = DisplayRotations.ROTATION_90
            )
        )
        // Rotation 270 turns the same ring swipe into positive deltaX.
        assertEquals(
            ExternalTouchDecision.PerformScroll(ScrollDirection.DOWN),
            KeyActionResolver.resolveExternalTouch(
                deltaX = 880f,
                deltaY = 0f,
                config = enabledConfig,
                isKeyguardLocked = false,
                displayRotationDegrees = DisplayRotations.ROTATION_270
            )
        )
        // Rotation 180 turns the ring swipe into positive deltaY.
        assertEquals(
            ExternalTouchDecision.PerformScroll(ScrollDirection.DOWN),
            KeyActionResolver.resolveExternalTouch(
                deltaX = 0f,
                deltaY = 880f,
                config = enabledConfig,
                isKeyguardLocked = false,
                displayRotationDegrees = DisplayRotations.ROTATION_180
            )
        )
        // Unrotated external digitizer fallback in landscape still scrolls Down.
        assertEquals(
            ExternalTouchDecision.PerformScroll(ScrollDirection.DOWN),
            KeyActionResolver.resolveExternalTouch(
                deltaX = 0f,
                deltaY = -520f,
                config = enabledConfig,
                isKeyguardLocked = false,
                displayRotationDegrees = DisplayRotations.ROTATION_90
            )
        )
        // Stationary double-tap clicks stay clicks in landscape.
        assertEquals(
            ExternalTouchDecision.ReplayTapClick,
            KeyActionResolver.resolveExternalTouch(
                deltaX = 3f,
                deltaY = -4f,
                config = enabledConfig,
                isKeyguardLocked = false,
                displayRotationDegrees = DisplayRotations.ROTATION_90
            )
        )
    }
}

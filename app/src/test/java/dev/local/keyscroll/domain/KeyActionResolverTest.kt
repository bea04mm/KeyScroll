package dev.local.keyscroll.domain

import dev.local.keyscroll.model.AndroidKeyCodes
import dev.local.keyscroll.model.KeyDecision
import dev.local.keyscroll.model.KeyEventSnapshot
import dev.local.keyscroll.model.ScrollConfig
import dev.local.keyscroll.model.ScrollDirection
import dev.local.keyscroll.model.TriggerSource
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit tests covering key mapping, lockscreen/paused pass-through, hold-to-repeat, and learning mode. */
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
            isExternalDevice = true,
            deviceName = "BT Remote"
        )
        val btDpadUp = KeyEventSnapshot(
            keyCode = AndroidKeyCodes.KEYCODE_DPAD_UP,
            action = AndroidKeyCodes.ACTION_DOWN,
            repeatCount = 0,
            isExternalDevice = true,
            deviceName = "BT Ring"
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
            isExternalDevice = true,
            deviceName = "AB Shutter3"
        )

        assertEquals(
            KeyDecision.PerformScroll(ScrollDirection.DOWN),
            KeyActionResolver.resolve(shutterPress, config, isKeyguardLocked = false, isLearningMode = false)
        )
    }

    @Test
    fun learningModeCapturesAnyKeyPressEvenWhenPaused() {
        val config = ScrollConfig(isScrollingEnabled = false)
        val cameraButton = KeyEventSnapshot(
            keyCode = AndroidKeyCodes.KEYCODE_CAMERA,
            action = AndroidKeyCodes.ACTION_DOWN,
            repeatCount = 0,
            isExternalDevice = true,
            deviceName = "BT Shutter"
        )

        assertEquals(
            KeyDecision.CaptureLearningKey(
                keyCode = AndroidKeyCodes.KEYCODE_CAMERA,
                deviceName = "BT Shutter",
                isExternal = true
            ),
            KeyActionResolver.resolve(cameraButton, config, isKeyguardLocked = false, isLearningMode = true)
        )
    }
}

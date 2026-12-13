package dev.local.keyscroll.model

/**
 * Pure JVM key and action constants mirroring Android's `KeyEvent` values so domain logic
 * in [dev.local.keyscroll.domain] can be unit-tested without Android framework stubs.
 */
object AndroidKeyCodes {
    const val NO_KEY = -1

    const val ACTION_DOWN = 0
    const val ACTION_UP = 1

    const val KEYCODE_DPAD_UP = 19
    const val KEYCODE_DPAD_DOWN = 20
    const val KEYCODE_DPAD_LEFT = 21
    const val KEYCODE_DPAD_RIGHT = 22
    const val KEYCODE_VOLUME_UP = 24
    const val KEYCODE_VOLUME_DOWN = 25
    const val KEYCODE_CAMERA = 27
    const val KEYCODE_MEDIA_NEXT = 87
    const val KEYCODE_MEDIA_PREVIOUS = 88
    const val KEYCODE_PAGE_UP = 92
    const val KEYCODE_PAGE_DOWN = 93
}

/** Pure JVM display rotation degrees mirroring Android's `Surface.ROTATION_*` values. */
object DisplayRotations {
    const val ROTATION_0 = 0
    const val ROTATION_90 = 90
    const val ROTATION_180 = 180
    const val ROTATION_270 = 270
}

/** Content scroll direction triggered by a button press (Down = Next page, Up = Previous page). */
enum class ScrollDirection {
    DOWN,
    UP
}

/** Orientation of the synthetic swipe gesture dispatched by KeyScroll. */
enum class ScrollAxis {
    VERTICAL,
    HORIZONTAL
}

/** Built-in swipe distance, duration, and axis presets plus a user-tuned [CUSTOM] mode. */
enum class ScrollPreset(
    val displayName: String,
    val description: String,
    val distancePercent: Int,
    val durationMs: Int,
    val axis: ScrollAxis = ScrollAxis.VERTICAL
) {
    REELS_SWIPE(
        displayName = "Reels & TikTok",
        description = "Quick swipe to next or previous video",
        distancePercent = 50,
        durationMs = 220
    ),
    READING_SCROLL(
        displayName = "Reading & Feeds",
        description = "Gentle scroll for books, articles & feeds",
        distancePercent = 34,
        durationMs = 420
    ),
    BOOK_PAGES(
        displayName = "Books & Kindle",
        description = "Horizontal swipe for smooth page-turn animation",
        distancePercent = 52,
        durationMs = 280,
        axis = ScrollAxis.HORIZONTAL
    ),
    CUSTOM(
        displayName = "Custom",
        description = "Your custom swipe size and speed",
        distancePercent = 42,
        durationMs = 320
    )
}

/** Selects which input hardware may trigger scroll swipes. */
enum class TriggerSource {
    ALL_DEVICES,
    EXTERNAL_ONLY
}

/** Active slot when capturing a custom Bluetooth or hardware button press in the UI. */
enum class LearningTarget {
    NONE,
    SCROLL_DOWN,
    SCROLL_UP
}

/** Platform-independent snapshot of an Android key event for pure domain resolution. */
data class KeyEventSnapshot(
    val keyCode: Int,
    val action: Int,
    val repeatCount: Int,
    val isExternalDevice: Boolean
)

/** Action returned by the key resolver telling the Accessibility service what to do next. */
sealed class KeyDecision {
    /** Consume the key and inject a synthetic swipe gesture in [direction]. */
    data class PerformScroll(val direction: ScrollDirection) : KeyDecision()

    /** Swallow the key event (e.g., matching `ACTION_UP` or unrepeated held key) without scrolling. */
    data object ConsumeOnly : KeyDecision()

    /** Bind the pressed hardware/Bluetooth key while learning mode is active. */
    data class CaptureLearningKey(val keyCode: Int) : KeyDecision()

    /** Let Android handle the key normally (volume changes, lock screen, paused state, etc.). */
    data object PassThrough : KeyDecision()
}

/** Action returned when a touch-swipe Bluetooth ring touch interaction completes. */
sealed class ExternalTouchDecision {
    /** Convert an external touch swipe into a synthetic scroll in [direction]. */
    data class PerformScroll(val direction: ScrollDirection) : ExternalTouchDecision()

    /** Replay a stationary external tap (e.g., ring double-tap click) as a screen click gesture. */
    data object ReplayTapClick : ExternalTouchDecision()

    /** Ignore the interaction (paused, locked, or horizontal movement). */
    data object Ignore : ExternalTouchDecision()
}

/** Persistent user configuration controlling swipe geometry, key mappings, and active state. */
data class ScrollConfig(
    val isScrollingEnabled: Boolean = true,
    val preset: ScrollPreset = ScrollPreset.REELS_SWIPE,
    val axis: ScrollAxis = ScrollAxis.VERTICAL,
    val distancePercent: Int = ScrollPreset.REELS_SWIPE.distancePercent,
    val durationMs: Int = ScrollPreset.REELS_SWIPE.durationMs,
    val swipeXPercent: Int = 50,
    val invertButtons: Boolean = false,
    val holdToRepeat: Boolean = false,
    val triggerSource: TriggerSource = TriggerSource.ALL_DEVICES,
    val interceptExternalTouch: Boolean = false,
    val customDownKeyCode: Int = AndroidKeyCodes.NO_KEY,
    val customUpKeyCode: Int = AndroidKeyCodes.NO_KEY
)

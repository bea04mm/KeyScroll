package dev.local.keyscroll.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dev.local.keyscroll.model.AndroidKeyCodes
import dev.local.keyscroll.model.LearningTarget
import dev.local.keyscroll.model.ScrollAxis
import dev.local.keyscroll.model.ScrollConfig
import dev.local.keyscroll.model.ScrollPreset
import dev.local.keyscroll.model.TriggerSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single source of truth inside the default service process for KeyScroll configuration,
 * shared with the isolated :ui process via KeyScrollStateProvider.
 */
object ScrollerRepository {
    private const val PREFS_NAME = "keyscroll_prefs"

    private const val KEY_SCROLLING_ENABLED = "scrolling_enabled"
    private const val KEY_PRESET = "preset"
    private const val KEY_SCROLL_AXIS = "scroll_axis"
    private const val KEY_DISTANCE_PERCENT = "distance_percent"
    private const val KEY_DURATION_MS = "duration_ms"
    private const val KEY_INVERT_BUTTONS = "invert_buttons"
    private const val KEY_HOLD_TO_REPEAT = "hold_to_repeat"
    private const val KEY_TRIGGER_SOURCE = "trigger_source"
    private const val KEY_INTERCEPT_EXTERNAL_TOUCH = "intercept_external_touch"
    private const val KEY_CUSTOM_DOWN = "custom_down_key"
    private const val KEY_CUSTOM_UP = "custom_up_key"
    private const val KEY_QUICK_TILE_ADDED = "quick_tile_added"

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _config = MutableStateFlow(ScrollConfig())
    val config: StateFlow<ScrollConfig> = _config.asStateFlow()

    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    private val _learningTarget = MutableStateFlow(LearningTarget.NONE)
    val learningTarget: StateFlow<LearningTarget> = _learningTarget.asStateFlow()

    private val _isQuickTileAdded = MutableStateFlow(false)
    val isQuickTileAdded: StateFlow<Boolean> = _isQuickTileAdded.asStateFlow()

    /** Loads persisted settings into memory once before either service or provider accesses them. */
    fun ensureInitialized(context: Context): ScrollConfig {
        if (prefs == null) {
            synchronized(this) {
                if (prefs == null) {
                    val shared = context.applicationContext.getSharedPreferences(
                        PREFS_NAME,
                        Context.MODE_PRIVATE
                    )
                    prefs = shared
                    _config.value = loadFromPrefs(shared)
                    _isQuickTileAdded.value = shared.getBoolean(KEY_QUICK_TILE_ADDED, false)
                }
            }
        }
        return _config.value
    }

    fun updateConfig(context: Context, transform: (ScrollConfig) -> ScrollConfig) {
        ensureInitialized(context)
        val updated = transform(_config.value)
        _config.value = updated
        prefs?.let { saveToPrefs(it, updated) }
        KeyScrollStateProvider.notifyStateChanged(context)
    }

    fun toggleScrollingEnabled(context: Context): Boolean {
        var nextState = false
        updateConfig(context) { current ->
            nextState = !current.isScrollingEnabled
            current.copy(isScrollingEnabled = nextState)
        }
        return nextState
    }

    fun applyPreset(context: Context, preset: ScrollPreset) {
        updateConfig(context) { current ->
            current.copy(
                preset = preset,
                axis = preset.axis,
                distancePercent = preset.distancePercent,
                durationMs = preset.durationMs
            )
        }
    }

    fun setServiceConnected(context: Context, connected: Boolean) {
        _isServiceConnected.value = connected
        KeyScrollStateProvider.notifyStateChanged(context)
    }

    fun startLearning(context: Context, target: LearningTarget) {
        _learningTarget.value = target
        KeyScrollStateProvider.notifyStateChanged(context)
    }

    fun cancelLearning(context: Context) {
        _learningTarget.value = LearningTarget.NONE
        KeyScrollStateProvider.notifyStateChanged(context)
    }

    /** Binds a captured button press to the active learning slot and avoids conflicting Up/Down keys. */
    fun completeLearningKey(context: Context, keyCode: Int) {
        val target = _learningTarget.value
        if (target == LearningTarget.NONE) return
        _learningTarget.value = LearningTarget.NONE

        updateConfig(context) { current ->
            when (target) {
                LearningTarget.SCROLL_DOWN -> current.copy(
                    customDownKeyCode = keyCode,
                    customUpKeyCode = if (current.customUpKeyCode == keyCode) {
                        AndroidKeyCodes.NO_KEY
                    } else {
                        current.customUpKeyCode
                    }
                )

                LearningTarget.SCROLL_UP -> current.copy(
                    customUpKeyCode = keyCode,
                    customDownKeyCode = if (current.customDownKeyCode == keyCode) {
                        AndroidKeyCodes.NO_KEY
                    } else {
                        current.customDownKeyCode
                    }
                )

                LearningTarget.NONE -> current
            }
        }
    }

    fun clearCustomDownKey(context: Context) {
        updateConfig(context) { it.copy(customDownKeyCode = AndroidKeyCodes.NO_KEY) }
    }

    fun clearCustomUpKey(context: Context) {
        updateConfig(context) { it.copy(customUpKeyCode = AndroidKeyCodes.NO_KEY) }
    }

    fun setQuickTileAdded(context: Context, added: Boolean) {
        ensureInitialized(context)
        _isQuickTileAdded.value = added
        prefs?.edit { putBoolean(KEY_QUICK_TILE_ADDED, added) }
        KeyScrollStateProvider.notifyStateChanged(context)
    }

    private fun loadFromPrefs(shared: SharedPreferences): ScrollConfig {
        val presetName = shared.getString(KEY_PRESET, ScrollPreset.REELS_SWIPE.name)
        val preset = ScrollPreset.entries.firstOrNull { it.name == presetName }
            ?: ScrollPreset.REELS_SWIPE

        val axisName = shared.getString(KEY_SCROLL_AXIS, preset.axis.name)
        val axis = ScrollAxis.entries.firstOrNull { it.name == axisName } ?: preset.axis

        val sourceName = shared.getString(KEY_TRIGGER_SOURCE, TriggerSource.ALL_DEVICES.name)
        val source = TriggerSource.entries.firstOrNull { it.name == sourceName }
            ?: TriggerSource.ALL_DEVICES

        return ScrollConfig(
            isScrollingEnabled = shared.getBoolean(KEY_SCROLLING_ENABLED, true),
            preset = preset,
            axis = axis,
            distancePercent = shared.getInt(KEY_DISTANCE_PERCENT, preset.distancePercent),
            durationMs = shared.getInt(KEY_DURATION_MS, preset.durationMs),
            invertButtons = shared.getBoolean(KEY_INVERT_BUTTONS, false),
            holdToRepeat = shared.getBoolean(KEY_HOLD_TO_REPEAT, false),
            triggerSource = source,
            interceptExternalTouch = shared.getBoolean(KEY_INTERCEPT_EXTERNAL_TOUCH, false),
            customDownKeyCode = shared.getInt(KEY_CUSTOM_DOWN, AndroidKeyCodes.NO_KEY),
            customUpKeyCode = shared.getInt(KEY_CUSTOM_UP, AndroidKeyCodes.NO_KEY)
        )
    }

    private fun saveToPrefs(shared: SharedPreferences, config: ScrollConfig) {
        shared.edit {
            putBoolean(KEY_SCROLLING_ENABLED, config.isScrollingEnabled)
            putString(KEY_PRESET, config.preset.name)
            putString(KEY_SCROLL_AXIS, config.axis.name)
            putInt(KEY_DISTANCE_PERCENT, config.distancePercent)
            putInt(KEY_DURATION_MS, config.durationMs)
            putBoolean(KEY_INVERT_BUTTONS, config.invertButtons)
            putBoolean(KEY_HOLD_TO_REPEAT, config.holdToRepeat)
            putString(KEY_TRIGGER_SOURCE, config.triggerSource.name)
            putBoolean(KEY_INTERCEPT_EXTERNAL_TOUCH, config.interceptExternalTouch)
            putInt(KEY_CUSTOM_DOWN, config.customDownKeyCode)
            putInt(KEY_CUSTOM_UP, config.customUpKeyCode)
        }
    }
}

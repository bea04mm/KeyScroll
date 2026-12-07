package dev.local.keyscroll.ui

import android.app.Application
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import dev.local.keyscroll.data.KeyScrollStateProvider
import dev.local.keyscroll.data.RemoteAppState
import dev.local.keyscroll.model.LearningTarget
import dev.local.keyscroll.model.ScrollConfig
import dev.local.keyscroll.model.ScrollPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Runs in the :ui process and communicates with the background service process through
 * KeyScrollStateProvider so closing the UI from Recents never kills the AccessibilityService.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext

    private val _config = MutableStateFlow(ScrollConfig())
    val config: StateFlow<ScrollConfig> = _config.asStateFlow()

    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    private val _isServiceBound = MutableStateFlow(false)
    val isServiceBound: StateFlow<Boolean> = _isServiceBound.asStateFlow()

    private val _isAccessibilityEnabledInSettings = MutableStateFlow(false)
    val isAccessibilityEnabledInSettings: StateFlow<Boolean> =
        _isAccessibilityEnabledInSettings.asStateFlow()

    private val _isQuickTileAdded = MutableStateFlow(false)
    val isQuickTileAdded: StateFlow<Boolean> = _isQuickTileAdded.asStateFlow()

    private val _isBatteryUnrestricted = MutableStateFlow(true)
    val isBatteryUnrestricted: StateFlow<Boolean> = _isBatteryUnrestricted.asStateFlow()

    private val _isTouchExplorationActive = MutableStateFlow(false)
    val isTouchExplorationActive: StateFlow<Boolean> = _isTouchExplorationActive.asStateFlow()

    private val _learningTarget = MutableStateFlow(LearningTarget.NONE)
    val learningTarget: StateFlow<LearningTarget> = _learningTarget.asStateFlow()

    private val stateObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            refreshSystemStatus()
        }
    }

    init {
        runCatching {
            appContext.contentResolver.registerContentObserver(
                KeyScrollStateProvider.STATE_URI,
                true,
                stateObserver
            )
        }
        refreshSystemStatus()
    }

    override fun onCleared() {
        runCatching {
            appContext.contentResolver.unregisterContentObserver(stateObserver)
        }
        super.onCleared()
    }

    /** Pulls the latest config and system/service status synchronously from [KeyScrollStateProvider]. */
    fun refreshSystemStatus() {
        dispatchCall(KeyScrollStateProvider.METHOD_GET_STATE)
    }

    fun toggleScrollingEnabled() {
        dispatchCall(KeyScrollStateProvider.METHOD_TOGGLE_SCROLLING)
    }

    fun selectPreset(preset: ScrollPreset) {
        dispatchCall(KeyScrollStateProvider.METHOD_APPLY_PRESET, arg = preset.name)
    }

    fun setDistancePercent(distancePercent: Int) {
        dispatchCall(
            KeyScrollStateProvider.METHOD_SET_DISTANCE,
            extras = Bundle().apply { putInt(KeyScrollStateProvider.EXTRA_INT_VALUE, distancePercent) }
        )
    }

    fun setDurationMs(durationMs: Int) {
        dispatchCall(
            KeyScrollStateProvider.METHOD_SET_DURATION,
            extras = Bundle().apply { putInt(KeyScrollStateProvider.EXTRA_INT_VALUE, durationMs) }
        )
    }

    fun setInvertButtons(invert: Boolean) {
        dispatchCall(
            KeyScrollStateProvider.METHOD_SET_INVERT,
            extras = Bundle().apply { putBoolean(KeyScrollStateProvider.EXTRA_BOOL_VALUE, invert) }
        )
    }

    fun setHoldToRepeat(holdToRepeat: Boolean) {
        dispatchCall(
            KeyScrollStateProvider.METHOD_SET_HOLD_REPEAT,
            extras = Bundle().apply { putBoolean(KeyScrollStateProvider.EXTRA_BOOL_VALUE, holdToRepeat) }
        )
    }

    fun setPhoneVolumeButtonsEnabled(enabled: Boolean) {
        dispatchCall(
            KeyScrollStateProvider.METHOD_SET_PHONE_VOLUME,
            extras = Bundle().apply { putBoolean(KeyScrollStateProvider.EXTRA_BOOL_VALUE, enabled) }
        )
    }

    fun setInterceptExternalTouch(enabled: Boolean) {
        dispatchCall(
            KeyScrollStateProvider.METHOD_SET_INTERCEPT_TOUCH,
            extras = Bundle().apply { putBoolean(KeyScrollStateProvider.EXTRA_BOOL_VALUE, enabled) }
        )
    }

    fun startLearning(target: LearningTarget) {
        dispatchCall(KeyScrollStateProvider.METHOD_START_LEARNING, arg = target.name)
    }

    fun cancelLearning() {
        dispatchCall(KeyScrollStateProvider.METHOD_CANCEL_LEARNING)
    }

    fun completeLearningKey(keyCode: Int) {
        dispatchCall(
            KeyScrollStateProvider.METHOD_COMPLETE_LEARNING,
            extras = Bundle().apply {
                putInt(KeyScrollStateProvider.EXTRA_KEY_CODE, keyCode)
            }
        )
    }

    fun clearCustomDownKey() {
        dispatchCall(KeyScrollStateProvider.METHOD_CLEAR_CUSTOM_DOWN)
    }

    fun clearCustomUpKey() {
        dispatchCall(KeyScrollStateProvider.METHOD_CLEAR_CUSTOM_UP)
    }

    fun markQuickTileAdded() {
        dispatchCall(KeyScrollStateProvider.METHOD_MARK_TILE_ADDED)
    }

    private fun dispatchCall(
        method: String,
        arg: String? = null,
        extras: Bundle? = null
    ) {
        val state = KeyScrollStateProvider.call(appContext, method, arg, extras) ?: return
        applyRemoteState(state)
    }

    private fun applyRemoteState(state: RemoteAppState) {
        _config.value = state.config
        _isServiceConnected.value = state.isServiceConnected
        _isServiceBound.value = state.isServiceBound
        _isAccessibilityEnabledInSettings.value = state.isEnabledInSettings
        _isQuickTileAdded.value = state.isQuickTileAdded
        _isBatteryUnrestricted.value = state.isBatteryUnrestricted
        _isTouchExplorationActive.value = state.isTouchExplorationActive
        _learningTarget.value = state.learningTarget
    }
}

package dev.local.keyscroll.data

import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.service.quicksettings.TileService
import android.view.accessibility.AccessibilityManager
import androidx.core.net.toUri
import dev.local.keyscroll.model.AndroidKeyCodes
import dev.local.keyscroll.model.LearningTarget
import dev.local.keyscroll.model.ScrollAxis
import dev.local.keyscroll.model.ScrollConfig
import dev.local.keyscroll.model.ScrollPreset
import dev.local.keyscroll.model.TriggerSource
import dev.local.keyscroll.service.AccessibilityStatusHelper
import dev.local.keyscroll.service.ScrollTileService

/** Snapshot returned to the `:ui` process containing persisted config and live service status. */
data class RemoteAppState(
    val config: ScrollConfig = ScrollConfig(),
    val isServiceConnected: Boolean = false,
    val isServiceBound: Boolean = false,
    val isEnabledInSettings: Boolean = false,
    val isQuickTileAdded: Boolean = false,
    val isBatteryUnrestricted: Boolean = true,
    val isTouchExplorationActive: Boolean = false,
    val learningTarget: LearningTarget = LearningTarget.NONE
)

/**
 * Lives in the default service process so the isolated :ui process can read and update
 * KeyScroll state safely without cross-process SharedPreferences races.
 */
class KeyScrollStateProvider : ContentProvider() {

    override fun onCreate(): Boolean {
        context?.let { ScrollerRepository.ensureInitialized(it) }
        return true
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = context ?: return Bundle()
        ScrollerRepository.ensureInitialized(ctx)

        when (method) {
            METHOD_GET_STATE -> Unit
            METHOD_TOGGLE_SCROLLING -> {
                ScrollerRepository.toggleScrollingEnabled(ctx)
                refreshTile(ctx)
            }

            METHOD_APPLY_PRESET -> {
                val preset = arg?.let { name ->
                    ScrollPreset.entries.firstOrNull { it.name == name }
                }
                if (preset != null) {
                    ScrollerRepository.applyPreset(ctx, preset)
                    refreshTile(ctx)
                }
            }

            METHOD_SET_DISTANCE -> {
                val value = extras?.getInt(EXTRA_INT_VALUE, -1) ?: -1
                if (value > 0) {
                    ScrollerRepository.updateConfig(ctx) {
                        it.copy(preset = ScrollPreset.CUSTOM, distancePercent = value)
                    }
                    refreshTile(ctx)
                }
            }

            METHOD_SET_DURATION -> {
                val value = extras?.getInt(EXTRA_INT_VALUE, -1) ?: -1
                if (value > 0) {
                    ScrollerRepository.updateConfig(ctx) {
                        it.copy(preset = ScrollPreset.CUSTOM, durationMs = value)
                    }
                    refreshTile(ctx)
                }
            }

            METHOD_SET_INVERT -> {
                val value = extras?.getBoolean(EXTRA_BOOL_VALUE, false) ?: false
                ScrollerRepository.updateConfig(ctx) { it.copy(invertButtons = value) }
            }

            METHOD_SET_HOLD_REPEAT -> {
                val value = extras?.getBoolean(EXTRA_BOOL_VALUE, false) ?: false
                ScrollerRepository.updateConfig(ctx) { it.copy(holdToRepeat = value) }
            }

            METHOD_SET_PHONE_VOLUME -> {
                val enabled = extras?.getBoolean(EXTRA_BOOL_VALUE, true) ?: true
                ScrollerRepository.updateConfig(ctx) {
                    it.copy(
                        triggerSource = if (enabled) {
                            TriggerSource.ALL_DEVICES
                        } else {
                            TriggerSource.EXTERNAL_ONLY
                        }
                    )
                }
            }

            METHOD_SET_INTERCEPT_TOUCH -> {
                val enabled = extras?.getBoolean(EXTRA_BOOL_VALUE, false) ?: false
                ScrollerRepository.updateConfig(ctx) {
                    it.copy(interceptExternalTouch = enabled)
                }
            }

            METHOD_START_LEARNING -> {
                val target = arg?.let { name ->
                    LearningTarget.entries.firstOrNull { it.name == name }
                } ?: LearningTarget.NONE
                ScrollerRepository.startLearning(ctx, target)
            }

            METHOD_CANCEL_LEARNING -> {
                ScrollerRepository.cancelLearning(ctx)
            }

            METHOD_COMPLETE_LEARNING -> {
                val keyCode = extras?.getInt(EXTRA_KEY_CODE, AndroidKeyCodes.NO_KEY)
                    ?: AndroidKeyCodes.NO_KEY
                if (keyCode != AndroidKeyCodes.NO_KEY) {
                    ScrollerRepository.completeLearningKey(ctx, keyCode)
                }
            }

            METHOD_CLEAR_CUSTOM_DOWN -> ScrollerRepository.clearCustomDownKey(ctx)
            METHOD_CLEAR_CUSTOM_UP -> ScrollerRepository.clearCustomUpKey(ctx)
            METHOD_MARK_TILE_ADDED -> ScrollerRepository.setQuickTileAdded(ctx, true)
        }

        return buildStateBundle(ctx)
    }

    private fun refreshTile(ctx: Context) {
        runCatching {
            TileService.requestListeningState(
                ctx,
                ComponentName(ctx, ScrollTileService::class.java)
            )
        }
    }

    private fun buildStateBundle(ctx: Context): Bundle {
        val cfg = ScrollerRepository.config.value
        val enabled = AccessibilityStatusHelper.isAccessibilityEnabled(ctx)
        val bound = AccessibilityStatusHelper.isServiceActivelyBound(ctx)
        if (!enabled && !bound) {
            ScrollerRepository.setServiceConnected(ctx, false)
        }
        val batteryOk = runCatching {
            val pm = ctx.getSystemService(PowerManager::class.java)
            pm?.isIgnoringBatteryOptimizations(ctx.packageName) ?: true
        }.getOrDefault(true)
        val touchExplorationActive = runCatching {
            val am = ctx.getSystemService(AccessibilityManager::class.java)
            am?.isTouchExplorationEnabled ?: false
        }.getOrDefault(false)

        return Bundle().apply {
            putBoolean(KEY_SCROLLING_ENABLED, cfg.isScrollingEnabled)
            putString(KEY_PRESET, cfg.preset.name)
            putString(KEY_SCROLL_AXIS, cfg.axis.name)
            putInt(KEY_DISTANCE_PERCENT, cfg.distancePercent)
            putInt(KEY_DURATION_MS, cfg.durationMs)
            putBoolean(KEY_INVERT_BUTTONS, cfg.invertButtons)
            putBoolean(KEY_HOLD_TO_REPEAT, cfg.holdToRepeat)
            putString(KEY_TRIGGER_SOURCE, cfg.triggerSource.name)
            putBoolean(KEY_INTERCEPT_EXTERNAL_TOUCH, cfg.interceptExternalTouch)
            putInt(KEY_CUSTOM_DOWN, cfg.customDownKeyCode)
            putInt(KEY_CUSTOM_UP, cfg.customUpKeyCode)

            putBoolean(KEY_SERVICE_CONNECTED, ScrollerRepository.isServiceConnected.value)
            putBoolean(KEY_SERVICE_BOUND, bound)
            putBoolean(KEY_ENABLED_IN_SETTINGS, enabled)
            putBoolean(KEY_QUICK_TILE_ADDED, ScrollerRepository.isQuickTileAdded.value)
            putBoolean(KEY_BATTERY_UNRESTRICTED, batteryOk)
            putBoolean(KEY_TOUCH_EXPLORATION_ACTIVE, touchExplorationActive)
            putString(KEY_LEARNING_TARGET, ScrollerRepository.learningTarget.value.name)
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        const val AUTHORITY = "dev.local.keyscroll.state"
        val STATE_URI: Uri = "content://$AUTHORITY/state".toUri()

        const val METHOD_GET_STATE = "get_state"
        const val METHOD_TOGGLE_SCROLLING = "toggle_scrolling"
        const val METHOD_APPLY_PRESET = "apply_preset"
        const val METHOD_SET_DISTANCE = "set_distance"
        const val METHOD_SET_DURATION = "set_duration"
        const val METHOD_SET_INVERT = "set_invert"
        const val METHOD_SET_HOLD_REPEAT = "set_hold_repeat"
        const val METHOD_SET_PHONE_VOLUME = "set_phone_volume"
        const val METHOD_SET_INTERCEPT_TOUCH = "set_intercept_touch"
        const val METHOD_START_LEARNING = "start_learning"
        const val METHOD_CANCEL_LEARNING = "cancel_learning"
        const val METHOD_COMPLETE_LEARNING = "complete_learning"
        const val METHOD_CLEAR_CUSTOM_DOWN = "clear_custom_down"
        const val METHOD_CLEAR_CUSTOM_UP = "clear_custom_up"
        const val METHOD_MARK_TILE_ADDED = "mark_tile_added"

        const val EXTRA_INT_VALUE = "int_value"
        const val EXTRA_BOOL_VALUE = "bool_value"
        const val EXTRA_KEY_CODE = "key_code"

        private const val KEY_SCROLLING_ENABLED = "scrolling_enabled"
        private const val KEY_PRESET = "preset"
        private const val KEY_SCROLL_AXIS = "scroll_axis"
        private const val KEY_DISTANCE_PERCENT = "distance_percent"
        private const val KEY_DURATION_MS = "duration_ms"
        private const val KEY_INVERT_BUTTONS = "invert_buttons"
        private const val KEY_HOLD_TO_REPEAT = "hold_to_repeat"
        private const val KEY_TRIGGER_SOURCE = "trigger_source"
        private const val KEY_INTERCEPT_EXTERNAL_TOUCH = "intercept_external_touch"
        private const val KEY_CUSTOM_DOWN = "custom_down"
        private const val KEY_CUSTOM_UP = "custom_up"

        private const val KEY_SERVICE_CONNECTED = "service_connected"
        private const val KEY_SERVICE_BOUND = "service_bound"
        private const val KEY_ENABLED_IN_SETTINGS = "enabled_in_settings"
        private const val KEY_QUICK_TILE_ADDED = "quick_tile_added"
        private const val KEY_BATTERY_UNRESTRICTED = "battery_unrestricted"
        private const val KEY_TOUCH_EXPLORATION_ACTIVE = "touch_exploration_active"
        private const val KEY_LEARNING_TARGET = "learning_target"

        /** Broadcasts state changes to active [android.database.ContentObserver] listeners in `:ui`. */
        fun notifyStateChanged(context: Context) {
            runCatching {
                context.applicationContext.contentResolver.notifyChange(STATE_URI, null)
            }
        }

        fun call(
            context: Context,
            method: String,
            arg: String? = null,
            extras: Bundle? = null
        ): RemoteAppState? {
            val bundle = runCatching {
                context.contentResolver.call(STATE_URI, method, arg, extras)
            }.getOrNull() ?: return null
            return parseStateBundle(bundle)
        }

        fun parseStateBundle(bundle: Bundle): RemoteAppState {
            val presetName = bundle.getString(KEY_PRESET, ScrollPreset.REELS_SWIPE.name)
            val preset = ScrollPreset.entries.firstOrNull { it.name == presetName }
                ?: ScrollPreset.REELS_SWIPE

            val axisName = bundle.getString(KEY_SCROLL_AXIS, preset.axis.name)
            val axis = ScrollAxis.entries.firstOrNull { it.name == axisName } ?: preset.axis

            val sourceName = bundle.getString(KEY_TRIGGER_SOURCE, TriggerSource.ALL_DEVICES.name)
            val source = TriggerSource.entries.firstOrNull { it.name == sourceName }
                ?: TriggerSource.ALL_DEVICES

            val targetName = bundle.getString(KEY_LEARNING_TARGET, LearningTarget.NONE.name)
            val target = LearningTarget.entries.firstOrNull { it.name == targetName }
                ?: LearningTarget.NONE

            val config = ScrollConfig(
                isScrollingEnabled = bundle.getBoolean(KEY_SCROLLING_ENABLED, true),
                preset = preset,
                axis = axis,
                distancePercent = bundle.getInt(KEY_DISTANCE_PERCENT, preset.distancePercent),
                durationMs = bundle.getInt(KEY_DURATION_MS, preset.durationMs),
                invertButtons = bundle.getBoolean(KEY_INVERT_BUTTONS, false),
                holdToRepeat = bundle.getBoolean(KEY_HOLD_TO_REPEAT, false),
                triggerSource = source,
                interceptExternalTouch = bundle.getBoolean(KEY_INTERCEPT_EXTERNAL_TOUCH, false),
                customDownKeyCode = bundle.getInt(KEY_CUSTOM_DOWN, AndroidKeyCodes.NO_KEY),
                customUpKeyCode = bundle.getInt(KEY_CUSTOM_UP, AndroidKeyCodes.NO_KEY)
            )

            return RemoteAppState(
                config = config,
                isServiceConnected = bundle.getBoolean(KEY_SERVICE_CONNECTED, false),
                isServiceBound = bundle.getBoolean(KEY_SERVICE_BOUND, false),
                isEnabledInSettings = bundle.getBoolean(KEY_ENABLED_IN_SETTINGS, false),
                isQuickTileAdded = bundle.getBoolean(KEY_QUICK_TILE_ADDED, false),
                isBatteryUnrestricted = bundle.getBoolean(KEY_BATTERY_UNRESTRICTED, true),
                isTouchExplorationActive = bundle.getBoolean(KEY_TOUCH_EXPLORATION_ACTIVE, false),
                learningTarget = target
            )
        }
    }
}

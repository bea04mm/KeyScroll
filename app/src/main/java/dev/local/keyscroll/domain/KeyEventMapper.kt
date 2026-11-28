package dev.local.keyscroll.domain

import android.os.Build
import android.view.KeyEvent
import dev.local.keyscroll.model.AndroidKeyCodes
import dev.local.keyscroll.model.KeyEventSnapshot

/**
 * Bridges Android framework [KeyEvent] objects into pure domain snapshots and readable labels.
 */
object KeyEventMapper {

    /**
     * Converts a system [KeyEvent] into a [KeyEventSnapshot], detecting whether it came from an
     * external Bluetooth/USB device across both modern (API 29+) and legacy InputDevice APIs.
     */
    fun toSnapshot(event: KeyEvent): KeyEventSnapshot {
        val inputDevice = event.device
        val external = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            inputDevice?.isExternal == true
        } else {
            inputDevice != null && !inputDevice.isVirtual && inputDevice.id > 0
        }
        val actionInt = when (event.action) {
            KeyEvent.ACTION_DOWN -> AndroidKeyCodes.ACTION_DOWN
            KeyEvent.ACTION_UP -> AndroidKeyCodes.ACTION_UP
            else -> event.action
        }
        return KeyEventSnapshot(
            keyCode = event.keyCode,
            action = actionInt,
            repeatCount = event.repeatCount,
            isExternalDevice = external,
            deviceName = inputDevice?.name
        )
    }

    /** Formats an Android key code into a readable UI label (e.g., `KEYCODE_PAGE_DOWN` -> `"Page down"`). */
    fun friendlyKeyName(keyCode: Int): String {
        if (keyCode == AndroidKeyCodes.NO_KEY) return "Not set"
        return KeyEvent.keyCodeToString(keyCode)
            .removePrefix("KEYCODE_")
            .replace('_', ' ')
            .lowercase()
            .replaceFirstChar { it.uppercase() }
    }
}

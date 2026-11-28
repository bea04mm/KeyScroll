package dev.local.keyscroll.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.local.keyscroll.data.ScrollerRepository

/**
 * Quick Settings Tile so the user can turn button-scrolling ON or OFF in one tap
 * from the Android pull-down shade without opening the app or Android Settings.
 */
class ScrollTileService : TileService() {

    override fun onTileAdded() {
        super.onTileAdded()
        ScrollerRepository.setQuickTileAdded(this, true)
        updateTileAppearance()
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        ScrollerRepository.setQuickTileAdded(this, false)
    }

    override fun onStartListening() {
        super.onStartListening()
        ScrollerRepository.ensureInitialized(this)
        updateTileAppearance()
    }

    override fun onClick() {
        super.onClick()
        runCatching {
            ScrollerRepository.ensureInitialized(this)
            ScrollerRepository.setQuickTileAdded(this, true)

            if (!AccessibilityStatusHelper.isServiceActivelyBound(this)) {
                openAccessibilitySettingsAndCollapse()
                return
            }

            ScrollerRepository.toggleScrollingEnabled(this)
            updateTileAppearance()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openAccessibilitySettingsAndCollapse() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        // Android 14+ requires PendingIntent; API < 34 only has startActivityAndCollapse(Intent).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                10,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun updateTileAppearance() {
        runCatching {
            val tile = qsTile ?: return
            val serviceEnabled = AccessibilityStatusHelper.isServiceActivelyBound(this)
            val config = ScrollerRepository.config.value

            if (!serviceEnabled) {
                tile.state = Tile.STATE_INACTIVE
                tile.label = "KeyScroll"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Tap to enable"
                }
            } else if (config.isScrollingEnabled) {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "KeyScroll"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = config.preset.displayName
                }
            } else {
                tile.state = Tile.STATE_INACTIVE
                tile.label = "KeyScroll"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Volume normal"
                }
            }
            tile.updateTile()
        }
    }
}

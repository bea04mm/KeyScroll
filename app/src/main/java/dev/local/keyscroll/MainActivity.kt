package dev.local.keyscroll

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.local.keyscroll.domain.KeyEventMapper
import dev.local.keyscroll.model.LearningTarget
import dev.local.keyscroll.service.ScrollTileService
import dev.local.keyscroll.ui.MainScreen
import dev.local.keyscroll.ui.MainViewModel
import dev.local.keyscroll.ui.theme.KeyScrollTheme
import kotlinx.coroutines.launch

/**
 * App UI host running in the isolated `:ui` process with `excludeFromRecents="true"` so swiping
 * the UI away from Recent Apps does not tear down the Accessibility service process. Also opens
 * system setup screens and captures custom Bluetooth/hardware buttons during learning mode.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Cancel custom key learning on predictive back gestures (API 36+) as well as Back presses.
        val cancelLearningOnBack = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                viewModel.cancelLearning()
            }
        }
        onBackPressedDispatcher.addCallback(this, cancelLearningOnBack)

        lifecycleScope.launch {
            viewModel.learningTarget.collect { target ->
                cancelLearningOnBack.isEnabled = target != LearningTarget.NONE
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.refreshSystemStatus()
            }
        }

        setContent {
            KeyScrollTheme {
                MainScreen(
                    viewModel = viewModel,
                    onOpenAccessibilitySettings = ::openAccessibilitySettings,
                    onOpenAppInfoSettings = ::openAppInfoSettings,
                    onOpenBatterySettings = ::openBatterySettings,
                    onOpenXiaomiAutostart = ::openXiaomiAutostartSettings,
                    onPinQuickSettingsTile = ::pinQuickSettingsTile
                )
            }
        }
    }

    @SuppressLint("RestrictedApi", "GestureBackNavigation")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        return runCatching {
            val target = viewModel.learningTarget.value
            if (target != LearningTarget.NONE) {
                // Delegate hardware Back to OnBackPressedDispatcher so it cancels instead of binding.
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    return@runCatching super.dispatchKeyEvent(event)
                }
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    val snapshot = KeyEventMapper.toSnapshot(event)
                    viewModel.completeLearningKey(
                        keyCode = snapshot.keyCode,
                        deviceName = snapshot.deviceName,
                        isExternal = snapshot.isExternalDevice
                    )
                }
                return@runCatching true
            }
            super.dispatchKeyEvent(event)
        }.getOrElse { super.dispatchKeyEvent(event) }
    }

    private fun openAccessibilitySettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    private fun openAppInfoSettings() {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(intent)
        }
    }

    private fun openBatterySettings() {
        val opened = runCatching {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }.isSuccess
        if (!opened) {
            openAppInfoSettings()
        }
    }

    private fun openXiaomiAutostartSettings() {
        // Prefer MIUI/HyperOS Security Center's direct Autostart activity, then fallback action/App Info.
        val openedComponent = runCatching {
            val intent = Intent().apply {
                component = ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            }
            startActivity(intent)
        }.isSuccess
        if (openedComponent) return

        val openedAction = runCatching {
            startActivity(Intent("miui.intent.action.OP_AUTO_START"))
        }.isSuccess
        if (!openedAction) {
            openAppInfoSettings()
        }
    }

    private fun pinQuickSettingsTile() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        runCatching {
            val statusBarManager = getSystemService(StatusBarManager::class.java) ?: return
            statusBarManager.requestAddTileService(
                ComponentName(this, ScrollTileService::class.java),
                getString(R.string.tile_label),
                Icon.createWithResource(this, R.drawable.ic_tile_scroll),
                mainExecutor
            ) { result ->
                if (isDestroyed || isFinishing) return@requestAddTileService
                if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                    result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
                ) {
                    viewModel.markQuickTileAdded()
                }
                val msg = when (result) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                        "Quick Settings tile added!"

                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                        "Quick Settings tile is already added."

                    else -> "You can also add KeyScroll from the Quick Settings edit menu."
                }
                runCatching { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
            }
        }
    }
}

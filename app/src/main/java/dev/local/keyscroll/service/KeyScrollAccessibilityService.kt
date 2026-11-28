package dev.local.keyscroll.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.hardware.display.DisplayManager
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.service.quicksettings.TileService
import android.text.TextUtils
import android.util.DisplayMetrics
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import dev.local.keyscroll.data.ScrollerRepository
import dev.local.keyscroll.domain.GestureCalculator
import dev.local.keyscroll.domain.KeyActionResolver
import dev.local.keyscroll.domain.KeyEventMapper
import dev.local.keyscroll.model.KeyDecision
import dev.local.keyscroll.model.LearningTarget
import dev.local.keyscroll.model.ScrollDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * Queries both Settings toggle state and live AccessibilityManager binding, since OEM memory
 * cleaners can leave Settings toggled ON while the service process itself is disconnected.
 */
object AccessibilityStatusHelper {
    /** Returns true if KeyScroll is listed under Android's `ENABLED_ACCESSIBILITY_SERVICES`. */
    fun isAccessibilityEnabled(context: Context): Boolean {
        return runCatching {
            val expectedComponent = ComponentName(
                context,
                KeyScrollAccessibilityService::class.java
            ).flattenToString()
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false

            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                if (splitter.next().equals(expectedComponent, ignoreCase = true)) {
                    return true
                }
            }
            false
        }.getOrDefault(false)
    }

    /** Returns true if KeyScroll's AccessibilityService is actively connected/bound right now. */
    fun isServiceActivelyBound(context: Context): Boolean {
        if (ScrollerRepository.isServiceConnected.value) return true
        return runCatching {
            val am = context.getSystemService(AccessibilityManager::class.java) ?: return false
            val expectedComponent = ComponentName(
                context,
                KeyScrollAccessibilityService::class.java
            )
            am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { info ->
                    val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
                    ComponentName(serviceInfo.packageName, serviceInfo.name) == expectedComponent
                }
        }.getOrDefault(false)
    }
}

/**
 * Accessibility service that listens strictly for hardware/Bluetooth keys (`canRetrieveWindowContent="false"`)
 * and injects synthetic swipe gestures while keeping [KeepAliveForegroundService] active.
 */
class KeyScrollAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val isGestureRunning = AtomicBoolean(false)
    private val consumedDownKeys = mutableSetOf<Int>()
    private var gestureStartedAtMs = 0L
    private var configObserveJob: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        runCatching {
            ScrollerRepository.ensureInitialized(this)
            ScrollerRepository.setServiceConnected(this, true)
            KeepAliveForegroundService.start(this)

            configObserveJob?.cancel()
            configObserveJob = serviceScope.launch {
                ScrollerRepository.config
                    .drop(1)
                    .collectLatest {
                        refreshQuickSettingsTile()
                    }
            }
            refreshQuickSettingsTile()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Window content reading is intentionally disabled for user privacy.
    }

    override fun onInterrupt() {
        isGestureRunning.set(false)
        consumedDownKeys.clear()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        KeepAliveForegroundService.stop(this)
        ScrollerRepository.setServiceConnected(this, false)
        isGestureRunning.set(false)
        consumedDownKeys.clear()
        refreshQuickSettingsTile()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        KeepAliveForegroundService.stop(this)
        configObserveJob?.cancel()
        ScrollerRepository.setServiceConnected(this, false)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        return try {
            handleKeyEventSafely(event)
        } catch (_: Throwable) {
            isGestureRunning.set(false)
            false
        }
    }

    private fun handleKeyEventSafely(event: KeyEvent): Boolean {
        ScrollerRepository.ensureInitialized(this)
        val config = ScrollerRepository.config.value
        val isLearningMode = ScrollerRepository.learningTarget.value != LearningTarget.NONE

        val keyguardManager = getSystemService(KeyguardManager::class.java)
        val isLocked = keyguardManager?.isKeyguardLocked == true
        val powerManager = getSystemService(PowerManager::class.java)
        val isInteractive = powerManager?.isInteractive != false

        val snapshot = KeyEventMapper.toSnapshot(event)

        if (isLearningMode && event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) {
                ScrollerRepository.cancelLearning(this)
            }
            return true
        }

        // Only consume ACTION_UP if we actually consumed its matching ACTION_DOWN.
        if (event.action == KeyEvent.ACTION_UP && !isLearningMode) {
            return consumedDownKeys.remove(event.keyCode)
        }

        if (consumedDownKeys.size > 32) {
            consumedDownKeys.clear()
        }

        return when (
            val decision = KeyActionResolver.resolve(
                event = snapshot,
                config = config,
                isKeyguardLocked = isLocked,
                isLearningMode = isLearningMode,
                isScreenInteractive = isInteractive
            )
        ) {
            is KeyDecision.PerformScroll -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    consumedDownKeys.add(event.keyCode)
                }
                performScrollGesture(decision.direction)
                true
            }

            KeyDecision.ConsumeOnly -> {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    consumedDownKeys.add(event.keyCode)
                }
                true
            }

            is KeyDecision.CaptureLearningKey -> {
                consumedDownKeys.add(event.keyCode)
                ScrollerRepository.completeLearningKey(
                    context = this,
                    keyCode = decision.keyCode,
                    deviceName = decision.deviceName,
                    isExternal = decision.isExternal
                )
                true
            }

            KeyDecision.PassThrough -> false
        }
    }

    private fun performScrollGesture(direction: ScrollDirection) {
        val config = ScrollerRepository.config.value
        val now = SystemClock.uptimeMillis()
        // Prevent stacked overlapping gestures while the current swipe is still animating.
        if (isGestureRunning.get() && now - gestureStartedAtMs < config.durationMs + 100L) {
            return
        }

        runCatching {
            val (widthPx, heightPx) = currentScreenSize()
            val spec = GestureCalculator.calculateSwipe(
                screenWidthPx = widthPx,
                screenHeightPx = heightPx,
                direction = direction,
                config = config
            )

            if (abs(spec.endY - spec.startY) < 1f) {
                return
            }

            val path = Path().apply {
                moveTo(spec.startX, spec.startY)
                lineTo(spec.endX, spec.endY)
            }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, spec.durationMs))
                .build()

            gestureStartedAtMs = now
            isGestureRunning.set(true)
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        isGestureRunning.set(false)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        isGestureRunning.set(false)
                    }
                },
                null
            )

            if (!dispatched) {
                isGestureRunning.set(false)
            }
        }.onFailure {
            isGestureRunning.set(false)
        }
    }

    /**
     * Reads physical display dimensions without invoking WindowManager.currentWindowMetrics
     * directly on a non-visual Service context (which throws on Android 11+ / OEM ROMs).
     */
    private fun currentScreenSize(): Pair<Int, Int> {
        runCatching {
            val displayManager = getSystemService(DisplayManager::class.java)
            val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
            if (display != null) {
                val metrics = DisplayMetrics()
                @Suppress("DEPRECATION")
                display.getRealMetrics(metrics)
                if (metrics.widthPixels > 0 && metrics.heightPixels > 0) {
                    return metrics.widthPixels to metrics.heightPixels
                }
            }
        }

        val fallback = resources.displayMetrics
        return fallback.widthPixels.coerceAtLeast(100) to fallback.heightPixels.coerceAtLeast(100)
    }

    private fun refreshQuickSettingsTile() {
        runCatching {
            TileService.requestListeningState(
                this,
                ComponentName(this, ScrollTileService::class.java)
            )
        }
    }
}

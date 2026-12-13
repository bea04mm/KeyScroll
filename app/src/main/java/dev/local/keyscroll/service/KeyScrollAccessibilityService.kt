package dev.local.keyscroll.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.TouchInteractionController
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.service.quicksettings.TileService
import android.text.TextUtils
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import dev.local.keyscroll.data.ScrollerRepository
import dev.local.keyscroll.domain.GestureCalculator
import dev.local.keyscroll.domain.KeyActionResolver
import dev.local.keyscroll.domain.KeyEventMapper
import dev.local.keyscroll.model.DisplayRotations
import dev.local.keyscroll.model.ExternalTouchDecision
import dev.local.keyscroll.model.KeyDecision
import dev.local.keyscroll.model.LearningTarget
import dev.local.keyscroll.model.ScrollConfig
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
 * Accessibility service with `canRetrieveWindowContent="false"` that intercepts hardware/Bluetooth
 * key events (and external Touch-Swipe ring motions on Android 13+ when enabled), dispatches
 * synthetic scroll/tap gestures, and keeps [KeepAliveForegroundService] active.
 */
class KeyScrollAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val isGestureRunning = AtomicBoolean(false)
    private val consumedDownKeys = mutableSetOf<Int>()
    private var gestureStartedAtMs = 0L
    private var configObserveJob: Job? = null
    private val externalTouchBridge: ExternalTouchBridge? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ExternalTouchBridge()
        } else {
            null
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        runCatching {
            val initialConfig = ScrollerRepository.ensureInitialized(this)
            ScrollerRepository.setServiceConnected(this, true)
            KeepAliveForegroundService.start(this)
            syncExternalTouchBridge(initialConfig)

            configObserveJob?.cancel()
            configObserveJob = serviceScope.launch {
                ScrollerRepository.config
                    .drop(1)
                    .collectLatest { updatedConfig ->
                        syncExternalTouchBridge(updatedConfig)
                        refreshQuickSettingsTile()
                    }
            }
            refreshQuickSettingsTile()
        }.onFailure { error ->
            Log.w(TAG, "onServiceConnected failed", error)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Window content reading is intentionally disabled for user privacy.
    }

    override fun onInterrupt() {
        isGestureRunning.set(false)
        consumedDownKeys.clear()
        mainHandler.removeCallbacksAndMessages(null)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        KeepAliveForegroundService.stop(this)
        mainHandler.removeCallbacksAndMessages(null)
        disableExternalTouchBridge()
        configObserveJob?.cancel()
        configObserveJob = null
        ScrollerRepository.setServiceConnected(this, false)
        isGestureRunning.set(false)
        consumedDownKeys.clear()
        refreshQuickSettingsTile()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        KeepAliveForegroundService.stop(this)
        mainHandler.removeCallbacksAndMessages(null)
        disableExternalTouchBridge()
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

        val isLocked = isKeyguardLockedNow()
        val isInteractive = isScreenInteractiveNow()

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
                    keyCode = decision.keyCode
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

            if (abs(spec.endX - spec.startX) < 1f && abs(spec.endY - spec.startY) < 1f) {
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

    private fun performTapGesture(x: Float, y: Float) {
        runCatching {
            val (widthPx, heightPx) = currentScreenSize()
            val safeX = x.coerceIn(0f, (widthPx - 1).coerceAtLeast(0).toFloat())
            val safeY = y.coerceIn(0f, (heightPx - 1).coerceAtLeast(0).toFloat())
            val path = Path().apply { moveTo(safeX, safeY) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, 20L))
                .build()
            dispatchGesture(gesture, null, null)
        }
    }

    private fun defaultDisplay(): Display? =
        getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)

    /**
     * Reads physical display dimensions without invoking WindowManager.currentWindowMetrics
     * directly on a non-visual Service context (which throws on Android 11+ / OEM ROMs).
     */
    private fun currentScreenSize(): Pair<Int, Int> {
        runCatching {
            val display = defaultDisplay()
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

    private fun currentDisplayRotationDegrees(): Int =
        runCatching {
            when (defaultDisplay()?.rotation) {
                Surface.ROTATION_90 -> DisplayRotations.ROTATION_90
                Surface.ROTATION_180 -> DisplayRotations.ROTATION_180
                Surface.ROTATION_270 -> DisplayRotations.ROTATION_270
                else -> DisplayRotations.ROTATION_0
            }
        }.getOrDefault(DisplayRotations.ROTATION_0)

    private fun isKeyguardLockedNow(): Boolean =
        getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    private fun isScreenInteractiveNow(): Boolean =
        getSystemService(PowerManager::class.java)?.isInteractive != false

    private fun syncExternalTouchBridge(config: ScrollConfig) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        externalTouchBridge?.sync(shouldIntercept = config.isScrollingEnabled && config.interceptExternalTouch)
    }

    private fun disableExternalTouchBridge() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        externalTouchBridge?.sync(shouldIntercept = false)
    }

    private fun refreshQuickSettingsTile() {
        runCatching {
            TileService.requestListeningState(
                this,
                ComponentName(this, ScrollTileService::class.java)
            )
        }
    }

    /**
     * Dynamically toggles TouchInteractionController only when Touch-Swipe Ring mode is active
     * and scrolling is ON, delegating phone finger touches while converting external ring swipes
     * into the active Scroll Style gesture and replaying stationary ring taps as screen clicks.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private inner class ExternalTouchBridge {
        private var controller: TouchInteractionController? = null
        private var isRegistered = false
        private var externalTouchSequenceActive = false
        private var delegatingRequestedForSequence = false
        private var externalTouchStartX = 0f
        private var externalTouchLastX = 0f
        private var externalTouchStartY = 0f
        private var externalTouchLastY = 0f

        private val callback = object : TouchInteractionController.Callback {
            override fun onMotionEvent(event: MotionEvent) {
                val ctrl = controller ?: return
                val isExternal = event.device?.isExternal == true
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        delegatingRequestedForSequence = false
                        if (isExternal) {
                            val canIntercept = KeyActionResolver.canInterceptExternalTouch(
                                config = ScrollerRepository.config.value,
                                isKeyguardLocked = isKeyguardLockedNow(),
                                isScreenInteractive = isScreenInteractiveNow()
                            )
                            if (canIntercept) {
                                externalTouchSequenceActive = true
                                externalTouchStartX = event.x
                                externalTouchLastX = event.x
                                externalTouchStartY = event.y
                                externalTouchLastY = event.y
                                // Hold external touch so ring swipes don't reach the app underneath.
                                return
                            }
                        }
                        externalTouchSequenceActive = false
                        requestDelegatingSafely(ctrl)
                    }

                    MotionEvent.ACTION_MOVE -> {
                        if (externalTouchSequenceActive && isExternal) {
                            externalTouchLastX = event.x
                            externalTouchLastY = event.y
                        } else if (!externalTouchSequenceActive) {
                            requestDelegatingSafely(ctrl)
                        }
                    }

                    MotionEvent.ACTION_POINTER_DOWN -> {
                        if (!externalTouchSequenceActive) {
                            requestDelegatingSafely(ctrl)
                        }
                    }

                    MotionEvent.ACTION_UP -> {
                        delegatingRequestedForSequence = false
                        if (externalTouchSequenceActive && isExternal) {
                            val deltaX = maxSignedDelta(event.x, externalTouchStartX, externalTouchLastX)
                            val deltaY = maxSignedDelta(event.y, externalTouchStartY, externalTouchLastY)
                            val tapX = event.x
                            val tapY = event.y
                            externalTouchSequenceActive = false

                            when (
                                val decision = KeyActionResolver.resolveExternalTouch(
                                    deltaX = deltaX,
                                    deltaY = deltaY,
                                    config = ScrollerRepository.config.value,
                                    isKeyguardLocked = isKeyguardLockedNow(),
                                    isScreenInteractive = isScreenInteractiveNow(),
                                    displayRotationDegrees = currentDisplayRotationDegrees()
                                )
                            ) {
                                is ExternalTouchDecision.PerformScroll -> {
                                    // Wait briefly for TouchInteractionController to settle to STATE_CLEAR.
                                    mainHandler.postDelayed({ performScrollGesture(decision.direction) }, 25L)
                                }

                                ExternalTouchDecision.ReplayTapClick -> {
                                    mainHandler.postDelayed({ performTapGesture(tapX, tapY) }, 10L)
                                }

                                ExternalTouchDecision.Ignore -> Unit
                            }
                        } else {
                            externalTouchSequenceActive = false
                        }
                    }

                    MotionEvent.ACTION_CANCEL -> {
                        externalTouchSequenceActive = false
                        delegatingRequestedForSequence = false
                    }
                }
            }

            override fun onStateChanged(state: Int) {
                if (state == TouchInteractionController.STATE_CLEAR) {
                    externalTouchSequenceActive = false
                    delegatingRequestedForSequence = false
                }
            }
        }

        private fun maxSignedDelta(current: Float, start: Float, last: Float): Float {
            val currentDelta = current - start
            val lastDelta = last - start
            return if (abs(currentDelta) >= abs(lastDelta)) currentDelta else lastDelta
        }

        private fun requestDelegatingSafely(ctrl: TouchInteractionController) {
            if (delegatingRequestedForSequence) return
            val state = ctrl.state
            if (state != TouchInteractionController.STATE_DELEGATING &&
                state != TouchInteractionController.STATE_TOUCH_EXPLORING
            ) {
                delegatingRequestedForSequence = true
                runCatching { ctrl.requestDelegating() }
                    .onFailure { delegatingRequestedForSequence = false }
            }
        }

        fun sync(shouldIntercept: Boolean) {
            runCatching {
                val touchFlags =
                    AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE or
                        AccessibilityServiceInfo.FLAG_SEND_MOTION_EVENTS
                val info = serviceInfo
                if (info != null) {
                    val targetFlags = if (shouldIntercept) {
                        info.flags or touchFlags
                    } else {
                        info.flags and touchFlags.inv()
                    }
                    if (info.flags != targetFlags) {
                        info.flags = targetFlags
                        serviceInfo = info
                    }
                }

                if (shouldIntercept && !isRegistered) {
                    val ctrl = getTouchInteractionController(Display.DEFAULT_DISPLAY)
                    controller = ctrl
                    ctrl.registerCallback(
                        ContextCompat.getMainExecutor(this@KeyScrollAccessibilityService),
                        callback
                    )
                    isRegistered = true
                } else if (!shouldIntercept && isRegistered) {
                    externalTouchSequenceActive = false
                    delegatingRequestedForSequence = false
                    controller?.unregisterCallback(callback)
                    controller = null
                    isRegistered = false
                }
            }.onFailure { error ->
                Log.w(TAG, "ExternalTouchBridge.sync failed", error)
            }
        }
    }

    companion object {
        private const val TAG = "KeyScrollService"
    }
}

package com.foodrescue.watcher.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.foodrescue.watcher.alert.AlertDispatcher
import com.foodrescue.watcher.alert.LocalAlarmChannel
import com.foodrescue.watcher.alert.WebhookAlertChannel
import com.foodrescue.watcher.data.DealHistoryStore
import com.foodrescue.watcher.data.PrefsManager
import com.foodrescue.watcher.detector.DealDetector
import com.foodrescue.watcher.detector.ZomatoFoodRescueDetector
import com.foodrescue.watcher.model.DealAlert
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Thin AccessibilityService shell that delegates detection to DealDetectors
 * (with throttled ML Kit OCR fallback for image-based text) and fans out alerts via AlertDispatcher.
 */
class FoodRescueAccessibilityService : AccessibilityService() {

    private lateinit var prefs: PrefsManager
    private lateinit var historyStore: DealHistoryStore
    private lateinit var dispatcher: AlertDispatcher
    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val detectors: List<DealDetector> = listOf(
        ZomatoFoodRescueDetector()
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastAlertTimestampMs = 0L
    private var lastAlertSignature = ""
    private var lastOcrTimestampMs = 0L
    private var ocrInFlight = false

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        scheduleRefreshLoop()
    }

    private val refreshRunnable = object : Runnable {
        override fun run() {
            if (!::prefs.isInitialized || !prefs.isWatcherEnabled || !prefs.autoRefreshEnabled) {
                return
            }
            try {
                performPullToRefreshIfTargetActive()
            } finally {
                val intervalMs = prefs.autoRefreshIntervalSeconds * 1000L
                mainHandler.postDelayed(this, intervalMs)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.w(TAG, "onServiceConnected")
        prefs = PrefsManager(this)
        prefs.registerChangeListener(prefsListener)
        historyStore = DealHistoryStore(this)
        LocalAlarmChannel.ensureChannel(this)
        dispatcher = AlertDispatcher(
            channels = listOf(
                LocalAlarmChannel(),
                WebhookAlertChannel { prefs.webhookUrl }
            )
        )
        isServiceRunning = true
        scheduleRefreshLoop()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!::prefs.isInitialized || !prefs.isWatcherEnabled) return
        val root = rootInActiveWindow ?: return
        val rootPkg = root.packageName?.toString() ?: return
        val detector = detectors.firstOrNull { it.targetPackage == rootPkg } ?: return
        val keywords = prefs.parsedKeywords()
        if (keywords.isEmpty()) return

        val collectedTexts = mutableListOf<String>()
        collectVisibleTexts(root, collectedTexts, maxNodes = 200)

        val alert = detector.detect(collectedTexts, keywords, prefs.maxPriceInr)
        if (alert != null) {
            emitIfNotDuplicate(alert)
            return
        }

        if (prefs.ocrFallbackEnabled) {
            maybeRunOcrFallback(detector, keywords, prefs.maxPriceInr)
        }
    }

    override fun onInterrupt() {
        mainHandler.removeCallbacks(refreshRunnable)
    }

    override fun onDestroy() {
        isServiceRunning = false
        mainHandler.removeCallbacks(refreshRunnable)
        if (::prefs.isInitialized) {
            prefs.unregisterChangeListener(prefsListener)
        }
        textRecognizer.close()
        super.onDestroy()
    }

    private fun emitIfNotDuplicate(alert: DealAlert) {
        val now = System.currentTimeMillis()
        val cooldownMs = prefs.cooldownSeconds * 1000L
        val isDuplicate = alert.signature == lastAlertSignature && (now - lastAlertTimestampMs) < cooldownMs

        if (!isDuplicate) {
            lastAlertTimestampMs = now
            lastAlertSignature = alert.signature
            historyStore.record(alert)
            dispatcher.dispatch(this, alert)
        }
    }

    private fun maybeRunOcrFallback(
        detector: DealDetector,
        keywords: List<String>,
        maxPriceInr: Int
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val now = System.currentTimeMillis()
        if (ocrInFlight || (now - lastOcrTimestampMs) < OCR_THROTTLE_MS) return

        ocrInFlight = true
        lastOcrTimestampMs = now

        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val hardwareBitmap = Bitmap.wrapHardwareBuffer(
                        screenshot.hardwareBuffer,
                        screenshot.colorSpace
                    )
                    screenshot.hardwareBuffer.close()

                    if (hardwareBitmap == null) {
                        ocrInFlight = false
                        return
                    }

                    val softwareBitmap = hardwareBitmap.copy(Bitmap.Config.ARGB_8888, false)
                    hardwareBitmap.recycle()

                    if (softwareBitmap == null) {
                        ocrInFlight = false
                        return
                    }

                    val inputImage = InputImage.fromBitmap(softwareBitmap, 0)
                    textRecognizer.process(inputImage)
                        .addOnSuccessListener { visionText ->
                            val lines = visionText.textBlocks
                                .flatMap { block -> block.lines }
                                .map { it.text.trim() }
                                .filter { it.isNotEmpty() }

                            val ocrAlert = detector.detect(lines, keywords, maxPriceInr)
                            if (ocrAlert != null) {
                                emitIfNotDuplicate(ocrAlert)
                            }
                        }
                        .addOnCompleteListener {
                            softwareBitmap.recycle()
                            ocrInFlight = false
                        }
                }

                override fun onFailure(errorCode: Int) {
                    ocrInFlight = false
                }
            }
        )
    }

    private fun scheduleRefreshLoop() {
        mainHandler.removeCallbacks(refreshRunnable)
        if (::prefs.isInitialized && prefs.isWatcherEnabled && prefs.autoRefreshEnabled) {
            mainHandler.postDelayed(refreshRunnable, prefs.autoRefreshIntervalSeconds * 1000L)
        }
    }

    private fun performPullToRefreshIfTargetActive() {
        val activePkg = rootInActiveWindow?.packageName?.toString()
        val windowPkgs = windows.mapNotNull { it.root?.packageName?.toString() }
        val targetVisible = (activePkg != null && detectors.any { it.targetPackage == activePkg }) ||
            windowPkgs.any { pkg -> detectors.any { it.targetPackage == pkg } }
        Log.w(TAG, "tick activePkg=$activePkg windowPkgs=$windowPkgs targetVisible=$targetVisible")
        if (!targetVisible) return

        val metrics = resources.displayMetrics
        val x = metrics.widthPixels * 0.5f
        val startY = metrics.heightPixels * 0.35f
        val endY = metrics.heightPixels * 0.85f

        val swipePath = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }

        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(swipePath, 0L, 350L))
            .build()

        val dispatched = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    Log.w(TAG, "Pull-to-refresh gesture completed")
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    Log.w(TAG, "Pull-to-refresh gesture cancelled")
                }
            },
            null
        )
        Log.w(TAG, "dispatchGesture returned=$dispatched")
    }

    private fun collectVisibleTexts(
        node: AccessibilityNodeInfo?,
        out: MutableList<String>,
        maxNodes: Int
    ) {
        if (node == null || out.size >= maxNodes) return

        val text = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()

        if (!text.isNullOrEmpty()) {
            out.add(text)
        }
        if (!desc.isNullOrEmpty() && desc != text && out.size < maxNodes) {
            out.add(desc)
        }

        for (i in 0 until node.childCount) {
            if (out.size >= maxNodes) break
            collectVisibleTexts(node.getChild(i), out, maxNodes)
        }
    }

    companion object {
        private const val TAG = "FoodRescueRefresh"
        private const val OCR_THROTTLE_MS = 4000L

        @Volatile
        var isServiceRunning: Boolean = false
            private set
    }
}

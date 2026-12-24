package com.motionplay.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent as AndroidMotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.motionplay.app.R
import com.motionplay.app.accessibility.MotionAccessibilityService
import com.motionplay.app.mapping.GameAdapter
import com.motionplay.app.mapping.GamePreferences
import com.motionplay.app.mapping.GameProfiles
import com.motionplay.app.mapping.TouchAction
import com.motionplay.app.motion.MotionController
import com.motionplay.app.motion.MotionControlState
import com.motionplay.app.motion.MotionEvent
import java.util.concurrent.Executors

class FloatingCameraService : Service(), LifecycleOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var motionController: MotionController

    private lateinit var windowManager: WindowManager
    private var floatingView: FrameLayout? = null
    private var previewView: PreviewView? = null
    private var hudTextView: TextView? = null

    // Tap bubbles A, B, C, D
    private val bubbleViews = mutableMapOf<Char, FrameLayout>()
    private val bubbleParams = mutableMapOf<Char, WindowManager.LayoutParams>()

    // Floating configuration menu
    private var menuView: FrameLayout? = null
    private var menuParams: WindowManager.LayoutParams? = null
    private var menuContentLayout: LinearLayout? = null
    private var menuHandleTextView: TextView? = null
    private var lockStatusTextView: TextView? = null

    private var cameraProvider: ProcessCameraProvider? = null
    private var preview: Preview? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var displayListener: DisplayManager.DisplayListener? = null

    private var pendingGamePackage: String? = null
    private var currentGameId: String = "subway_surfers"
    private var gameAdapter: GameAdapter = GameProfiles.getAdapterForGame("subway_surfers")

    // Manual orientation override: null = Auto, true = Force Landscape, false = Force Portrait
    private var manualOrientationOverride: Boolean? = null

    // Edge-triggered independent states and hysteresis tracking for each MotionEvent
    private val motionArmedStates = mutableMapOf<MotionEvent, Boolean>().apply {
        MotionEvent.entries.forEach { this[it] = true }
    }
    private val motionNeutralCounts = mutableMapOf<MotionEvent, Int>().apply {
        MotionEvent.entries.forEach { this[it] = 3 }
    }

    private var isBubblesLocked = false
    private var isMenuMinimized = false
    private lateinit var gamePreferences: GamePreferences

    override fun onCreate() {
        super.onCreate()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        motionController = MotionController(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        gamePreferences = GamePreferences(this)
        createNotificationChannel()
        removeExistingOverlayViews()
        setupDisplayListener()
        createFloatingWindow()
    }

    private fun setupDisplayListener() {
        try {
            val displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            displayListener = object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) {}
                override fun onDisplayRemoved(displayId: Int) {}
                override fun onDisplayChanged(displayId: Int) {
                    try {
                        if (manualOrientationOverride == null) {
                            val newRotation = @Suppress("DEPRECATION") windowManager.defaultDisplay.rotation
                            preview?.targetRotation = newRotation
                            imageAnalysis?.targetRotation = newRotation
                            updateContainerOrientation()
                        }
                        android.util.Log.d("MotionPlayService", "Display rotation changed")
                    } catch (e: Exception) {
                        android.util.Log.e("MotionPlayService", "Error in onDisplayChanged", e)
                    }
                }
            }
            displayManager.registerDisplayListener(displayListener, null)
        } catch (e: Exception) {
            android.util.Log.e("MotionPlayService", "Failed to register DisplayListener", e)
        }
    }

    private fun updateContainerOrientation() {
        val density = resources.displayMetrics.density
        val isLandscape = when (manualOrientationOverride) {
            true -> true
            false -> false
            null -> resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
                    (@Suppress("DEPRECATION") windowManager.defaultDisplay.rotation == android.view.Surface.ROTATION_90 ||
                     @Suppress("DEPRECATION") windowManager.defaultDisplay.rotation == android.view.Surface.ROTATION_270)
        }

        val newWidth = if (isLandscape) (140 * density).toInt() else (100 * density).toInt()
        val newHeight = if (isLandscape) (100 * density).toInt() else (140 * density).toInt()

        floatingView?.let { view ->
            val params = view.layoutParams as? WindowManager.LayoutParams
            if (params != null) {
                params.width = newWidth
                params.height = newHeight
                try {
                    windowManager.updateViewLayout(view, params)
                } catch (e: Exception) {}
            }
        }
    }

    private fun applyManualOrientationOverride() {
        updateContainerOrientation()
        val targetRot = when (manualOrientationOverride) {
            true -> android.view.Surface.ROTATION_90
            false -> android.view.Surface.ROTATION_0
            null -> @Suppress("DEPRECATION") windowManager.defaultDisplay.rotation
        }

        try {
            preview?.targetRotation = targetRot
            imageAnalysis?.targetRotation = targetRot
        } catch (e: Exception) {}
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        intent?.getStringExtra("game_package")?.let { pkg ->
            pendingGamePackage = pkg
            currentGameId = pkg.replace('.', '_')
        }
        intent?.getStringExtra("game_id")?.let { id ->
            currentGameId = id
        }
        intent?.getStringExtra("game_package")?.let { pkg ->
            gameAdapter = GameProfiles.getAdapterForGame(pkg)
        }

        isBubblesLocked = gamePreferences.isBubbleLocked(currentGameId)
        refreshBubbles()
        refreshMenuLockStatus()
        updateContainerOrientation()

        val notification = createNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(102, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
        } else {
            startForeground(102, notification)
        }

        startCamera()
        return START_STICKY
    }

    private fun removeExistingOverlayViews() {
        try {
            floatingView?.let { windowManager.removeView(it) }
        } catch (e: Exception) {}
        floatingView = null

        bubbleViews.values.forEach { view ->
            try { windowManager.removeView(view) } catch (e: Exception) {}
        }
        bubbleViews.clear()

        menuView?.let {
            try { windowManager.removeView(it) } catch (e: Exception) {}
        }
        menuView = null
    }

    private fun createFloatingWindow() {
        val density = resources.displayMetrics.density
        val isLandscape = when (manualOrientationOverride) {
            true -> true
            false -> false
            null -> resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
                    (@Suppress("DEPRECATION") windowManager.defaultDisplay.rotation == android.view.Surface.ROTATION_90 ||
                     @Suppress("DEPRECATION") windowManager.defaultDisplay.rotation == android.view.Surface.ROTATION_270)
        }
        val width = if (isLandscape) (140 * density).toInt() else (100 * density).toInt()
        val height = if (isLandscape) (100 * density).toInt() else (140 * density).toInt()

        val container = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            elevation = 15f
            isClickable = true
            isFocusable = true
        }

        previewView = PreviewView(this).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
        container.addView(previewView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // HUD overlay inside bottom of floating window
        hudTextView = TextView(this).apply {
            text = "PAUSED"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(180, 25, 30, 42))
            isClickable = false
            isFocusable = false
        }
        val hudParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, (32 * density).toInt()).apply {
            gravity = Gravity.BOTTOM
        }
        container.addView(hudTextView, hudParams)

        val params = WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (50 * density).toInt()
            y = (100 * density).toInt()
        }

        // Make floating camera window draggable
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        container.setOnTouchListener { _, event ->
            when (event.action) {
                AndroidMotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                AndroidMotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(container, params)
                    true
                }
                AndroidMotionEvent.ACTION_UP -> {
                    container.performClick()
                    true
                }
                else -> false
            }
        }

        try {
            windowManager.addView(container, params)
            floatingView = container
        } catch (e: Exception) {
            android.util.Log.e("MotionPlayService", "Failed to add floating preview view", e)
        }

        // Create Tap Bubbles A, B, C, D and Floating Menu
        createTapBubbles()
        createFloatingMenu()
    }

    private fun createTapBubbles() {
        val bubbleIds = listOf('A', 'B', 'C', 'D')
        val density = resources.displayMetrics.density
        val size = (56 * density).toInt()
        val screenWidth = resources.displayMetrics.widthPixels.toFloat()
        val screenHeight = resources.displayMetrics.heightPixels.toFloat()

        bubbleIds.forEach { id ->
            val coords = gamePreferences.getBubbleCoords(currentGameId, id)
            val startX = (coords.first * screenWidth).toInt()
            val startY = (coords.second * screenHeight).toInt()

            val bubbleContainer = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb(200, 0, 229, 255))
                    setStroke(3, Color.WHITE)
                }
                elevation = 20f
                isClickable = true
                isFocusable = true
            }
            bubbleContainer.setOnClickListener { /* no-op click */ }

            val textView = TextView(this).apply {
                text = id.toString()
                textSize = 22f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.BLACK)
                isClickable = false
                isFocusable = false
            }
            bubbleContainer.addView(textView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

            val params = WindowManager.LayoutParams(
                size,
                size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = startX
                y = startY
            }

            // Draggable touch listener for bubbles (only when unlocked)
            var initialX = 0
            var initialY = 0
            var initialTouchX = 0f
            var initialTouchY = 0f

            bubbleContainer.setOnTouchListener { _, event ->
                android.util.Log.d("MotionPlayService", "Bubble $id event: ${event.action}, locked=$isBubblesLocked")
                if (isBubblesLocked) return@setOnTouchListener false

                when (event.action) {
                    AndroidMotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        true
                    }
                    AndroidMotionEvent.ACTION_MOVE -> {
                        params.x = initialX + (event.rawX - initialTouchX).toInt()
                        params.y = initialY + (event.rawY - initialTouchY).toInt()
                        try {
                            windowManager.updateViewLayout(bubbleContainer, params)
                        } catch (e: Exception) {}
                        true
                    }
                    AndroidMotionEvent.ACTION_UP -> {
                        bubbleContainer.performClick()
                        val normX = params.x.toFloat() / screenWidth
                        val normY = params.y.toFloat() / screenHeight
                        gamePreferences.setBubbleCoords(currentGameId, id, normX, normY)
                        true
                    }
                    else -> false
                }
            }

            try {
                windowManager.addView(bubbleContainer, params)
                bubbleViews[id] = bubbleContainer
                bubbleParams[id] = params
            } catch (e: Exception) {
                android.util.Log.e("MotionPlayService", "Failed to add bubble $id", e)
            }
        }
    }

    private fun refreshBubbles() {
        val bubbleCount = gamePreferences.getBubbleCount(currentGameId)
        val bubbleIds = listOf('A', 'B', 'C', 'D')
        bubbleIds.forEachIndexed { index, id ->
            val view = bubbleViews[id]
            if (view != null) {
                view.visibility = if (index < bubbleCount) android.view.View.VISIBLE else android.view.View.GONE
            }
        }
    }

    private fun createFloatingMenu() {
        val density = resources.displayMetrics.density

        val menuContainer = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 16 * density
                setColor(Color.argb(230, 27, 30, 46))
                setStroke(2, Color.parseColor("#00E5FF"))
            }
            elevation = 25f
            isClickable = true
            isFocusable = true
        }

        // Minimized handle view with recognizable gear icon (distinct from A,B,C,D bubbles)
        menuHandleTextView = TextView(this).apply {
            text = "⚙"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#00E5FF"))
            visibility = android.view.View.GONE
            isClickable = false
            isFocusable = false
        }
        menuContainer.addView(menuHandleTextView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        val contentLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((12 * density).toInt(), (10 * density).toInt(), (12 * density).toInt(), (10 * density).toInt())
        }

        lockStatusTextView = TextView(this).apply {
            text = if (isBubblesLocked) "🔒 Bubbles Locked" else "🔓 Bubbles Unlocked"
            textSize = 13f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, (8 * density).toInt())
            isClickable = false
            isFocusable = false
        }
        contentLayout.addView(lockStatusTextView)

        val lockButton = TextView(this).apply {
            text = "Toggle Lock"
            textSize = 12f
            setTextColor(Color.BLACK)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8 * density
                setColor(Color.parseColor("#00E5FF"))
            }
            setPadding((10 * density).toInt(), (6 * density).toInt(), (10 * density).toInt(), (6 * density).toInt())
            setOnClickListener {
                isBubblesLocked = !isBubblesLocked
                gamePreferences.setBubbleLocked(currentGameId, isBubblesLocked)
                refreshMenuLockStatus()
            }
        }
        contentLayout.addView(lockButton, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = (6 * density).toInt()
        })

        val orientationButton = TextView(this).apply {
            text = "Mode: Auto"
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8 * density
                setColor(Color.parseColor("#FF9800"))
            }
            setPadding((10 * density).toInt(), (6 * density).toInt(), (10 * density).toInt(), (6 * density).toInt())
            setOnClickListener {
                manualOrientationOverride = when (manualOrientationOverride) {
                    null -> true
                    true -> false
                    false -> null
                }
                text = when (manualOrientationOverride) {
                    true -> "Mode: Landscape"
                    false -> "Mode: Portrait"
                    null -> "Mode: Auto"
                }
                applyManualOrientationOverride()
            }
        }
        contentLayout.addView(orientationButton, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = (6 * density).toInt()
        })

        val saveButton = TextView(this).apply {
            text = "Save Layout"
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8 * density
                setColor(Color.parseColor("#7C4DFF"))
            }
            setPadding((10 * density).toInt(), (6 * density).toInt(), (10 * density).toInt(), (6 * density).toInt())
            setOnClickListener {
                val screenWidth = resources.displayMetrics.widthPixels.toFloat()
                val screenHeight = resources.displayMetrics.heightPixels.toFloat()
                bubbleViews.forEach { (id, _) ->
                    val p = bubbleParams[id]
                    if (p != null) {
                        gamePreferences.setBubbleCoords(currentGameId, id, p.x.toFloat() / screenWidth, p.y.toFloat() / screenHeight)
                    }
                }
                android.widget.Toast.makeText(this@FloatingCameraService, "Bubble layout saved!", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        contentLayout.addView(saveButton, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = (6 * density).toInt()
        })

        val minimizeButton = TextView(this).apply {
            text = "Minimize"
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 8 * density
                setColor(Color.DKGRAY)
            }
            setPadding((10 * density).toInt(), (6 * density).toInt(), (10 * density).toInt(), (6 * density).toInt())
            setOnClickListener {
                toggleMenuMinimize()
            }
        }
        contentLayout.addView(minimizeButton, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        menuContainer.addView(contentLayout)
        menuContentLayout = contentLayout

        val params = WindowManager.LayoutParams(
            (160 * density).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (200 * density).toInt()
            y = (100 * density).toInt()
        }

        // Draggable menu / handle
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        menuContainer.setOnTouchListener { _, event ->
            when (event.action) {
                AndroidMotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                AndroidMotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(menuContainer, params)
                    true
                }
                AndroidMotionEvent.ACTION_UP -> {
                    menuContainer.performClick()
                    true
                }
                else -> false
            }
        }

        // Tapping when minimized reopens the menu
        menuContainer.setOnClickListener {
            if (isMenuMinimized) {
                toggleMenuMinimize()
            }
        }

        try {
            windowManager.addView(menuContainer, params)
            menuView = menuContainer
            menuParams = params
        } catch (e: Exception) {
            android.util.Log.e("MotionPlayService", "Failed to add floating menu view", e)
        }
    }

    private fun refreshMenuLockStatus() {
        lockStatusTextView?.text = if (isBubblesLocked) "🔒 Locked" else "🔓 Unlocked"
    }

    private fun toggleMenuMinimize() {
        isMenuMinimized = !isMenuMinimized
        val density = resources.displayMetrics.density
        if (isMenuMinimized) {
            menuContentLayout?.visibility = android.view.View.GONE
            menuHandleTextView?.visibility = android.view.View.VISIBLE
            val p = menuParams ?: return
            p.width = (48 * density).toInt()
            p.height = (48 * density).toInt()
            windowManager.updateViewLayout(menuView, p)
            menuView?.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(240, 20, 24, 38))
                setStroke(3, Color.parseColor("#00E5FF"))
            }
        } else {
            menuHandleTextView?.visibility = android.view.View.GONE
            menuContentLayout?.visibility = android.view.View.VISIBLE
            val p = menuParams ?: return
            p.width = (160 * density).toInt()
            p.height = WindowManager.LayoutParams.WRAP_CONTENT
            windowManager.updateViewLayout(menuView, p)
            menuView?.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 16 * density
                setColor(Color.argb(230, 27, 30, 46))
                setStroke(2, Color.parseColor("#00E5FF"))
            }
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                val provider = cameraProviderFuture.get()
                cameraProvider = provider

                val displayRotation = when (manualOrientationOverride) {
                    true -> android.view.Surface.ROTATION_90
                    false -> android.view.Surface.ROTATION_0
                    null -> @Suppress("DEPRECATION") windowManager.defaultDisplay.rotation
                }

                val previewObj = Preview.Builder()
                    .setTargetRotation(displayRotation)
                    .build()
                previewObj.setSurfaceProvider(previewView?.surfaceProvider)
                preview = previewObj

                val imageAnalysisObj = ImageAnalysis.Builder()
                    .setTargetResolution(android.util.Size(640, 480))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setTargetRotation(displayRotation)
                    .build()

                imageAnalysisObj.setAnalyzer(executor) { imageProxy ->
                    try {
                        val result = motionController.processImage(imageProxy)
                        val controlState = result.controlState
                        val detectedMotion = result.motionEvent

                        if (controlState == MotionControlState.ACTIVE) {
                            // Update hysteresis neutral counts for all possible motion events
                            MotionEvent.entries.forEach { event ->
                                val active = (detectedMotion == event)
                                if (active) {
                                    motionNeutralCounts[event] = 0
                                } else {
                                    val currentNeutral = motionNeutralCounts[event] ?: 0
                                    if (currentNeutral < 3) {
                                        val nextNeutral = currentNeutral + 1
                                        motionNeutralCounts[event] = nextNeutral
                                        if (nextNeutral >= 3 && motionArmedStates[event] == false) {
                                            motionArmedStates[event] = true
                                            android.util.Log.d("MotionPlayService", "Movement returned to neutral: $event. Re-armed.")
                                        }
                                    }
                                }
                            }

                            if (detectedMotion != null) {
                                val isArmed = motionArmedStates[detectedMotion] == true
                                if (isArmed) {
                                    val touchAction = gamePreferences.getMapping(currentGameId, detectedMotion)
                                    if (touchAction != TouchAction.DISABLED) {
                                        // Disarm immediately (edge trigger)
                                        motionArmedStates[detectedMotion] = false
                                        android.util.Log.d("MotionPlayService", "MotionEvent detected: $detectedMotion. Transition started. Action dispatched: $touchAction.")

                                        val screenWidth = resources.displayMetrics.widthPixels.toFloat()
                                        val screenHeight = resources.displayMetrics.heightPixels.toFloat()

                                        when (touchAction) {
                                            TouchAction.SWIPE_UP -> MotionAccessibilityService.sendSwipe(com.motionplay.app.mapping.GestureCommand.SWIPE_UP)
                                            TouchAction.SWIPE_DOWN -> MotionAccessibilityService.sendSwipe(com.motionplay.app.mapping.GestureCommand.SWIPE_DOWN)
                                            TouchAction.SWIPE_LEFT -> MotionAccessibilityService.sendSwipe(com.motionplay.app.mapping.GestureCommand.SWIPE_LEFT)
                                            TouchAction.SWIPE_RIGHT -> MotionAccessibilityService.sendSwipe(com.motionplay.app.mapping.GestureCommand.SWIPE_RIGHT)
                                            TouchAction.TAP_BUBBLE_A -> {
                                                val coords = gamePreferences.getBubbleCoords(currentGameId, 'A')
                                                MotionAccessibilityService.sendTap(coords.first * screenWidth, coords.second * screenHeight)
                                                flashBubble('A')
                                            }
                                            TouchAction.TAP_BUBBLE_B -> {
                                                val coords = gamePreferences.getBubbleCoords(currentGameId, 'B')
                                                MotionAccessibilityService.sendTap(coords.first * screenWidth, coords.second * screenHeight)
                                                flashBubble('B')
                                            }
                                            TouchAction.TAP_BUBBLE_C -> {
                                                val coords = gamePreferences.getBubbleCoords(currentGameId, 'C')
                                                MotionAccessibilityService.sendTap(coords.first * screenWidth, coords.second * screenHeight)
                                                flashBubble('C')
                                            }
                                            TouchAction.TAP_BUBBLE_D -> {
                                                val coords = gamePreferences.getBubbleCoords(currentGameId, 'D')
                                                MotionAccessibilityService.sendTap(coords.first * screenWidth, coords.second * screenHeight)
                                                flashBubble('D')
                                            }
                                            TouchAction.HOLD_BUBBLE_A -> {
                                                val coords = gamePreferences.getBubbleCoords(currentGameId, 'A')
                                                MotionAccessibilityService.sendHold(coords.first * screenWidth, coords.second * screenHeight, 1000L)
                                                flashBubble('A')
                                            }
                                            TouchAction.HOLD_BUBBLE_B -> {
                                                val coords = gamePreferences.getBubbleCoords(currentGameId, 'B')
                                                MotionAccessibilityService.sendHold(coords.first * screenWidth, coords.second * screenHeight, 1000L)
                                                flashBubble('B')
                                            }
                                            TouchAction.HOLD_BUBBLE_C -> {
                                                val coords = gamePreferences.getBubbleCoords(currentGameId, 'C')
                                                MotionAccessibilityService.sendHold(coords.first * screenWidth, coords.second * screenHeight, 1000L)
                                                flashBubble('C')
                                            }
                                            TouchAction.HOLD_BUBBLE_D -> {
                                                val coords = gamePreferences.getBubbleCoords(currentGameId, 'D')
                                                MotionAccessibilityService.sendHold(coords.first * screenWidth, coords.second * screenHeight, 1000L)
                                                flashBubble('D')
                                            }
                                            TouchAction.DISABLED -> {}
                                        }

                                        val directionText = when (touchAction) {
                                            TouchAction.SWIPE_UP -> "↑"
                                            TouchAction.SWIPE_DOWN -> "↓"
                                            TouchAction.SWIPE_LEFT -> "←"
                                            TouchAction.SWIPE_RIGHT -> "→"
                                            TouchAction.TAP_BUBBLE_A -> "A"
                                            TouchAction.TAP_BUBBLE_B -> "B"
                                            TouchAction.TAP_BUBBLE_C -> "C"
                                            TouchAction.TAP_BUBBLE_D -> "D"
                                            TouchAction.HOLD_BUBBLE_A -> "HOLD A"
                                            TouchAction.HOLD_BUBBLE_B -> "HOLD B"
                                            TouchAction.HOLD_BUBBLE_C -> "HOLD C"
                                            TouchAction.HOLD_BUBBLE_D -> "HOLD D"
                                            TouchAction.DISABLED -> "•"
                                        }

                                        hudTextView?.post {
                                            hudTextView?.text = directionText
                                        }
                                    }
                                } else {
                                    android.util.Log.d("MotionPlayService", "Duplicate detection blocked: $detectedMotion is already disarmed (waiting for neutral).")
                                }
                            } else {
                                hudTextView?.post {
                                    hudTextView?.text = "ACTIVE"
                                }
                            }
                        } else {
                            // Reset armed states when paused
                            MotionEvent.entries.forEach { motionArmedStates[it] = true }
                            hudTextView?.post {
                                hudTextView?.text = "PAUSED"
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("MotionPlayService", "Analysis failed", e)
                    } finally {
                        imageProxy.close()
                    }
                }
                imageAnalysis = imageAnalysisObj

                provider.unbindAll()
                provider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    previewObj,
                    imageAnalysisObj
                )

                pendingGamePackage?.let { pkg ->
                    pendingGamePackage = null
                    val launchIntent = packageManager.getLaunchIntentForPackage(pkg)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (launchIntent != null) {
                        startActivity(launchIntent)
                    }
                }

            } catch (e: Exception) {
                android.util.Log.e("MotionPlayService", "Floating camera startup failed", e)
                stopSelf()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun flashBubble(id: Char) {
        val container = bubbleViews[id] ?: return
        container.post {
            try {
                (container.background as? GradientDrawable)?.setColor(Color.parseColor("#4CAF50"))
                container.postDelayed({
                    try {
                        (container.background as? GradientDrawable)?.setColor(Color.argb(200, 0, 229, 255))
                    } catch (_: Exception) {}
                }, 150L)
            } catch (_: Exception) {}
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "motionplay_camera",
                "MotionPlay Camera",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, "motionplay_camera")
            .setContentTitle("MotionPlay floating camera active")
            .setContentText("Playing with motion controls")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        try {
            displayListener?.let {
                val displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
                displayManager.unregisterDisplayListener(it)
            }
        } catch (e: Exception) {}
        displayListener = null

        try {
            cameraProvider?.unbindAll()
            removeExistingOverlayViews()

            if (::motionController.isInitialized) {
                motionController.close()
            }
            executor.shutdown()
        } catch (e: Exception) {
            android.util.Log.e("MotionPlayService", "Error in onDestroy cleanup", e)
        }
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        onDestroy()
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent): IBinder? {
        return null
    }
}

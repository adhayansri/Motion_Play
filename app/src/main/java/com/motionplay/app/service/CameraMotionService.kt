
package com.motionplay.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.IBinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.motionplay.app.R
import com.motionplay.app.accessibility.MotionAccessibilityService
import com.motionplay.app.mapping.GestureMapper
import com.motionplay.app.motion.MotionEvent
import com.motionplay.app.motion.MotionRecognizer
import com.motionplay.app.overlay.FloatingHudService
import com.motionplay.app.pose.PoseDetector
import java.util.concurrent.Executors

class CameraMotionService : LifecycleService() {

    private val executor = Executors.newSingleThreadExecutor()

    private lateinit var poseDetector: PoseDetector
    private val motionRecognizer = MotionRecognizer()
    private val gestureMapper = GestureMapper()

    private var cameraProvider: ProcessCameraProvider? = null
    private var cameraStarted = false
    private var pendingGamePackage: String? = null
    private var lastGestureTime = 0L

    override fun onCreate() {
        super.onCreate()

        poseDetector = PoseDetector(this)
        createNotificationChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        super.onStartCommand(intent, flags, startId)

        intent?.getStringExtra("game_package")?.let {
            pendingGamePackage = it
        }

        val notification = createNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                101,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            )
        } else {
            startForeground(101, notification)
        }

        startCamera()

        return START_STICKY
    }

    private fun startCamera() {
        if (cameraStarted) return
        cameraStarted = true

        val cameraProviderFuture =
            ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({

            try {
                val provider = cameraProviderFuture.get()
                cameraProvider = provider

                val imageAnalysis = ImageAnalysis.Builder()
                    .setTargetResolution(android.util.Size(640, 480))
                    .setBackpressureStrategy(
                        ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                    )
                    .setOutputImageFormat(
                        ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888
                    )
                    .build()

                imageAnalysis.setAnalyzer(executor) { imageProxy ->
                    var bitmap: Bitmap? = null
                    var croppedBitmap: Bitmap? = null
                    var rotatedBitmap: Bitmap? = null

                    try {
                        val plane = imageProxy.planes[0]
                        val buffer = plane.buffer

                        val pixelStride = plane.pixelStride
                        val rowStride = plane.rowStride
                        val paddedWidth = rowStride / pixelStride

                        bitmap = Bitmap.createBitmap(
                            paddedWidth,
                            imageProxy.height,
                            Bitmap.Config.ARGB_8888
                        )

                        buffer.rewind()
                        bitmap?.copyPixelsFromBuffer(buffer)

                        croppedBitmap = bitmap?.let {
                            Bitmap.createBitmap(
                                it,
                                0,
                                0,
                                imageProxy.width,
                                imageProxy.height
                            )
                        }

                        val rotation =
                            imageProxy.imageInfo.rotationDegrees

                        rotatedBitmap =
                            if (rotation != 0 && croppedBitmap != null) {
                                val matrix = Matrix().apply {
                                    postRotate(rotation.toFloat())
                                }

                                Bitmap.createBitmap(
                                    croppedBitmap,
                                    0,
                                    0,
                                    croppedBitmap.width,
                                    croppedBitmap.height,
                                    matrix,
                                    true
                                )
                            } else {
                                croppedBitmap
                            }

                        val targetBitmap = rotatedBitmap ?: croppedBitmap ?: bitmap
                        if (targetBitmap != null) {
                            val inferenceStart = System.nanoTime()

                            val result = poseDetector.detect(targetBitmap)

                            val inferenceTime =
                                (System.nanoTime() - inferenceStart) / 1_000_000

                            android.util.Log.d(
                                "MotionPerformance",
                                "Inference: ${inferenceTime}ms"
                            )

                            val landmarks =
                                result?.landmarks()?.firstOrNull().orEmpty()

                            val points = landmarks.map {
                                if (it.visibility().orElse(0f) > 0.5f) {
                                    androidx.compose.ui.geometry.Offset(
                                        it.x(),
                                        it.y()
                                    )
                                } else {
                                    null
                                }
                            }

                            val motionEvent =
                                motionRecognizer.recognize(points, landmarks)

                            val gestureCommand =
                                motionEvent?.let {
                                    gestureMapper.map(it)
                                }

                            if (gestureCommand != null) {
                                val now = System.currentTimeMillis()
                                if (now - lastGestureTime > 400L) {
                                    lastGestureTime = now

                                    MotionAccessibilityService.sendSwipe(
                                        gestureCommand
                                    )

                                    val direction = when (motionEvent) {
                                        MotionEvent.JUMP -> "UP"
                                        MotionEvent.CROUCH -> "DOWN"
                                        MotionEvent.MOVE_LEFT, MotionEvent.LEFT_HAND_RAISE -> "LEFT"
                                        MotionEvent.MOVE_RIGHT, MotionEvent.RIGHT_HAND_RAISE -> "RIGHT"
                                        MotionEvent.BOTH_HANDS_RAISE -> "UP"
                                        null -> null
                                    }

                                    direction?.let {
                                        val hudIntent = Intent(
                                            this,
                                            FloatingHudService::class.java
                                        ).putExtra("direction", it)

                                        startService(hudIntent)
                                    }
                                }
                            }
                        }

                    } catch (e: Exception) {
                        android.util.Log.e(
                            "MotionPlay",
                            "Pose detection failed",
                            e
                        )
                    } finally {
                        if (rotatedBitmap !== croppedBitmap && rotatedBitmap != null) {
                            rotatedBitmap.recycle()
                        }
                        if (croppedBitmap !== bitmap && croppedBitmap != null) {
                            croppedBitmap.recycle()
                        }
                        bitmap?.recycle()
                        imageProxy.close()
                    }
                }

                provider.unbindAll()

                provider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    imageAnalysis
                )

                pendingGamePackage?.let { pkg ->
                    pendingGamePackage = null
                    val launchIntent = packageManager.getLaunchIntentForPackage(pkg)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (launchIntent != null) {
                        startActivity(launchIntent)
                    } else {
                        android.util.Log.e("MotionPlay", "Could not launch package: $pkg")
                    }
                }

            } catch (e: Exception) {
                android.util.Log.e(
                    "MotionPlay",
                    "Camera startup failed",
                    e
                )
                cameraStarted = false
                stopSelf()
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "motionplay_camera",
                "MotionPlay Camera",
                NotificationManager.IMPORTANCE_LOW
            )

            val manager =
                getSystemService(NotificationManager::class.java)

            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(
            this,
            "motionplay_camera"
        )
            .setContentTitle("MotionPlay is active")
            .setContentText("Detecting your body movements")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        cameraProvider?.unbindAll()
        cameraStarted = false

        if (::poseDetector.isInitialized) {
            poseDetector.close()
        }

        executor.shutdown()

        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        cameraProvider?.unbindAll()
        cameraStarted = false

        if (::poseDetector.isInitialized) {
            poseDetector.close()
        }

        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }
}

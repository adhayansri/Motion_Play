package com.motionplay.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.motionplay.app.mapping.GestureCommand
import java.util.UUID

class MotionAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "MotionPlayService"

        @Volatile
        private var serviceInstance: MotionAccessibilityService? = null

        fun isConnected(): Boolean {
            return serviceInstance != null
        }

        fun sendSwipe(command: GestureCommand): Boolean {
            val gestureId = "SWIPE-${UUID.randomUUID().toString().take(6)}"
            return try {
                Log.d(TAG, "[$gestureId] Gesture dispatch request: SWIPE ($command)")
                serviceInstance?.performSwipe(command, gestureId) ?: run {
                    Log.w(TAG, "[$gestureId] Gesture dispatch failed: serviceInstance is null")
                    false
                }
            } catch (e: Exception) {
                Log.e(TAG, "[$gestureId] Exception during sendSwipe for $command", e)
                false
            }
        }

        fun sendTap(x: Float, y: Float): Boolean {
            val gestureId = "TAP-${UUID.randomUUID().toString().take(6)}"
            return try {
                Log.d(TAG, "[$gestureId] Gesture dispatch request: TAP at ($x, $y)")
                serviceInstance?.performTap(x, y, gestureId) ?: run {
                    Log.w(TAG, "[$gestureId] Gesture dispatch failed: serviceInstance is null")
                    false
                }
            } catch (e: Exception) {
                Log.e(TAG, "[$gestureId] Exception during sendTap at ($x, $y)", e)
                false
            }
        }

        fun sendHold(x: Float, y: Float, durationMs: Long): Boolean {
            val gestureId = "HOLD-${UUID.randomUUID().toString().take(6)}"
            return try {
                Log.d(TAG, "[$gestureId] Gesture dispatch request: HOLD at ($x, $y) for ${durationMs}ms")
                serviceInstance?.performHold(x, y, durationMs, gestureId) ?: run {
                    Log.w(TAG, "[$gestureId] Gesture dispatch failed: serviceInstance is null")
                    false
                }
            } catch (e: Exception) {
                Log.e(TAG, "[$gestureId] Exception during sendHold at ($x, $y)", e)
                false
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service creation: onCreate()")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        try {
            serviceInstance = this
            Log.d(TAG, "Service connection: onServiceConnected() established successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onServiceConnected()", e)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            // No screen-reading functionality needed.
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onAccessibilityEvent()", e)
        }
    }

    override fun onInterrupt() {
        try {
            serviceInstance = null
            Log.w(TAG, "Service interruption: onInterrupt()")
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onInterrupt()", e)
        }
    }

    override fun onDestroy() {
        try {
            if (serviceInstance === this) {
                serviceInstance = null
            }
            super.onDestroy()
            Log.d(TAG, "Service destruction: onDestroy()")
        } catch (e: Exception) {
            Log.e(TAG, "Exception in onDestroy()", e)
        }
    }

    fun performSwipe(command: GestureCommand, gestureId: String): Boolean {
        try {
            val metrics = resources?.displayMetrics ?: run {
                Log.e(TAG, "[$gestureId] DisplayMetrics unavailable during performSwipe")
                return false
            }
            val width = metrics.widthPixels.toFloat()
            val height = metrics.heightPixels.toFloat()

            if (width <= 0f || height <= 0f) {
                Log.e(TAG, "[$gestureId] Invalid screen dimensions: width=$width, height=$height")
                return false
            }

            val centerX = width / 2f
            val centerY = height / 2f
            val distance = width * 0.25f

            val startX: Float
            val startY: Float
            val endX: Float
            val endY: Float

            when (command) {
                GestureCommand.SWIPE_UP -> {
                    startX = centerX
                    startY = centerY + distance
                    endX = centerX
                    endY = centerY - distance
                }

                GestureCommand.SWIPE_DOWN -> {
                    startX = centerX
                    startY = centerY - distance
                    endX = centerX
                    endY = centerY + distance
                }

                GestureCommand.SWIPE_LEFT -> {
                    startX = centerX + distance
                    startY = centerY
                    endX = centerX - distance
                    endY = centerY
                }

                GestureCommand.SWIPE_RIGHT -> {
                    startX = centerX - distance
                    startY = centerY
                    endX = centerX + distance
                    endY = centerY
                }
            }

            val path = Path().apply {
                moveTo(startX, startY)
                lineTo(endX, endY)
            }

            val gesture = GestureDescription.Builder()
                .addStroke(
                    GestureDescription.StrokeDescription(
                        path,
                        0,
                        250
                    )
                )
                .build()

            Log.d(TAG, "[$gestureId] Dispatching swipe gesture via AccessibilityService API")
            return dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        super.onCompleted(gestureDescription)
                        Log.d(TAG, "[$gestureId] Gesture dispatch success: SWIPE ($command) completed")
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        super.onCancelled(gestureDescription)
                        Log.w(TAG, "[$gestureId] Gesture dispatch failure/cancellation: SWIPE ($command) cancelled")
                    }
                },
                null
            )
        } catch (e: Exception) {
            Log.e(TAG, "[$gestureId] Exception in performSwipe for $command", e)
            return false
        }
    }

    fun performTap(x: Float, y: Float, gestureId: String): Boolean {
        try {
            if (x < 0f || y < 0f) {
                Log.e(TAG, "[$gestureId] Invalid tap coordinates: x=$x, y=$y")
                return false
            }

            val path = Path().apply {
                moveTo(x, y)
                lineTo(x + 1f, y + 1f)
            }

            val gesture = GestureDescription.Builder()
                .addStroke(
                    GestureDescription.StrokeDescription(
                        path,
                        0,
                        60
                    )
                )
                .build()

            Log.d(TAG, "[$gestureId] Dispatching tap gesture at ($x, $y) via AccessibilityService API")
            return dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        super.onCompleted(gestureDescription)
                        Log.d(TAG, "[$gestureId] Gesture dispatch success: TAP at ($x, $y) completed")
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        super.onCancelled(gestureDescription)
                        Log.w(TAG, "[$gestureId] Gesture dispatch failure/cancellation: TAP at ($x, $y) cancelled")
                    }
                },
                null
            )
        } catch (e: Exception) {
            Log.e(TAG, "[$gestureId] Exception in performTap at ($x, $y)", e)
            return false
        }
    }

    fun performHold(x: Float, y: Float, durationMs: Long, gestureId: String): Boolean {
        try {
            if (x < 0f || y < 0f) {
                Log.e(TAG, "[$gestureId] Invalid hold coordinates: x=$x, y=$y")
                return false
            }

            val path = Path().apply {
                moveTo(x, y)
                lineTo(x + 1f, y + 1f)
            }

            val gesture = GestureDescription.Builder()
                .addStroke(
                    GestureDescription.StrokeDescription(
                        path,
                        0,
                        durationMs
                    )
                )
                .build()

            Log.d(TAG, "[$gestureId] Dispatching hold gesture at ($x, $y) for ${durationMs}ms via AccessibilityService API")
            return dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        super.onCompleted(gestureDescription)
                        Log.d(TAG, "[$gestureId] Gesture dispatch success: HOLD at ($x, $y) completed")
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        super.onCancelled(gestureDescription)
                        Log.w(TAG, "[$gestureId] Gesture dispatch failure/cancellation: HOLD at ($x, $y) cancelled")
                    }
                },
                null
            )
        } catch (e: Exception) {
            Log.e(TAG, "[$gestureId] Exception in performHold at ($x, $y)", e)
            return false
        }
    }
}

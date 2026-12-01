package com.motionplay.app.motion

import android.util.Log
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

class DirectionDetector {

    var debugInfo = "Waiting for body..."
        private set

    private var baselineX = 0f
    private var baselineWidth = 0f
    private var calibrated = false
    private var calibrationFrames = 0
    private var calibrationTotalX = 0f
    private var calibrationTotalWidth = 0f

    private var lastTriggeredDirection: String? = null
    private var neutralFrames = 0
    private var lastSwipeTime = 0L

    fun detect(points: List<Offset?>): String? {

        if (points.size < 25) return null

        val leftHip = points[23] ?: return null
        val rightHip = points[24] ?: return null
        val leftShoulder = points[11]
        val rightShoulder = points[12]

        val hipX = (leftHip.x + rightHip.x) / 2f
        val bodyWidth = if (leftShoulder != null && rightShoulder != null) {
            abs(rightShoulder.x - leftShoulder.x)
        } else {
            abs(rightHip.x - leftHip.x)
        }

        if (!calibrated) {
            calibrationTotalX += hipX
            calibrationTotalWidth += bodyWidth
            calibrationFrames++

            if (calibrationFrames >= 15) {
                baselineX = calibrationTotalX / calibrationFrames
                baselineWidth = calibrationTotalWidth / calibrationFrames
                calibrated = true
            }

            debugInfo = "Calibrating: $calibrationFrames/15"
            return null
        }

        // Prevent false triggers when moving towards or away from phone (Z-axis depth change)
        val widthChange = abs(bodyWidth - baselineWidth)
        if (widthChange > 0.08f) {
            debugInfo = "Moving forward/backward (Z-axis ignored)"
            return null
        }

        val movement = hipX - baselineX
        val now = System.currentTimeMillis()

        debugInfo = "Movement: ${"%.3f".format(movement)}"

        // Re-arm quickly upon returning near neutral
        if (abs(movement) < 0.025f) {
            neutralFrames++
            if (neutralFrames >= 1) {
                if (lastTriggeredDirection != null) {
                    Log.d("MotionGesture", "Direction re-armed (returned to neutral)")
                }
                lastTriggeredDirection = null
                neutralFrames = 0
            }
        } else {
            neutralFrames = 0
        }

        val rawDirection = when {
            movement < -0.032f -> "RIGHT"
            movement > 0.032f -> "LEFT"
            else -> null
        }

        // Quick response with 200ms cooldown for rapid movements
        if (rawDirection != null && rawDirection != lastTriggeredDirection && now - lastSwipeTime > 200L) {
            lastTriggeredDirection = rawDirection
            lastSwipeTime = now

            Log.d("MotionGesture", "Trigger Source: Body Movement ($rawDirection)")
            debugInfo += " | $rawDirection"
            return rawDirection
        }

        return null
    }

    fun reset() {
        baselineX = 0f
        baselineWidth = 0f
        calibrated = false
        calibrationFrames = 0
        calibrationTotalX = 0f
        calibrationTotalWidth = 0f
        lastTriggeredDirection = null
        neutralFrames = 0
        lastSwipeTime = 0L
    }
}

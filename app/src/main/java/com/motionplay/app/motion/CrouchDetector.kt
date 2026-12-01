package com.motionplay.app.motion

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

class CrouchDetector {

    var debugInfo = "Waiting for body..."
        private set

    private var baselineY = 0f
    private var calibrated = false
    private var calibrationFrames = 0
    private var calibrationTotal = 0f

    private var isCrouching = false
    private var standingFrames = 0

    fun detect(points: List<Offset?>): Boolean {

        if (points.size < 29) {
            debugInfo = "Not enough landmarks"
            return false
        }

        val leftHip = points[23] ?: return false
        val rightHip = points[24] ?: return false

        val hipY = (leftHip.y + rightHip.y) / 2f

        // Calibrate normal standing position (faster: 15 frames)
        if (!calibrated) {
            calibrationTotal += hipY
            calibrationFrames++

            if (calibrationFrames >= 15) {
                baselineY = calibrationTotal / calibrationFrames
                calibrated = true
            }

            debugInfo = "Calibrating: $calibrationFrames/15"
            return false
        }

        val movement = hipY - baselineY

        debugInfo = "Crouch movement: ${"%.3f".format(movement)}"

        // Detect crouching with quick sensitivity
        if (!isCrouching && movement > 0.035f) {
            isCrouching = true
            standingFrames = 0
            debugInfo += " | CROUCH DETECTED"
        }

        // Detect return to standing
        if (isCrouching) {

            if (abs(movement) < 0.025f) {
                standingFrames++
            } else {
                standingFrames = 0
            }

            if (standingFrames >= 1) {
                isCrouching = false
                standingFrames = 0
                baselineY = hipY
                debugInfo += " | READY"
            }
        }

        return isCrouching
    }

    fun reset() {
        baselineY = 0f
        calibrated = false
        calibrationFrames = 0
        calibrationTotal = 0f
        isCrouching = false
        standingFrames = 0
    }
}

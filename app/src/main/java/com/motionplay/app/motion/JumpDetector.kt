package com.motionplay.app.motion

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

class JumpDetector {

    var debugInfo = "Waiting for body..."
        private set

    private var baselineY = 0f
    private var calibrated = false
    private var calibrationFrames = 0
    private var calibrationTotal = 0f

    private var jumpLocked = false
    private var landingFrames = 0
    private var lastJumpTime = 0L

    fun detect(points: List<Offset?>): Boolean {

        if (points.size < 29) {
            debugInfo = "Not enough landmarks"
            return false
        }

        val leftHip = points[23] ?: return false
        val rightHip = points[24] ?: return false

        val hipY = (leftHip.y + rightHip.y) / 2f

        // Initial standing calibration (15 frames)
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

        val movement = baselineY - hipY
        val now = System.currentTimeMillis()

        debugInfo = "Jump movement: ${"%.3f".format(movement)}"

        // Wait for landing before detecting another jump
        if (jumpLocked) {

            if (abs(movement) < 0.025f) {
                landingFrames++
            } else {
                landingFrames = 0
            }

            if (landingFrames >= 1) {
                jumpLocked = false
                landingFrames = 0
                debugInfo += " | READY"
            }

            return false
        }

        // Detect upward hip movement with sensitive threshold and quick cooldown (200ms)
        if (movement > 0.032f &&
            now - lastJumpTime > 200L) {

            lastJumpTime = now
            jumpLocked = true
            landingFrames = 0

            debugInfo += " | JUMP DETECTED"

            return true
        }

        return false
    }

    fun reset() {
        baselineY = 0f
        calibrated = false
        calibrationFrames = 0
        calibrationTotal = 0f
        jumpLocked = false
        landingFrames = 0
        lastJumpTime = 0L
    }
}

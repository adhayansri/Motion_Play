package com.motionplay.app.motion

import androidx.compose.ui.geometry.Offset
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark

class MotionRecognizer {

    private val jumpDetector = JumpDetector()
    private val crouchDetector = CrouchDetector()
    private val directionDetector = DirectionDetector()
    private val handRaiseDetector = HandRaiseDetector()

    private var wasCrouching = false

    var debugInfo = "Waiting for movement..."
        private set

    fun recognize(points: List<Offset?>, rawLandmarks: List<NormalizedLandmark?>): MotionEvent? {

        // Check jump
        val jumped = jumpDetector.detect(points)

        // Check crouch
        val crouched = crouchDetector.detect(points)

        // Check hand-raise gestures
        val handRaiseEvent = handRaiseDetector.detect(rawLandmarks)

        // Check body movement left/right
        val direction = directionDetector.detect(points)

        // Jump event
        if (jumped) {
            debugInfo = "JUMP"
            return MotionEvent.JUMP
        }

        // Crouch event only when entering crouch
        if (crouched && !wasCrouching) {
            wasCrouching = true
            debugInfo = "CROUCH"
            return MotionEvent.CROUCH
        }

        if (!crouched) {
            wasCrouching = false
        }

        // Hand raise event (Left, Right, or Both)
        if (handRaiseEvent != null) {
            debugInfo = handRaiseEvent.name
            return handRaiseEvent
        }

        // Body movement direction event
        when (direction) {
            "LEFT" -> {
                debugInfo = "MOVE LEFT"
                return MotionEvent.MOVE_LEFT
            }

            "RIGHT" -> {
                debugInfo = "MOVE RIGHT"
                return MotionEvent.MOVE_RIGHT
            }
        }

        debugInfo = "No movement"
        return null
    }

    fun reset() {
        jumpDetector.reset()
        crouchDetector.reset()
        directionDetector.reset()
        handRaiseDetector.reset()
        wasCrouching = false
        debugInfo = "Reset"
    }
}

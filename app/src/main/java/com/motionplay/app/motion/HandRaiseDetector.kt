package com.motionplay.app.motion

import android.util.Log
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark

class HandRaiseDetector {

    private var leftTriggered = false
    private var rightTriggered = false
    private var bothTriggered = false

    fun detect(landmarks: List<NormalizedLandmark?>): MotionEvent? {
        if (landmarks.size < 17) return null

        val leftShoulder = landmarks[11] ?: return null
        val rightShoulder = landmarks[12] ?: return null
        val leftWrist = landmarks[15] ?: return null
        val rightWrist = landmarks[16] ?: return null

        val lVis = leftWrist.visibility().orElse(0f)
        val rVis = rightWrist.visibility().orElse(0f)
        val sVis1 = leftShoulder.visibility().orElse(0f)
        val sVis2 = rightShoulder.visibility().orElse(0f)

        if (lVis < 0.45f || rVis < 0.45f || sVis1 < 0.45f || sVis2 < 0.45f) return null

        val lShoulderY = leftShoulder.y()
        val rShoulderY = rightShoulder.y()
        val lWristY = leftWrist.y()
        val rWristY = rightWrist.y()

        val margin = 0.025f
        val leftRaised = lWristY < (lShoulderY - margin)
        val rightRaised = rWristY < (rShoulderY - margin)
        val bothRaised = leftRaised && rightRaised

        // Both hands raise
        if (bothRaised) {
            if (!bothTriggered) {
                bothTriggered = true
                Log.d("MotionGesture", "Trigger Source: Both Hands Raise -> BOTH_HANDS_RAISE")
                return MotionEvent.BOTH_HANDS_RAISE
            }
            return null
        } else {
            bothTriggered = false
        }

        // Left hand raise alone
        if (leftRaised) {
            if (!leftTriggered) {
                leftTriggered = true
                Log.d("MotionGesture", "Trigger Source: Left Hand Raise -> LEFT_HAND_RAISE")
                return MotionEvent.LEFT_HAND_RAISE
            }
        } else {
            leftTriggered = false
        }

        // Right hand raise alone
        if (rightRaised) {
            if (!rightTriggered) {
                rightTriggered = true
                Log.d("MotionGesture", "Trigger Source: Right Hand Raise -> RIGHT_HAND_RAISE")
                return MotionEvent.RIGHT_HAND_RAISE
            }
        } else {
            rightTriggered = false
        }

        return null
    }

    fun reset() {
        leftTriggered = false
        rightTriggered = false
        bothTriggered = false
    }
}

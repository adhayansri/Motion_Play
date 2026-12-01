package com.motionplay.app.motion

import android.util.Log
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark

enum class MotionControlState {
    PAUSED,
    ACTIVE
}

class MotionToggleDetector(
    private val raiseMargin: Float = 0.03f, // Wrists above shoulders by 3% of image height
    private val lowerMargin: Float = 0.01f, // Hysteresis margin for lowering
    private val requiredFrames: Int = 2     // 2 consecutive frames for quick, reliable toggle
) {

    var controlState = MotionControlState.PAUSED
        private set

    private var waitingForLower = false
    private var raiseCandidateFrames = 0
    private var lowerCandidateFrames = 0
    private var lastToggleTime = 0L

    fun update(landmarks: List<NormalizedLandmark?>): MotionControlState {
        if (landmarks.size < 17) {
            Log.d("MotionToggle", "Landmarks size insufficient: ${landmarks.size}")
            return controlState
        }

        val leftShoulder = landmarks[11]
        val rightShoulder = landmarks[12]
        val leftWrist = landmarks[15]
        val rightWrist = landmarks[16]

        val lVis = leftWrist?.visibility()?.orElse(0f) ?: 0f
        val rVis = rightWrist?.visibility()?.orElse(0f) ?: 0f
        val sVis1 = leftShoulder?.visibility()?.orElse(0f) ?: 0f
        val sVis2 = rightShoulder?.visibility()?.orElse(0f) ?: 0f

        if (lVis < 0.5f || rVis < 0.5f || sVis1 < 0.5f || sVis2 < 0.5f) {
            Log.d("MotionToggle", "Low visibility: lVis=$lVis, rVis=$rVis, s1=$sVis1, s2=$sVis2")
            return controlState
        }

        val lShoulderY = leftShoulder!!.y()
        val rShoulderY = rightShoulder!!.y()
        val lWristY = leftWrist!!.y()
        val rWristY = rightWrist!!.y()

        // Wrists above shoulders (Y decreases upwards)
        val leftRaised = lWristY < (lShoulderY - raiseMargin)
        val rightRaised = rWristY < (rShoulderY - raiseMargin)
        val isHandsRaised = leftRaised && rightRaised

        val leftLowered = lWristY > (lShoulderY - lowerMargin)
        val rightLowered = rWristY > (rShoulderY - lowerMargin)
        val isHandsLowered = leftLowered || rightLowered

        val now = System.currentTimeMillis()

        Log.d("MotionToggle", "State: $controlState | lWristY=$lWristY, lShoulderY=$lShoulderY | rWristY=$rWristY, rShoulderY=$rShoulderY | raised=$isHandsRaised | waitingForLower=$waitingForLower")

        if (waitingForLower) {
            if (isHandsLowered) {
                lowerCandidateFrames++
                if (lowerCandidateFrames >= 2) {
                    waitingForLower = false
                    lowerCandidateFrames = 0
                    Log.d("MotionToggle", "Toggle re-armed (hands lowered)")
                }
            } else {
                lowerCandidateFrames = 0
            }
        } else {
            if (isHandsRaised) {
                raiseCandidateFrames++
                Log.d("MotionToggle", "Raise candidate frame: $raiseCandidateFrames/$requiredFrames")
                if (raiseCandidateFrames >= requiredFrames && now - lastToggleTime > 1000L) {
                    lastToggleTime = now
                    waitingForLower = true
                    raiseCandidateFrames = 0
                    controlState = if (controlState == MotionControlState.PAUSED) {
                        MotionControlState.ACTIVE
                    } else {
                        MotionControlState.PAUSED
                    }
                    Log.d("MotionToggle", "TOGGLE ACCEPTED -> State: $controlState")
                }
            } else {
                raiseCandidateFrames = 0
            }
        }

        return controlState
    }

    fun reset() {
        controlState = MotionControlState.PAUSED
        waitingForLower = false
        raiseCandidateFrames = 0
        lowerCandidateFrames = 0
        lastToggleTime = 0L
        Log.d("MotionToggle", "Detector reset to PAUSED")
    }
}

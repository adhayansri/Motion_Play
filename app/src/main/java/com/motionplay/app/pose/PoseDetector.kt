package com.motionplay.app.pose

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import java.util.concurrent.atomic.AtomicBoolean

class PoseDetector(context: Context) {

    private val landmarker: PoseLandmarker
    private val isClosed = AtomicBoolean(false)

    init {
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath("pose_landmarker_lite.task")
            .build()

        val options = PoseLandmarker.PoseLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.IMAGE)
            .setNumPoses(1)
            .build()

        landmarker = PoseLandmarker.createFromOptions(
            context,
            options
        )
    }

    fun detect(bitmap: Bitmap): PoseLandmarkerResult? {
        if (isClosed.get()) return null
        return try {
            val mpImage = BitmapImageBuilder(bitmap).build()
            if (isClosed.get()) return null
            landmarker.detect(mpImage)
        } catch (e: Exception) {
            if (isClosed.get()) null else throw e
        }
    }

    fun close() {
        if (isClosed.compareAndSet(false, true)) {
            try {
                landmarker.close()
            } catch (e: Exception) {
                android.util.Log.e("PoseDetector", "Error closing landmarker", e)
            }
        }
    }
}

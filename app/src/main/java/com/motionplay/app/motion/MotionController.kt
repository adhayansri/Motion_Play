package com.motionplay.app.motion

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy
import com.motionplay.app.pose.PoseDetector

class MotionController(context: Context) {

    val poseDetector = PoseDetector(context)
    val motionRecognizer = MotionRecognizer()
    val toggleDetector = MotionToggleDetector()

    data class AnalysisResult(
        val controlState: MotionControlState,
        val motionEvent: MotionEvent?,
        val points: List<androidx.compose.ui.geometry.Offset?>,
        val inferenceTimeMs: Long
    )

    fun processImage(imageProxy: ImageProxy): AnalysisResult {
        var bitmap: Bitmap? = null
        var croppedBitmap: Bitmap? = null
        var rotatedBitmap: Bitmap? = null

        try {
            val plane = imageProxy.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val paddedWidth = rowStride / pixelStride

            bitmap = Bitmap.createBitmap(paddedWidth, imageProxy.height, Bitmap.Config.ARGB_8888)
            buffer.rewind()
            bitmap.copyPixelsFromBuffer(buffer)

            croppedBitmap = Bitmap.createBitmap(bitmap, 0, 0, imageProxy.width, imageProxy.height)

            // CameraX automatically calculates imageProxy.imageInfo.rotationDegrees correctly
            val rotationDegrees = imageProxy.imageInfo.rotationDegrees

            rotatedBitmap = if (rotationDegrees != 0) {
                val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                Bitmap.createBitmap(croppedBitmap, 0, 0, croppedBitmap.width, croppedBitmap.height, matrix, true)
            } else {
                croppedBitmap
            }

            val targetBitmap = rotatedBitmap ?: croppedBitmap ?: bitmap

            val startTime = System.nanoTime()
            val result = poseDetector.detect(targetBitmap) ?: return AnalysisResult(
                controlState = MotionControlState.PAUSED,
                motionEvent = null,
                points = emptyList(),
                inferenceTimeMs = 0L
            )
            val inferenceTime = (System.nanoTime() - startTime) / 1_000_000

            val landmarks = result.landmarks().firstOrNull().orEmpty()
            val rawLandmarks = result.landmarks().firstOrNull().orEmpty()

            val points = landmarks.map {
                if (it.visibility().orElse(0f) > 0.5f) {
                    androidx.compose.ui.geometry.Offset(it.x(), it.y())
                } else {
                    null
                }
            }

            val controlState = toggleDetector.update(rawLandmarks)

            val motionEvent = if (controlState == MotionControlState.ACTIVE) {
                motionRecognizer.recognize(points, rawLandmarks)
            } else {
                null
            }

            return AnalysisResult(controlState, motionEvent, points, inferenceTime)

        } finally {
            if (rotatedBitmap !== croppedBitmap && rotatedBitmap != null) {
                rotatedBitmap.recycle()
            }
            if (croppedBitmap !== bitmap && croppedBitmap != null) {
                croppedBitmap.recycle()
            }
            bitmap?.recycle()
        }
    }

    fun reset() {
        motionRecognizer.reset()
        toggleDetector.reset()
    }

    fun close() {
        poseDetector.close()
    }
}

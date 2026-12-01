package com.motionplay.app.camera

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.motionplay.app.motion.MotionController
import com.motionplay.app.motion.MotionControlState
import java.util.concurrent.Executors
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

@Composable
fun CameraPreviewScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var landmarkCount by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Waiting for camera...") }
    var controlStateText by remember { mutableStateOf("PAUSED (Raise both hands to activate)") }
    var inferenceFps by remember { mutableLongStateOf(0L) }

    // Manual preview orientation mode: "Auto", "Landscape", "Portrait"
    var previewOrientationMode by remember { mutableStateOf("Auto") }

    val motionController = remember {
        MotionController(context)
    }

    var detectedMotion by remember {
        mutableStateOf("Waiting for movement...")
    }
    var posePoints by remember {
        mutableStateOf<List<Offset?>>(emptyList())
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            hasPermission = granted
        }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Text(
            text = "MotionPlay Calibration Preview",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(12.dp)
        )

        if (hasPermission) {

            // Orientation switch buttons for testing
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Mode:", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                listOf("Auto", "Landscape", "Portrait").forEach { mode ->
                    Button(
                        onClick = { previewOrientationMode = mode },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (previewOrientationMode == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (previewOrientationMode == mode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(mode, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }

            val previewView = remember {
                PreviewView(context).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode =
                        PreviewView.ImplementationMode.COMPATIBLE
                }
            }

            val cameraProviderFuture = remember {
                ProcessCameraProvider.getInstance(context)
            }

            // Re-bind camera when previewOrientationMode changes
            DisposableEffect(previewView, lifecycleOwner, previewOrientationMode) {

                val executor = Executors.newSingleThreadExecutor()
                var cameraProvider: ProcessCameraProvider? = null

                cameraProviderFuture.addListener({
                    try {
                        val provider = cameraProviderFuture.get()
                        cameraProvider = provider

                        val displayRotation = try {
                            when (previewOrientationMode) {
                                "Landscape" -> android.view.Surface.ROTATION_90
                                "Portrait" -> android.view.Surface.ROTATION_0
                                else -> @Suppress("DEPRECATION") (context.getSystemService(android.content.Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.rotation
                            }
                        } catch (_: Exception) {
                            android.view.Surface.ROTATION_0
                        }

                        val preview = Preview.Builder()
                            .setTargetRotation(displayRotation)
                            .build()
                        preview.setSurfaceProvider(previewView.surfaceProvider)

                        val imageAnalysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(
                                ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                            )
                            .setOutputImageFormat(
                                ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888
                            )
                            .setTargetRotation(displayRotation)
                            .build()

                        imageAnalysis.setAnalyzer(executor) { imageProxy ->
                            try {
                                val result = motionController.processImage(imageProxy)
                                val count = result.points.count { it != null }

                                ContextCompat.getMainExecutor(context).execute {
                                    posePoints = result.points
                                    landmarkCount = count
                                    inferenceFps = result.inferenceTimeMs

                                    controlStateText = if (result.controlState == MotionControlState.ACTIVE) {
                                        "ACTIVE (Motion controls enabled)"
                                    } else {
                                        "PAUSED (Raise both hands above shoulders to activate)"
                                    }

                                    if (result.controlState == MotionControlState.ACTIVE) {
                                        if (result.motionEvent != null) {
                                            detectedMotion = "${result.motionEvent.name} DETECTED"
                                            status = "${result.motionEvent.name} (Test Mode - No Swipe Sent)"
                                        } else {
                                            detectedMotion = "No movement"
                                            status = "Active - waiting for gesture"
                                        }
                                    } else {
                                        detectedMotion = "Controls Paused"
                                        status = "Raise both hands above shoulders to activate"
                                    }
                                }
                            } catch (e: Exception) {
                                ContextCompat.getMainExecutor(context).execute {
                                    status = "Detection error: ${e.message}"
                                }
                            } finally {
                                imageProxy.close()
                            }
                        }

                        try {
                            provider.unbindAll()

                            provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_FRONT_CAMERA,
                                preview,
                                imageAnalysis
                            )

                        } catch (e: Exception) {
                            android.util.Log.e("CameraPreview", "Failed to bind camera", e)
                            status = "Camera error: ${e.message}"
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("CameraPreview", "Camera provider error", e)
                        status = "Provider error: ${e.message}"
                    }

                }, ContextCompat.getMainExecutor(context))

                onDispose {
                    try {
                        cameraProvider?.unbindAll()
                    } catch (_: Exception) {}
                    executor.shutdown()
                    motionController.close()
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {

                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )

                Canvas(
                    modifier = Modifier.fillMaxSize()
                ) {

                    val connections = listOf(
                        11 to 12,
                        11 to 13, 13 to 15,
                        12 to 14, 14 to 16,
                        11 to 23, 12 to 24,
                        23 to 24,
                        23 to 25, 25 to 27,
                        24 to 26, 26 to 28
                    )

                    connections.forEach { (start, end) ->

                        val first = posePoints.getOrNull(start)
                        val second = posePoints.getOrNull(end)

                        if (first != null && second != null) {
                            drawLine(
                                color = Color.Green,
                                start = Offset(
                                    (1f - first.x) * size.width,
                                    first.y * size.height
                                ),
                                end = Offset(
                                    (1f - second.x) * size.width,
                                    second.y * size.height
                                ),
                                strokeWidth = 5f
                            )
                        }
                    }

                    posePoints.forEach { point ->

                        if (point != null) {
                            drawCircle(
                                color = Color.Red,
                                radius = 7f,
                                center = Offset(
                                    (1f - point.x) * size.width,
                                    point.y * size.height
                                )
                            )
                        }
                    }
                }
            }

            Text(
                text = controlStateText,
                modifier = Modifier.padding(8.dp),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = if (controlStateText.startsWith("ACTIVE")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Text(
                text = status,
                modifier = Modifier.padding(4.dp),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Text(
                text = "Inference: ${inferenceFps}ms | Landmarks: $landmarkCount",
                modifier = Modifier.padding(bottom = 8.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "Last: $detectedMotion",
                modifier = Modifier.padding(bottom = 16.dp),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

        } else {

            Text("Camera permission is required.")

            Button(
                onClick = {
                    permissionLauncher.launch(Manifest.permission.CAMERA)
                }
            ) {
                Text("Grant Camera Permission")
            }
        }
    }
}

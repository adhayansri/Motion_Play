package com.motionplay.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat

import com.motionplay.app.accessibility.MotionAccessibilityService
import com.motionplay.app.camera.CameraPreviewScreen
import com.motionplay.app.launcher.AddGameScreen
import com.motionplay.app.launcher.GameConfigScreen
import com.motionplay.app.launcher.GameListScreen
import com.motionplay.app.launcher.InstalledGame
import com.motionplay.app.launcher.GameRepository
import com.motionplay.app.overlay.FloatingHudService
import com.motionplay.app.service.FloatingCameraService
import com.motionplay.app.ui.theme.MotionPlayTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MotionPlayTheme {
                var showCamera by remember { mutableStateOf(false) }
                var configuringGame by remember { mutableStateOf<InstalledGame?>(null) }
                var isAddingGame by remember { mutableStateOf(false) }

                val gameRepository = remember { GameRepository(this) }
                var refreshTrigger by remember { mutableStateOf(0) }

                when {
                    configuringGame != null -> {
                        GameConfigScreen(
                            installedGame = configuringGame!!,
                            onBack = { configuringGame = null }
                        )
                    }
                    isAddingGame -> {
                        AddGameScreen(
                            onGameAdded = {
                                isAddingGame = false
                                refreshTrigger++
                            },
                            onBack = { isAddingGame = false }
                        )
                    }
                    showCamera -> {
                        CameraPreviewScreen()
                    }
                    else -> {
                        key(refreshTrigger) {
                            GameListScreen(
                                onGameSelected = { game ->
                                    val cameraGranted =
                                        ContextCompat.checkSelfPermission(
                                            this,
                                            Manifest.permission.CAMERA
                                        ) == PackageManager.PERMISSION_GRANTED

                                    if (!cameraGranted) {
                                        Toast.makeText(
                                            this,
                                            "Camera permission is required",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    } else if (!Settings.canDrawOverlays(this)) {
                                        val intent = Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:$packageName")
                                        )
                                        startActivity(intent)
                                    } else if (!MotionAccessibilityService.isConnected()) {
                                        Toast.makeText(
                                            this,
                                            "Please enable 'MotionPlay Controller' Accessibility Service",
                                            Toast.LENGTH_LONG
                                        ).show()
                                        val intent = Intent(
                                            Settings.ACTION_ACCESSIBILITY_SETTINGS
                                        )
                                        startActivity(intent)
                                    } else {
                                        try {
                                            val serviceIntent = Intent(this, FloatingCameraService::class.java).apply {
                                                putExtra("game_package", game.packageName)
                                                putExtra("game_id", game.gameId)
                                            }
                                            ContextCompat.startForegroundService(
                                                this,
                                                serviceIntent
                                            )
                                        } catch (e: Exception) {
                                            Toast.makeText(
                                                this,
                                                "MotionPlay error: ${e.message}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                },
                                onConfigureGame = { game ->
                                    configuringGame = game
                                },
                                onAddGame = {
                                    isAddingGame = true
                                },
                                onRemoveGame = { gameId ->
                                    gameRepository.removeGame(gameId)
                                    refreshTrigger++
                                },
                                onOpenCamera = {
                                    showCamera = true
                                },
                                onTestHud = {
                                    if (Settings.canDrawOverlays(this)) {
                                        startService(
                                            Intent(this, FloatingHudService::class.java)
                                        )
                                    } else {
                                        val intent = Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:$packageName")
                                        )
                                        startActivity(intent)
                                    }
                                },
                                onStopHud = {
                                    stopService(
                                        Intent(this, FloatingHudService::class.java)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

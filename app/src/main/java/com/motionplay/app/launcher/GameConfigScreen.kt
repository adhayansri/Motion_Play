package com.motionplay.app.launcher

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.motionplay.app.mapping.GamePreferences
import com.motionplay.app.mapping.TouchAction
import com.motionplay.app.motion.MotionEvent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameConfigScreen(
    installedGame: InstalledGame,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val gamePreferences = remember { GamePreferences(context) }

    var bubbleCount by remember { mutableStateOf(gamePreferences.getBubbleCount(installedGame.gameId)) }

    val movements = listOf(
        MotionEvent.MOVE_LEFT to "Move Left (Sideways lean)",
        MotionEvent.MOVE_RIGHT to "Move Right (Sideways lean)",
        MotionEvent.JUMP to "Jump (Upward hip movement)",
        MotionEvent.CROUCH to "Crouch / Roll (Downward hip movement)",
        MotionEvent.LEFT_HAND_RAISE to "Left Hand Raise",
        MotionEvent.RIGHT_HAND_RAISE to "Right Hand Raise",
        MotionEvent.BOTH_HANDS_RAISE to "Both Hands Raise"
    )

    val baseActions = listOf(
        TouchAction.SWIPE_UP,
        TouchAction.SWIPE_DOWN,
        TouchAction.SWIPE_LEFT,
        TouchAction.SWIPE_RIGHT
    )

    val availableActions = remember(bubbleCount) {
        val bubbleActions = listOfNotNull(
            if (bubbleCount >= 1) TouchAction.TAP_BUBBLE_A else null,
            if (bubbleCount >= 1) TouchAction.HOLD_BUBBLE_A else null,
            if (bubbleCount >= 2) TouchAction.TAP_BUBBLE_B else null,
            if (bubbleCount >= 2) TouchAction.HOLD_BUBBLE_B else null,
            if (bubbleCount >= 3) TouchAction.TAP_BUBBLE_C else null,
            if (bubbleCount >= 3) TouchAction.HOLD_BUBBLE_C else null,
            if (bubbleCount >= 4) TouchAction.TAP_BUBBLE_D else null,
            if (bubbleCount >= 4) TouchAction.HOLD_BUBBLE_D else null
        )
        baseActions + bubbleActions + TouchAction.DISABLED
    }

    val currentMappings = remember {
        mutableStateMapOf<MotionEvent, TouchAction>().apply {
            movements.forEach { (event, _) ->
                this[event] = gamePreferences.getMapping(installedGame.gameId, event)
            }
        }
    }

    var showResetDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Configure: ${installedGame.gameName}") },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Text("Back", color = MaterialTheme.colorScheme.primary)
                    }
                },
                actions = {
                    TextButton(onClick = { showResetDialog = true }) {
                        Text("Reset", color = MaterialTheme.colorScheme.error)
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Bubble Count Section
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "Floating Tap Bubbles Count",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Choose how many draggable tap bubbles (1 to 4) appear during gameplay.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (i in 1..4) {
                                val selected = bubbleCount == i
                                Button(
                                    onClick = {
                                        bubbleCount = i
                                        gamePreferences.setBubbleCount(installedGame.gameId, i)
                                        movements.forEach { (event, _) ->
                                            val current = currentMappings[event]
                                            if (current == TouchAction.TAP_BUBBLE_C && i < 3) {
                                                currentMappings[event] = TouchAction.DISABLED
                                                gamePreferences.setMapping(installedGame.gameId, event, TouchAction.DISABLED)
                                            }
                                            if (current == TouchAction.TAP_BUBBLE_D && i < 4) {
                                                currentMappings[event] = TouchAction.DISABLED
                                                gamePreferences.setMapping(installedGame.gameId, event, TouchAction.DISABLED)
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Text("$i")
                                }
                            }
                        }
                    }
                }
            }

            // Movement to Action Mappings
            item {
                Text(
                    text = "Motion-to-Touch Mappings",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            items(movements.size) { index ->
                val (event, description) = movements[index]
                val selectedAction = currentMappings[event] ?: TouchAction.DISABLED
                var expanded by remember { mutableStateOf(false) }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "Physical: ${event.name.replace("_", " ")}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { expanded = !expanded }
                        ) {
                            OutlinedTextField(
                                value = selectedAction.name.replace("_", " "),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Assigned Touch Action") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                            )

                            ExposedDropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false }
                            ) {
                                availableActions.forEach { action ->
                                    DropdownMenuItem(
                                        text = { Text(action.name.replace("_", " ")) },
                                        onClick = {
                                            currentMappings[event] = action
                                            gamePreferences.setMapping(installedGame.gameId, event, action)
                                            expanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onBack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = "Save & Apply",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset to Default") },
            text = { Text("Restore default mappings and bubble count for ${installedGame.gameName}?") },
            confirmButton = {
                TextButton(onClick = {
                    gamePreferences.resetToDefaults(installedGame.gameId)
                    bubbleCount = gamePreferences.getBubbleCount(installedGame.gameId)
                    movements.forEach { (event, _) ->
                        currentMappings[event] = gamePreferences.getMapping(installedGame.gameId, event)
                    }
                    showResetDialog = false
                }) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

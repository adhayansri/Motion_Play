package com.motionplay.app.mapping

import android.content.Context
import com.motionplay.app.motion.MotionEvent

class GamePreferences(context: Context) {
    private val prefs = context.getSharedPreferences("motionplay_universal_mappings", Context.MODE_PRIVATE)

    companion object {
        val defaultMappings = mapOf(
            MotionEvent.JUMP to TouchAction.SWIPE_UP,
            MotionEvent.CROUCH to TouchAction.SWIPE_DOWN,
            MotionEvent.MOVE_LEFT to TouchAction.SWIPE_LEFT,
            MotionEvent.MOVE_RIGHT to TouchAction.SWIPE_RIGHT,
            MotionEvent.LEFT_HAND_RAISE to TouchAction.DISABLED,
            MotionEvent.RIGHT_HAND_RAISE to TouchAction.DISABLED,
            MotionEvent.BOTH_HANDS_RAISE to TouchAction.DISABLED
        )

        // Default normalized coordinates (x, y) for bubbles A, B, C, D
        val defaultCoords = mapOf(
            'A' to Pair(0.2f, 0.7f),
            'B' to Pair(0.8f, 0.7f),
            'C' to Pair(0.2f, 0.4f),
            'D' to Pair(0.8f, 0.4f)
        )
    }

    fun getMapping(gameId: String, motionEvent: MotionEvent): TouchAction {
        val defaultAction = defaultMappings[motionEvent] ?: TouchAction.DISABLED
        val actionName = prefs.getString("${gameId}_action_${motionEvent.name}", defaultAction.name)
        return try {
            TouchAction.valueOf(actionName ?: defaultAction.name)
        } catch (e: Exception) {
            defaultAction
        }
    }

    fun setMapping(gameId: String, motionEvent: MotionEvent, action: TouchAction) {
        prefs.edit().putString("${gameId}_action_${motionEvent.name}", action.name).apply()
    }

    fun getBubbleCount(gameId: String): Int {
        return prefs.getInt("${gameId}_bubble_count", 2)
    }

    fun setBubbleCount(gameId: String, count: Int) {
        prefs.edit().putInt("${gameId}_bubble_count", count.coerceIn(1, 4)).apply()
    }

    fun getBubbleCoords(gameId: String, bubbleId: Char): Pair<Float, Float> {
        val defaultPair = defaultCoords[bubbleId] ?: Pair(0.5f, 0.5f)
        val x = prefs.getFloat("${gameId}_bubble_${bubbleId}_x", defaultPair.first)
        val y = prefs.getFloat("${gameId}_bubble_${bubbleId}_y", defaultPair.second)
        return Pair(x, y)
    }

    fun setBubbleCoords(gameId: String, bubbleId: Char, x: Float, y: Float) {
        prefs.edit()
            .putFloat("${gameId}_bubble_${bubbleId}_x", x)
            .putFloat("${gameId}_bubble_${bubbleId}_y", y)
            .apply()
    }

    fun isBubbleLocked(gameId: String): Boolean {
        return prefs.getBoolean("${gameId}_bubbles_locked", false)
    }

    fun setBubbleLocked(gameId: String, locked: Boolean) {
        prefs.edit().putBoolean("${gameId}_bubbles_locked", locked).apply()
    }

    fun resetToDefaults(gameId: String) {
        val editor = prefs.edit()
        defaultMappings.forEach { (event, defaultAction) ->
            editor.putString("${gameId}_action_${event.name}", defaultAction.name)
        }
        editor.putInt("${gameId}_bubble_count", 2)
        defaultCoords.forEach { (id, pair) ->
            editor.putFloat("${gameId}_bubble_${id}_x", pair.first)
            editor.putFloat("${gameId}_bubble_${id}_y", pair.second)
        }
        editor.putBoolean("${gameId}_bubbles_locked", false)
        editor.apply()
    }

    fun clearGame(gameId: String) {
        val editor = prefs.edit()
        MotionEvent.entries.forEach { event ->
            editor.remove("${gameId}_action_${event.name}")
        }
        editor.remove("${gameId}_bubble_count")
        defaultCoords.forEach { (id, _) ->
            editor.remove("${gameId}_bubble_${id}_x")
            editor.remove("${gameId}_bubble_${id}_y")
        }
        editor.remove("${gameId}_bubbles_locked")
        editor.apply()
    }
}

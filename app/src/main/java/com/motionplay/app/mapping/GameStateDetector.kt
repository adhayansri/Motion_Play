package com.motionplay.app.mapping

import android.graphics.Bitmap

interface GameStateDetector {
    /**
     * Analyzes the current game frame or context to determine the state
     * (e.g., PLAYING, MENU, PAUSED, GAME_OVER, UNKNOWN).
     */
    fun detectState(frame: Bitmap?): GameState
}

class DefaultGameStateDetector : GameStateDetector {
    override fun detectState(frame: Bitmap?): GameState {
        // Safe default: return UNKNOWN when state cannot be confidently determined
        return GameState.UNKNOWN
    }
}

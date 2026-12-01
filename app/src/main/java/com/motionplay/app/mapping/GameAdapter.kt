package com.motionplay.app.mapping

import com.motionplay.app.motion.MotionEvent

interface GameAdapter {
    val gameId: String
    val gameName: String
    val controls: Map<MotionEvent, GestureCommand>
    val gameStateDetector: GameStateDetector
}

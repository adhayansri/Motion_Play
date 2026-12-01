package com.motionplay.app.mapping

import com.motionplay.app.motion.MotionEvent

class SubwaySurfersAdapter(
    override val gameId: String = "subway_surfers",
    override val gameName: String = "Subway Surfers",
    override val controls: Map<MotionEvent, GestureCommand> = mapOf(
        MotionEvent.JUMP to GestureCommand.SWIPE_UP,
        MotionEvent.CROUCH to GestureCommand.SWIPE_DOWN,
        MotionEvent.MOVE_LEFT to GestureCommand.SWIPE_LEFT,
        MotionEvent.MOVE_RIGHT to GestureCommand.SWIPE_RIGHT
    ),
    override val gameStateDetector: GameStateDetector = DefaultGameStateDetector()
) : GameAdapter

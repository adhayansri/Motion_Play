package com.motionplay.app.mapping

import com.motionplay.app.motion.MotionEvent

object GameProfiles {

    private val defaultControls = mapOf(
        MotionEvent.JUMP to GestureCommand.SWIPE_UP,
        MotionEvent.CROUCH to GestureCommand.SWIPE_DOWN,
        MotionEvent.MOVE_LEFT to GestureCommand.SWIPE_LEFT,
        MotionEvent.MOVE_RIGHT to GestureCommand.SWIPE_RIGHT
    )

    val subwaySurfers = GameProfile(
        gameId = "subway_surfers",
        gameName = "Subway Surfers",
        controls = defaultControls
    )

    val templeRun2 = GameProfile(
        gameId = "temple_run_2",
        gameName = "Temple Run 2",
        controls = defaultControls
    )

    val allProfiles = listOf(
        subwaySurfers,
        templeRun2
    )

    /**
     * Resolves a modular GameAdapter for any supported game package or game ID.
     * New games can be added easily without touching core pose or camera pipelines.
     */
    fun getAdapterForGame(gameId: String): GameAdapter {
        return when (gameId) {
            "subway_surfers", "com.kiloo.subwaysurf" -> SubwaySurfersAdapter()
            else -> object : GameAdapter {
                override val gameId = gameId
                override val gameName = gameId
                override val controls = defaultControls
                override val gameStateDetector: GameStateDetector = DefaultGameStateDetector()
            }
        }
    }
}

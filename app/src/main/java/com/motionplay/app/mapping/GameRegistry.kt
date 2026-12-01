package com.motionplay.app.mapping

import com.motionplay.app.motion.MotionEvent

data class GameRegistryEntry(
    val gameId: String,
    val packageName: String,
    val gameName: String,
    val defaultControls: Map<MotionEvent, Boolean>
)

object GameRegistry {
    val supportedGames = listOf(
        GameRegistryEntry(
            gameId = "subway_surfers",
            packageName = "com.kiloo.subwaysurf",
            gameName = "Subway Surfers",
            defaultControls = mapOf(
                MotionEvent.MOVE_LEFT to true,
                MotionEvent.MOVE_RIGHT to true,
                MotionEvent.JUMP to true,
                MotionEvent.CROUCH to true
            )
        ),
        GameRegistryEntry(
            gameId = "temple_run_2",
            packageName = "com.imangi.templerun2",
            gameName = "Temple Run 2",
            defaultControls = mapOf(
                MotionEvent.MOVE_LEFT to true,
                MotionEvent.MOVE_RIGHT to true,
                MotionEvent.JUMP to true,
                MotionEvent.CROUCH to true
            )
        ),
        GameRegistryEntry(
            gameId = "into_the_dead",
            packageName = "com.pikpok.intothedead.free",
            gameName = "Into the Dead",
            defaultControls = mapOf(
                MotionEvent.MOVE_LEFT to true,
                MotionEvent.MOVE_RIGHT to true,
                MotionEvent.JUMP to false,
                MotionEvent.CROUCH to false
            )
        )
    )

    fun getEntryByPackage(packageName: String): GameRegistryEntry? {
        return supportedGames.find { it.packageName == packageName }
    }

    fun getEntryById(gameId: String): GameRegistryEntry? {
        return supportedGames.find { it.gameId == gameId }
    }
}

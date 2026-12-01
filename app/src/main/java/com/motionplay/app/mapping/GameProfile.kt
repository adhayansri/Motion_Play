
package com.motionplay.app.mapping

import com.motionplay.app.motion.MotionEvent

data class GameProfile(
    val gameId: String,
    val gameName: String,
    val controls: Map<MotionEvent, GestureCommand>
)

package com.motionplay.app.mapping

import com.motionplay.app.motion.MotionEvent

class GestureMapper {

    fun map(event: MotionEvent): GestureCommand {

        return when (event) {

            MotionEvent.JUMP ->
                GestureCommand.SWIPE_UP

            MotionEvent.CROUCH ->
                GestureCommand.SWIPE_DOWN

            MotionEvent.MOVE_LEFT, MotionEvent.LEFT_HAND_RAISE ->
                GestureCommand.SWIPE_LEFT

            MotionEvent.MOVE_RIGHT, MotionEvent.RIGHT_HAND_RAISE ->
                GestureCommand.SWIPE_RIGHT

            MotionEvent.BOTH_HANDS_RAISE ->
                GestureCommand.SWIPE_UP
        }
    }
}

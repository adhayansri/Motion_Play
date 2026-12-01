
package com.motionplay.app.launcher

import android.content.Context

class GameLauncher(private val context: Context) {

    fun launchGame(game: InstalledGame): Boolean {

        val intent = context.packageManager
            .getLaunchIntentForPackage(game.packageName)

        return if (intent != null) {
            intent.addFlags(
                android.content.Intent.FLAG_ACTIVITY_NEW_TASK
            )
            context.startActivity(intent)
            true
        } else {
            false
        }
    }
}

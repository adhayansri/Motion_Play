package com.motionplay.app.launcher

import android.graphics.drawable.Drawable

data class InstalledGame(
    val gameId: String,
    val packageName: String,
    val gameName: String,
    val gameIcon: Drawable
)

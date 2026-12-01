
package com.motionplay.app.overlay

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView

class FloatingHudService : Service() {

    private lateinit var windowManager: WindowManager
    private var hudView: TextView? = null

    override fun onCreate() {
        super.onCreate()

        windowManager =
            getSystemService(WINDOW_SERVICE) as WindowManager

        createHud()
    }

    private fun createHud() {
        val arrow = TextView(this).apply {
            text = "•"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD

            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(25, 30, 42))
                setStroke(2, Color.GRAY)
            }

            elevation = 10f
        }

        val size = (56 * resources.displayMetrics.density).toInt()

        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = (20 * resources.displayMetrics.density).toInt()
            y = (100 * resources.displayMetrics.density).toInt()
        }

        windowManager.addView(arrow, params)
        hudView = arrow
    }

    fun updateArrow(direction: String) {
        hudView?.text = when (direction) {
            "UP" -> "↑"
            "DOWN" -> "↓"
            "LEFT" -> "←"
            "RIGHT" -> "→"
            else -> "•"
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        intent?.getStringExtra("direction")?.let {
            updateArrow(it)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        hudView?.let {
            windowManager.removeView(it)
        }
        hudView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

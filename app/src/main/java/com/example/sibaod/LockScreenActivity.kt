package com.example.sibaod

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class LockScreenActivity : AppCompatActivity() {

    private lateinit var tvValue: TextView
    private lateinit var tvSub: TextView
    private lateinit var container: FrameLayout

    private val handler = Handler(Looper.getMainLooper())
    private val updater = object : Runnable {
        override fun run() {
            updateDisplay()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            setOnClickListener { finish() }
        }

        container = FrameLayout(this)

        val stack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }

        tvValue = TextView(this).apply {
            text = "--.- →"
            textSize = 56f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        stack.addView(tvValue)

        tvSub = TextView(this).apply {
            text = "--- mg/dL • --:--"
            textSize = 14f
            setTextColor(Color.parseColor("#64748B"))
        }
        stack.addView(tvSub)

        container.addView(stack)
        root.addView(container)
        setContentView(root)
        updateDisplay()
    }

    private fun updateDisplay() {
        val prefs = getSharedPreferences("SibAodPrefs", Context.MODE_PRIVATE)
        val posX = prefs.getInt("offset_x", 40)
        val posY = prefs.getInt("offset_y", 120)

        val mmol = AodSyncService.lastMmolValue
        val color = AodSyncService.getGlucoseColor(mmol)

        tvValue.text = "${AodSyncService.lastMmolText} ${AodSyncService.lastTrendArrow}"
        tvValue.setTextColor(color)
        tvSub.text = "${AodSyncService.lastMgdlText} • ${AodSyncService.lastShortTime}"

        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            leftMargin = posX
            topMargin = posY
        }
        container.layoutParams = params
    }

    override fun onResume() {
        super.onResume()
        handler.post(updater)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(updater)
    }
}

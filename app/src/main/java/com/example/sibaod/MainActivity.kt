package com.example.sibaod

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvMmol: TextView
    private lateinit var tvArrow: TextView
    private lateinit var tvMgdl: TextView
    private lateinit var tvLastUpdate: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvLog: TextView
    private lateinit var etEmail: EditText
    private lateinit var etPassword: EditText
    private lateinit var tvPosXLabel: TextView
    private lateinit var tvPosYLabel: TextView
    private lateinit var tvPreviewValue: TextView
    private lateinit var previewBox: FrameLayout

    private val handler = Handler(Looper.getMainLooper())
    private val uiUpdater = object : Runnable {
        override fun run() {
            refreshUi()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("SibAodPrefs", Context.MODE_PRIVATE)
        val screenWidth = resources.displayMetrics.widthPixels
        val screenHeight = resources.displayMetrics.heightPixels

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(40, 48, 40, 48)
        }
        scroll.addView(root)

        val title = TextView(this).apply {
            text = "SibAOD GS3"
            textSize = 24f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "Teljesen fekete lezárt képernyős és AOD kijelző"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 4, 0, 24)
        }
        root.addView(subtitle)

        val valueCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0A0A0A"))
                cornerRadius = 24f
                setStroke(2, Color.parseColor("#262626"))
            }
        }

        val valueRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        tvMmol = TextView(this).apply {
            text = "--.-"
            textSize = 52f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }
        valueRow.addView(tvMmol)

        tvArrow = TextView(this).apply {
            text = " →"
            textSize = 42f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(12, 0, 0, 0)
        }
        valueRow.addView(tvArrow)
        valueCard.addView(valueRow)

        tvMgdl = TextView(this).apply {
            text = "--- mg/dL"
            textSize = 15f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, 4, 0, 10)
        }
        valueCard.addView(tvMgdl)

        tvLastUpdate = TextView(this).apply {
            text = "Még nincs adat"
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
        }
        valueCard.addView(tvLastUpdate)

        tvStatus = TextView(this).apply {
            text = "Várakozás az indításra..."
            textSize = 13f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, 10, 0, 0)
        }
        valueCard.addView(tvStatus)
        root.addView(valueCard)

        val loginLabel = TextView(this).apply {
            text = "SIBIONICS FOLLOW BELÉPÉS"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(4, 28, 0, 10)
        }
        root.addView(loginLabel)

        etEmail = EditText(this).apply {
            hint = "E-mail cím"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            inputType = InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setText(prefs.getString("user_email", ""))
            setPadding(28, 22, 28, 22)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F0F0F"))
                cornerRadius = 18f
                setStroke(2, Color.parseColor("#262626"))
            }
        }
        root.addView(etEmail)

        val spacer1 = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, 14)
        }
        root.addView(spacer1)

        etPassword = EditText(this).apply {
            hint = "Jelszó"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString("user_password", ""))
            setPadding(28, 22, 28, 22)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F0F0F"))
                cornerRadius = 18f
                setStroke(2, Color.parseColor("#262626"))
            }
        }
        root.addView(etPassword)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 20, 0, 10)
        }

        val btnStart = Button(this).apply {
            text = "INDÍTÁS"
            setTextColor(Color.BLACK)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 10
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2DD4BF"))
                cornerRadius = 18f
            }
            setOnClickListener {
                val email = etEmail.text.toString().trim()
                val pass = etPassword.text.toString().trim()
                if (email.isEmpty() || pass.isEmpty()) {
                    Toast.makeText(this@MainActivity, "Add meg az e-mail címet és jelszót!", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                prefs.edit()
                    .putString("user_email", email)
                    .putString("user_password", pass)
                    .remove("auth_token")
                    .apply()

                requestNeededPermissions()
                val serviceIntent = Intent(this@MainActivity, AodSyncService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(serviceIntent)
                } else {
                    startService(serviceIntent)
                }
            }
        }
        btnRow.addView(btnStart)

        val btnStop = Button(this).apply {
            text = "LEÁLLÍTÁS"
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 10
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#DC2626"))
                cornerRadius = 18f
            }
            setOnClickListener {
                val stopIntent = Intent(this@MainActivity, AodSyncService::class.java).apply {
                    action = AodSyncService.ACTION_STOP
                }
                startService(stopIntent)
            }
        }
        btnRow.addView(btnStop)
        root.addView(btnRow)

        val posCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 24)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 16
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0A0A0A"))
                cornerRadius = 22f
                setStroke(2, Color.parseColor("#262626"))
            }
        }

        val posTitle = TextView(this).apply {
            text = "LEZÁRT KÉPERNYŐ / AOD POZÍCIÓ (BAL FELSŐ SAROKTÓL)"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, 12)
        }
        posCard.addView(posTitle)

        val previewHeightPx = 420
        previewBox = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                previewHeightPx
            ).apply {
                bottomMargin = 18
            }
            background = GradientDrawable().apply {
                setColor(Color.BLACK)
                cornerRadius = 16f
                setStroke(2, Color.parseColor("#334155"))
            }
        }

        val cornerHint = TextView(this).apply {
            text = "(0,0)"
            textSize = 9f
            setTextColor(Color.parseColor("#475569"))
            setPadding(8, 4, 0, 0)
        }
        previewBox.addView(cornerHint)

        tvPreviewValue = TextView(this).apply {
            text = "6.2 →"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#22C55E"))
        }
        previewBox.addView(tvPreviewValue)
        posCard.addView(previewBox)

        val maxPosX = (screenWidth - 220).coerceAtLeast(300)
        val maxPosY = (screenHeight - 250).coerceAtLeast(600)
        val savedX = prefs.getInt("offset_x", 40).coerceIn(0, maxPosX)
        val savedY = prefs.getInt("offset_y", 120).coerceIn(0, maxPosY)

        fun updatePreviewPosition(xPx: Int, yPx: Int) {
            val boxW = if (previewBox.width > 0) previewBox.width else (screenWidth - 136)
            val scaledLeft = ((xPx.toFloat() / screenWidth.toFloat()) * boxW).toInt()
                .coerceIn(0, (boxW - 140).coerceAtLeast(0))
            val scaledTop = ((yPx.toFloat() / screenHeight.toFloat()) * previewHeightPx).toInt()
                .coerceIn(0, previewHeightPx - 70)

            val lp = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                leftMargin = scaledLeft
                topMargin = scaledTop
            }
            tvPreviewValue.layoutParams = lp
        }

        tvPosXLabel = TextView(this).apply {
            text = "Horizontális távolság balról (X): $savedX px"
            textSize = 13f
            setTextColor(Color.WHITE)
        }
        posCard.addView(tvPosXLabel)

        val seekX = SeekBar(this).apply {
            max = maxPosX
            progress = savedX
            setPadding(0, 8, 0, 18)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    tvPosXLabel.text = "Horizontális távolság balról (X): $progress px"
                    prefs.edit().putInt("offset_x", progress).apply()
                    updatePreviewPosition(progress, prefs.getInt("offset_y", savedY))
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        posCard.addView(seekX)

        tvPosYLabel = TextView(this).apply {
            text = "Vertikális távolság fentről (Y): $savedY px"
            textSize = 13f
            setTextColor(Color.WHITE)
        }
        posCard.addView(tvPosYLabel)

        val seekY = SeekBar(this).apply {
            max = maxPosY
            progress = savedY
            setPadding(0, 8, 0, 14)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    tvPosYLabel.text = "Vertikális távolság fentről (Y): $progress px"
                    prefs.edit().putInt("offset_y", progress).apply()
                    updatePreviewPosition(prefs.getInt("offset_x", savedX), progress)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        posCard.addView(seekY)

        val cbAutoLock = CheckBox(this).apply {
            text = "Automatikus fekete nézet képernyő lezárásakor"
            textSize = 13f
            setTextColor(Color.parseColor("#CBD5E1"))
            isChecked = prefs.getBoolean("auto_lock_screen", true)
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean("auto_lock_screen", isChecked).apply()
            }
        }
        posCard.addView(cbAutoLock)

        val btnTestLock = Button(this).apply {
            text = "TELJES KÉPERNYŐS ELŐNÉZET MEGNYITÁSA"
            setTextColor(Color.WHITE)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 14
            }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = 14f
            }
            setOnClickListener {
                startActivity(Intent(this@MainActivity, LockScreenActivity::class.java))
            }
        }
        posCard.addView(btnTestLock)

        root.addView(posCard)

        previewBox.post {
            updatePreviewPosition(savedX, savedY)
        }

        val logTitle = TextView(this).apply {
            text = "NAPLÓ"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            typeface = Typeface.DEFAULT_BOLD
            setPadding(4, 24, 0, 8)
        }
        root.addView(logTitle)

        tvLog = TextView(this).apply {
            text = AodSyncService.eventLogText
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(24, 18, 24, 18)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0A0A0A"))
                cornerRadius = 18f
                setStroke(1, Color.parseColor("#262626"))
            }
        }
        root.addView(tvLog)

        setContentView(scroll)
        requestNeededPermissions()
    }

    private fun refreshUi() {
        val mmolVal = AodSyncService.lastMmolValue
        val dynamicColor = AodSyncService.getGlucoseColor(mmolVal)

        tvMmol.text = AodSyncService.lastMmolText
        tvMmol.setTextColor(dynamicColor)

        tvArrow.text = " ${AodSyncService.lastTrendArrow}"
        tvArrow.setTextColor(dynamicColor)

        if (mmolVal > 0.0) {
            tvPreviewValue.text = "${AodSyncService.lastMmolText} ${AodSyncService.lastTrendArrow}"
            tvPreviewValue.setTextColor(dynamicColor)
        }

        tvMgdl.text = AodSyncService.lastMgdlText
        tvLastUpdate.text = AodSyncService.lastUpdateTime
        tvStatus.text = AodSyncService.lastStatus
        tvLog.text = AodSyncService.eventLogText

        val lockInputs = AodSyncService.isRunning && AodSyncService.isConnectedOk
        etEmail.isEnabled = !lockInputs
        etPassword.isEnabled = !lockInputs
        etEmail.alpha = if (lockInputs) 0.45f else 1.0f
        etPassword.alpha = if (lockInputs) 0.45f else 1.0f
    }

    private fun requestNeededPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                try {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                } catch (_: Exception) {}
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            try {
                val overlayIntent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(overlayIntent)
            } catch (_: Exception) {}
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(uiUpdater)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(uiUpdater)
    }
}

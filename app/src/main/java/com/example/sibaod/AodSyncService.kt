package com.example.sibaod

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class AodSyncService : Service() {

    companion object {
        @Volatile var isRunning: Boolean = false
        @Volatile var lastStatus: String = "Várakozás az indításra..."
        @Volatile var lastMmolValue: Double = 0.0
        @Volatile var lastMmolText: String = "--.-"
        @Volatile var lastMgdlText: String = "--- mg/dL"
        @Volatile var lastTrendArrow: String = "→"
        @Volatile var lastShortTime: String = "--:--"
        @Volatile var lastUpdateTime: String = "Még nincs adat"
        @Volatile var isConnectedOk: Boolean = false

        private val logLines = mutableListOf<String>()
        @Volatile var eventLogText: String = "Még nincs naplózott esemény."

        fun addLog(message: String) {
            val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            synchronized(logLines) {
                logLines.add(0, "[$ts] $message")
                while (logLines.size > 20) {
                    logLines.removeAt(logLines.lastIndex)
                }
                eventLogText = logLines.joinToString("\n")
            }
        }

        fun getGlucoseColor(mmol: Double): Int {
            return when {
                mmol <= 0.0 -> Color.WHITE
                mmol < 4.0 -> Color.parseColor("#EF4444")   // 4 alatt: Vörös
                mmol < 10.0 -> Color.parseColor("#22C55E")  // 4.0 - 9.9: Zöld
                mmol < 12.0 -> Color.parseColor("#EAB308")  // 10.0 - 11.9: Sárga
                else -> Color.parseColor("#EF4444")         // 12.0 felett: Piros
            }
        }

        const val ACTION_STOP = "com.example.sibaod.ACTION_STOP"
        const val ACTION_REFRESH_UI = "com.example.sibaod.ACTION_REFRESH_UI"
        private const val ACTION_POLL_ALARM = "com.example.sibaod.ACTION_POLL_ALARM"
        private const val CHANNEL_ID = "SibAodBlackChannel_v1"
        private const val LOGIN_URL = "https://cgm.sibionics.io/center/app/companion/user/login"
        private const val DEFAULT_REGION = "https://cgm-ce.sisensing.com"
        private const val COMPANION_AGENT = "COMPANION&01.00.03.00&android&android 17&samsung SM-S938B"
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile private var shouldStop = false
    @Volatile private var lastTimestamp: Long = 0L
    private var wakeLock: PowerManager.WakeLock? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                val prefs = context.getSharedPreferences("SibAodPrefs", Context.MODE_PRIVATE)
                val autoShowOnLock = prefs.getBoolean("auto_lock_screen", true)
                if (autoShowOnLock && isRunning && isConnectedOk) {
                    val lockIntent = Intent(context, LockScreenActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                    }
                    try {
                        context.startActivity(lockIntent)
                    } catch (_: Exception) {}
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createNotificationChannel()
        startForeground(1, buildNotification(0.0, "--.-", "→", "--- mg/dL", "Még nincs mérés"))
        acquireWakeLock()

        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        registerReceiver(screenReceiver, filter)
        addLog("AOD háttérszolgáltatás elindult")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shouldStop = true
            cancelNextAlarm()
            isRunning = false
            isConnectedOk = false
            lastStatus = "Szolgáltatás leállítva"
            addLog("Szolgáltatás leállítva")
            try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_REFRESH_UI) {
            if (isConnectedOk && lastMmolValue > 0.0) {
                updateNotification(lastMmolValue, lastMmolText, lastTrendArrow, lastMgdlText, "Mérés: $lastShortTime")
            }
            return START_STICKY
        }

        shouldStop = false
        isRunning = true
        acquireWakeLock()

        scope.launch {
            fetchGlucoseData()
            if (!shouldStop) {
                scheduleNextAlarm()
            }
        }
        return START_STICKY
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SibAod::SyncWakeLock").apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(10 * 60 * 1000L)
            }
        } catch (_: Exception) {}
    }

    private fun scheduleNextAlarm() {
        try {
            val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(this, AodSyncService::class.java).apply {
                action = ACTION_POLL_ALARM
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
            val pendingIntent = PendingIntent.getService(this, 2001, intent, flags)
            val triggerAt = SystemClock.elapsedRealtime() + 60_000L

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent)
            }
        } catch (e: Exception) {
            addLog("Időzítő figyelmeztetés: ${e.message}")
        }
    }

    private fun cancelNextAlarm() {
        try {
            val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(this, AodSyncService::class.java).apply {
                action = ACTION_POLL_ALARM
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
            val pendingIntent = PendingIntent.getService(this, 2001, intent, flags)
            alarmManager.cancel(pendingIntent)
        } catch (_: Exception) {}
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun loginAndGetToken(): Boolean {
        val prefs = getSharedPreferences("SibAodPrefs", Context.MODE_PRIVATE)
        val email = prefs.getString("user_email", "") ?: ""
        val password = prefs.getString("user_password", "") ?: ""

        if (email.isEmpty() || password.isEmpty()) {
            lastStatus = "Hiányzó e-mail vagy jelszó!"
            addLog("HIBA: Hiányzó e-mail vagy jelszó")
            isConnectedOk = false
            return false
        }

        val isPreHashed = password.length == 64 && password.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        val passwordHash = if (isPreHashed) password.lowercase() else sha256(password)

        try {
            addLog("Bejelentkezés a Sibionics szerverre...")
            val url = URL(LOGIN_URL)
            val payload = JSONObject().apply {
                put("email", email)
                put("loginType", 0)
                put("password", passwordHash)
            }.toString()

            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15000
                readTimeout = 15000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("sib-agent", COMPANION_AGENT)
                setRequestProperty("lang", "hu_HU")
                setRequestProperty("timezone", "Europe/Budapest")
            }

            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val responseText = if (code == 200) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
            }
            conn.disconnect()

            if (code == 200) {
                val json = JSONObject(responseText)
                if (json.optInt("code") == 200 && json.optBoolean("success")) {
                    val data = json.optJSONObject("data")
                    val token = data?.optString("access_token", "") ?: ""
                    val region = data?.optString("regionDomain", DEFAULT_REGION) ?: DEFAULT_REGION

                    if (token.isNotEmpty()) {
                        prefs.edit()
                            .putString("auth_token", token)
                            .putString("region_domain", region)
                            .apply()
                        lastStatus = "Sikeres bejelentkezés"
                        addLog("Sikeres bejelentkezés")
                        return true
                    }
                }
                val msg = json.optString("msg", responseText.take(60))
                lastStatus = "Belépési hiba: $msg"
                addLog("Belépési elutasítás: $msg")
                isConnectedOk = false
            } else {
                lastStatus = "Login szerver HTTP $code"
                addLog("Login szerver HTTP $code hiba")
                isConnectedOk = false
            }
        } catch (e: Exception) {
            lastStatus = "Hálózati hiba: ${e.message}"
            addLog("Login hálózati hiba: ${e.message}")
            isConnectedOk = false
        }
        return false
    }

    private fun fetchGlucoseData(isRetry: Boolean = false) {
        val prefs = getSharedPreferences("SibAodPrefs", Context.MODE_PRIVATE)
        var token = prefs.getString("auth_token", "") ?: ""
        val regionDomain = prefs.getString("region_domain", DEFAULT_REGION) ?: DEFAULT_REGION

        if (token.isEmpty()) {
            if (!loginAndGetToken()) return
            token = prefs.getString("auth_token", "") ?: ""
        }

        try {
            val endDate = System.currentTimeMillis()
            val startDate = endDate - 86_400_000L
            val url = URL("$regionDomain/companion/share/list?startDate=$startDate&endDate=$endDate")

            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 15000
                setRequestProperty("authorization", token)
                setRequestProperty("sib-agent", COMPANION_AGENT)
                setRequestProperty("lang", "hu_HU")
                setRequestProperty("timezone", "Europe/Budapest")
            }

            val code = conn.responseCode
            if (code == 200) {
                val response = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val root = JSONObject(response)
                val apiCode = root.optInt("code", 200)

                if ((apiCode == 602 || apiCode == 401) && !isRetry) {
                    addLog("Token lejárt (API $apiCode), új belépés...")
                    prefs.edit().remove("auth_token").apply()
                    if (loginAndGetToken()) {
                        fetchGlucoseData(isRetry = true)
                    }
                    return
                }

                parseAndDisplay(response)
            } else {
                conn.disconnect()
                if ((code == 401 || code == 602) && !isRetry) {
                    addLog("Token elutasítva (HTTP $code), új belépés...")
                    prefs.edit().remove("auth_token").apply()
                    if (loginAndGetToken()) {
                        fetchGlucoseData(isRetry = true)
                    }
                } else {
                    lastStatus = "HTTP Hiba: $code"
                    addLog("Adatlekérés HTTP $code hiba")
                    isConnectedOk = false
                }
            }
        } catch (e: Exception) {
            lastStatus = "Hálózati hiba: ${e.message}"
            addLog("Adatlekérés hálózati hiba: ${e.message}")
            isConnectedOk = false
        }
    }

    private fun parseAndDisplay(jsonStr: String) {
        try {
            val root = JSONObject(jsonStr)
            val glucoseObj = findGlucoseObject(root)

            if (glucoseObj == null) {
                lastStatus = "Nincs elérhető szenzoradat"
                addLog("Figyelmeztetés: Üres szenzoradat")
                isConnectedOk = false
                return
            }

            val valStr = if (glucoseObj.has("v")) glucoseObj.optString("v", "") else glucoseObj.optString("rv", "")
            val timeStr = glucoseObj.optString("t", "")
            val trendCode = if (glucoseObj.has("s")) glucoseObj.optInt("s", 0) else glucoseObj.optInt("rs", 0)

            val mmol = valStr.toDoubleOrNull()
            if (mmol == null) {
                lastStatus = "Hibás érték: $valStr"
                addLog("HIBA: Érvénytelen érték ($valStr)")
                isConnectedOk = false
                return
            }

            val timestamp = timeStr.toLongOrNull() ?: System.currentTimeMillis()
            val mgdl = (mmol * 18.0182).roundToInt()

            lastTrendArrow = when (trendCode) {
                0, 1 -> "→"
                2 -> "↗"
                3 -> "↑"
                4 -> "⇈"
                5 -> "↘"
                6 -> "↓"
                7 -> "⇊"
                else -> "→"
            }

            val shortTimeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
            val fullTimeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            lastShortTime = shortTimeFormat.format(Date(timestamp))
            val sensorTimeStr = fullTimeFormat.format(Date(timestamp))
            val pollTimeStr = fullTimeFormat.format(Date(System.currentTimeMillis()))

            val wasDisconnected = !isConnectedOk
            lastMmolValue = mmol
            lastMmolText = String.format(Locale.US, "%.1f", mmol)
            lastMgdlText = "$mgdl mg/dL"
            lastUpdateTime = "Szenzor: $sensorTimeStr • Lekérve: $pollTimeStr"
            lastStatus = "Aktív kapcsolat (HTTP 200)"
            isConnectedOk = true

            if (wasDisconnected || timestamp > lastTimestamp) {
                addLog("Új mérés: $lastMmolText mmol/L $lastTrendArrow ($sensorTimeStr)")
            }

            updateNotification(
                mmol = mmol,
                mmolText = lastMmolText,
                arrow = lastTrendArrow,
                mgdlText = "$mgdl mg/dL",
                timeText = "Mérés: $lastShortTime"
            )

            if (timestamp > lastTimestamp) {
                lastTimestamp = timestamp
            }
        } catch (e: Exception) {
            lastStatus = "JSON hiba: ${e.message}"
            addLog("JSON hiba: ${e.message}")
            isConnectedOk = false
        }
    }

    private fun findGlucoseObject(node: Any?): JSONObject? {
        when (node) {
            is JSONObject -> {
                if (node.has("deviceGlucose") && !node.isNull("deviceGlucose")) {
                    val obj = node.optJSONObject("deviceGlucose")
                    if (obj != null && (obj.has("v") || obj.has("rv"))) return obj
                }
                if ((node.has("v") || node.has("rv")) && node.has("t")) {
                    return node
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = findGlucoseObject(node.opt(keys.next()))
                    if (found != null) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findGlucoseObject(node.opt(i))
                    if (found != null) return found
                }
            }
        }
        return null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SibAOD Fekete Lezárt Képernyős Kártya",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun createGlucoseBitmapIcon(mmol: Double, mmolText: String, arrow: String): IconCompat {
        val size = 128
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val displayStr = "$mmolText$arrow"
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = getGlucoseColor(mmol)
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = if (displayStr.length >= 5) 42f else 48f
        }

        val yPos = (canvas.height / 2f) - ((paint.descent() + paint.ascent()) / 2f)
        canvas.drawText(displayStr, canvas.width / 2f, yPos, paint)
        return IconCompat.createWithBitmap(bitmap)
    }

    private fun buildNotification(
        mmol: Double,
        mmolText: String,
        arrow: String,
        mgdlText: String,
        timeText: String
    ): Notification {
        val openIntent = Intent(this, LockScreenActivity::class.java)
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val contentPendingIntent = PendingIntent.getActivity(this, 0, openIntent, pendingFlags)

        val valueColor = getGlucoseColor(mmol)
        val remoteViews = RemoteViews(packageName, R.layout.notification_aod).apply {
            setTextViewText(R.id.notif_glucose_value, "$mmolText $arrow")
            setTextColor(R.id.notif_glucose_value, valueColor)
            setTextViewText(R.id.notif_mgdl, mgdlText)
            setTextViewText(R.id.notif_time, timeText)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(createGlucoseBitmapIcon(mmol, mmolText, arrow))
            .setCustomContentView(remoteViews)
            .setCustomBigContentView(remoteViews)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setColor(Color.BLACK)
            .setColorized(true)
            .setContentIntent(contentPendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()
    }

    private fun updateNotification(
        mmol: Double,
        mmolText: String,
        arrow: String,
        mgdlText: String,
        timeText: String
    ) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(1, buildNotification(mmol, mmolText, arrow, mgdlText, timeText))
    }

    override fun onDestroy() {
        isRunning = false
        isConnectedOk = false
        lastStatus = "Szolgáltatás leállítva"
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
        cancelNextAlarm()
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

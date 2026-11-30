package com.gyrolink.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.gyrolink.app.GyroLinkApp
import com.gyrolink.app.MainActivity
import com.gyrolink.app.R
import com.gyrolink.app.engine.GyroEngine
import com.gyrolink.app.engine.GyroRuntimeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class GyroForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "gyrolink_service"
        const val NOTIF_ID = 1001
        const val ACTION_STOP = "com.gyrolink.app.STOP"
        const val ACTION_TOGGLE_AIM = "com.gyrolink.app.TOGGLE_AIM"
        const val ACTION_CALIBRATE = "com.gyrolink.app.CALIBRATE"

        /** Shared engine so MainActivity can trigger calibration while service is running. */
        @Volatile
        var sharedEngine: GyroEngine? = null
            private set

        fun start(context: Context) {
            val intent = Intent(context, GyroForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GyroForegroundService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var settingsJob: Job? = null

    private lateinit var engine: GyroEngine
    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        engine = GyroEngine(this)
        sharedEngine = engine
        GyroRuntimeState.setServiceRunning(true)

        settingsJob = scope.launch {
            val repo = (application as GyroLinkApp).settingsRepository
            repo.settingsFlow.collectLatest { settings ->
                engine.updateSettings(settings)
                GyroRuntimeState.updateFromSettings(settings)
            }
        }

        engine.start()
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_AIM -> GyroRuntimeState.toggleAiming()
            ACTION_CALIBRATE -> runCalibration()
        }

        val notification = buildNotification()
        startForeground(NOTIF_ID, notification)
        return START_STICKY
    }

    override fun onDestroy() {
        engine.stop()
        sharedEngine = null
        removeBubble()
        settingsJob?.cancel()
        scope.cancel()
        GyroRuntimeState.setServiceRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun runCalibration() {
        engine.startCalibration { bx, by, bz ->
            scope.launch {
                val repo = (application as GyroLinkApp).settingsRepository
                repo.setBias(bx, by, bz)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val toggleIntent = PendingIntent.getService(
            this, 1,
            Intent(this, GyroForegroundService::class.java).setAction(ACTION_TOGGLE_AIM),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 2,
            Intent(this, GyroForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val aiming = GyroRuntimeState.aimingEnabled.value
        val holdMode = GyroRuntimeState.settings.value.holdToAim
        val statusText = when {
            aiming -> "Aiming ON – gyro active"
            holdMode -> "Hold bubble to aim"
            else -> "Aiming OFF – tap bubble or notification"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("GyroLink")
            .setContentText(statusText)
            .setSmallIcon(R.drawable.ic_notification_gyro)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, if (aiming) "Stop Aim" else "Start Aim", toggleIntent)
            .addAction(0, "Stop Service", stopIntent)
            .build()
    }

    private fun showBubble() {
        if (bubbleView != null) return
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val size = (52 * resources.displayMetrics.density).toInt()
        val params = WindowManager.LayoutParams(
            size, size,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 200
        }

        val bubble = FrameLayout(this).apply {
            setBackgroundColor(0xCC424242.toInt())
            val label = TextView(context).apply {
                text = "G"
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 18f
                gravity = android.view.Gravity.CENTER
            }
            addView(
                label,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        bubble.setOnTouchListener { _, event ->
            val holdMode = GyroRuntimeState.settings.value.holdToAim
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    if (holdMode) {
                        GyroRuntimeState.setAimingEnabled(true)
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchX
                    val dy = event.rawY - touchY
                    if (kotlin.math.abs(dx) > 10 || kotlin.math.abs(dy) > 10) {
                        moved = true
                    }
                    params.x = initialX + dx.toInt()
                    params.y = initialY + dy.toInt()
                    windowManager?.updateViewLayout(bubble, params)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (holdMode) {
                        GyroRuntimeState.setAimingEnabled(false)
                    } else if (!moved) {
                        // treat as click → toggle aiming
                        GyroRuntimeState.toggleAiming()
                    }
                    val nm = getSystemService(NotificationManager::class.java)
                    nm.notify(NOTIF_ID, buildNotification())
                    updateBubbleColor(bubble)
                    true
                }
                else -> false
            }
        }

        try {
            windowManager?.addView(bubble, params)
            bubbleView = bubble
            updateBubbleColor(bubble)
        } catch (_: Exception) {
            // SYSTEM_ALERT_WINDOW not granted yet
        }

        // Keep bubble color in sync with aiming state
        scope.launch {
            GyroRuntimeState.aimingEnabled.collectLatest {
                bubbleView?.let { updateBubbleColor(it) }
                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(NOTIF_ID, buildNotification())
            }
        }
    }

    private fun updateBubbleColor(view: View) {
        val on = GyroRuntimeState.aimingEnabled.value
        view.setBackgroundColor(if (on) 0xCC2E7D32.toInt() else 0xCC424242.toInt())
    }

    private fun removeBubble() {
        bubbleView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
        }
        bubbleView = null
    }
}

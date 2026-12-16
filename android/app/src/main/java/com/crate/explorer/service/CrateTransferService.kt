package com.crate.explorer.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.crate.explorer.MainActivity

class CrateTransferService : Service() {

    private var multicastLock: WifiManager.MulticastLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        activeInstance = this
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        multicastLock = wifi?.createMulticastLock("crate_ferry_mdns")?.apply {
            setReferenceCounted(false)
            runCatching { acquire() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Crate Ferry & Transfers"
                val detail = intent?.getStringExtra(EXTRA_DETAIL) ?: "Ready on LAN"
                val progress = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1
                val max = intent?.getIntExtra(EXTRA_MAX, 100) ?: 100
                startForeground(NOTIFICATION_ID, buildNotification(title, detail, progress, max))
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        activeInstance = null
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
        super.onDestroy()
    }

    private fun updateInPlace(title: String, detail: String, progress: Int, max: Int) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(title, detail, progress, max))
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Crate File Transfers & LAN Share",
                NotificationManager.IMPORTANCE_LOW
            )
            nm?.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(title: String, detail: String, progress: Int, max: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val openPending = PendingIntent.getActivity(this, 0, openIntent, piFlags)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(detail)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .apply {
                if (progress in 0..max && max > 0) {
                    setProgress(max, progress, false)
                }
            }
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "crate_transfers"
        private const val NOTIFICATION_ID = 4401
        private const val ACTION_START = "com.crate.explorer.action.START_SERVICE"
        private const val ACTION_STOP = "com.crate.explorer.action.STOP_SERVICE"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_DETAIL = "detail"
        private const val EXTRA_PROGRESS = "progress"
        private const val EXTRA_MAX = "max"
        private const val THROTTLE_MS = 400L

        @Volatile
        private var activeInstance: CrateTransferService? = null

        @Volatile
        private var lastNotifyMs: Long = 0L

        fun update(context: Context, title: String, detail: String, progress: Int = -1, max: Int = 100) {
            val now = SystemClock.elapsedRealtime()
            val isOngoingBar = progress in 0 until max
            val inst = activeInstance
            if (inst != null) {
                if (isOngoingBar && now - lastNotifyMs < THROTTLE_MS) return
                lastNotifyMs = now
                inst.updateInPlace(title, detail, progress, max)
                return
            }

            if (isOngoingBar && now - lastNotifyMs < THROTTLE_MS) return
            lastNotifyMs = now
            val i = Intent(context, CrateTransferService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DETAIL, detail)
                putExtra(EXTRA_PROGRESS, progress)
                putExtra(EXTRA_MAX, max)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { context.startForegroundService(i) }
            } else {
                runCatching { context.startService(i) }
            }
        }

        fun stop(context: Context) {
            val inst = activeInstance
            if (inst != null) {
                inst.stopForeground(STOP_FOREGROUND_REMOVE)
                inst.stopSelf()
                return
            }
            runCatching {
                context.startService(
                    Intent(context, CrateTransferService::class.java).apply { action = ACTION_STOP }
                )
            }
        }
    }
}

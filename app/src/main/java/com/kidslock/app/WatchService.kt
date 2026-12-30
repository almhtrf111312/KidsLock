package com.kidslock.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock

/**
 * Backup guard that works even if the phone stops the accessibility service:
 * reads which app is on screen (usage access) and pulls the child back.
 * Starting an activity from the background needs "display over other apps".
 */
class WatchService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastQuery = 0L
    private var topPkg: String? = null
    private var lastBack = 0L

    private val tick = object : Runnable {
        override fun run() {
            if (!Prefs.isLocked(this@WatchService)) {
                stopSelf()
                return
            }
            if (Kiosk.checkExpiry(this@WatchService)) {
                // The timer ran out: hand the phone back to its normal home screen.
                Kiosk.openNormalHome(this@WatchService)
                stopSelf()
                return
            }
            check()
            handler.postDelayed(this, 700)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("lock", "قفل الأطفال", NotificationManager.IMPORTANCE_MIN)
        )
        val n = Notification.Builder(this, "lock")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle("KidsLock شغّال")
            .setContentText("القفل شغّال. للخروج: الصوت فوق وتحت 5 ثواني.")
            .setOngoing(true)
            .setShowWhen(false)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
        lastQuery = System.currentTimeMillis() - 10_000
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.removeCallbacks(tick)
        handler.post(tick)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun check() {
        val pm = getSystemService(PowerManager::class.java)
        if (pm?.isInteractive != true) return
        val usm = getSystemService(UsageStatsManager::class.java) ?: return
        val now = System.currentTimeMillis()
        try {
            val events = usm.queryEvents(lastQuery, now)
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                @Suppress("DEPRECATION")
                if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) topPkg = e.packageName
            }
        } catch (_: Exception) {
            return
        }
        lastQuery = now
        val top = topPkg ?: return
        if (UnlockActivity.visible) return
        if (Kiosk.isSystemUi(top) || Kiosk.isAllowed(this, top)) return
        val t = SystemClock.elapsedRealtime()
        if (t - lastBack < 1_500) return
        lastBack = t
        Kiosk.bringBack(this)
    }
}

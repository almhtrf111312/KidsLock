package com.kidslock.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Main guard while locked:
 *  - any window of a package that is not allowed sends the child back to the kids launcher;
 *  - the notification shade / control center is closed as soon as it opens;
 *  - volume up + volume down held together for 5 seconds opens the parent unlock screen.
 */
class LockAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var connected = false
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastBackAt = 0L
    private var lastShadeAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected = true
        if (Prefs.isLocked(this)) Kiosk.startWatcher(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        connected = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        connected = false
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return
        if (!Prefs.isLocked(this)) return
        if (Kiosk.checkExpiry(this)) {
            Kiosk.openNormalHome(this)
            return
        }
        val pkg = event.packageName?.toString() ?: foregroundPackage() ?: return
        val cls = event.className?.toString() ?: ""

        if (Kiosk.isSystemUi(pkg)) {
            // The fingerprint dialog lives in SystemUI on many phones, so leave SystemUI alone
            // while the parent unlock screen is open.
            if (UnlockActivity.visible) return
            if (cls.contains("Recents", ignoreCase = true)) {
                sendBack()
            } else {
                closeShade()
            }
            return
        }

        if (Kiosk.isAllowed(this, pkg)) return
        sendBack()
    }

    private fun foregroundPackage(): String? =
        rootInActiveWindow?.packageName?.toString()

    private fun sendBack() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBackAt < 300) return
        lastBackAt = now
        Kiosk.bringBack(this)
    }

    private fun closeShade() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastShadeAt < 250) return
        lastShadeAt = now
        if (Build.VERSION.SDK_INT >= 31) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        } else {
            @Suppress("DEPRECATION")
            try {
                sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS))
            } catch (_: Exception) {
            }
        }
        // A second try shortly after, the shade sometimes keeps opening while the finger is still down.
        handler.postDelayed({
            if (Prefs.isLocked(this) && !UnlockActivity.visible) {
                if (Build.VERSION.SDK_INT >= 31) {
                    performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                } else {
                    @Suppress("DEPRECATION")
                    try {
                        sendBroadcast(Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS))
                    } catch (_: Exception) {
                    }
                }
            }
        }, 400)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean = ExitHold.onKey(this, event)
}

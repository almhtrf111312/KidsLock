package com.kidslock.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.media.AudioManager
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
        private const val HOLD_MS = 5_000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private var upHeld = false
    private var downHeld = false
    private var comboStarted = false
    private var lastBackAt = 0L
    private var lastShadeAt = 0L

    private val comboRunnable = Runnable {
        if (upHeld && downHeld && Prefs.isLocked(this)) openUnlock()
    }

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
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (!Prefs.isLocked(this)) return
        val pkg = event.packageName?.toString() ?: return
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

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (!Prefs.isLocked(this)) {
            resetCombo()
            return false
        }
        val isDown = event.action == KeyEvent.ACTION_DOWN
        if (code == KeyEvent.KEYCODE_VOLUME_UP) upHeld = isDown else downHeld = isDown

        if (isDown) {
            if (event.repeatCount == 0 && upHeld && downHeld && !comboStarted) {
                comboStarted = true
                handler.removeCallbacks(comboRunnable)
                handler.postDelayed(comboRunnable, HOLD_MS)
            }
        } else {
            if (!(upHeld && downHeld)) handler.removeCallbacks(comboRunnable)
            if (!upHeld && !downHeld) {
                // A normal single press still changes the volume (without the volume panel).
                if (!comboStarted) adjustVolume(code)
                comboStarted = false
            }
        }
        return true // the system never sees volume keys while locked
    }

    private fun resetCombo() {
        upHeld = false
        downHeld = false
        comboStarted = false
        handler.removeCallbacks(comboRunnable)
    }

    private fun adjustVolume(code: Int) {
        val am = getSystemService(AudioManager::class.java) ?: return
        val dir = if (code == KeyEvent.KEYCODE_VOLUME_UP) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        try {
            am.adjustSuggestedStreamVolume(dir, AudioManager.USE_DEFAULT_STREAM_TYPE, 0)
        } catch (_: Exception) {
        }
    }

    private fun openUnlock() {
        try {
            startActivity(
                Intent(this, UnlockActivity::class.java)
                    .putExtra(UnlockActivity.EXTRA_MODE, UnlockActivity.MODE_EXIT)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        } catch (_: Exception) {
        }
    }
}

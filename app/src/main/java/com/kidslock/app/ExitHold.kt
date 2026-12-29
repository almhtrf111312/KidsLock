package com.kidslock.app

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent

/**
 * Parent exit while locked: volume up and volume down held together for 10 seconds
 * opens the password screen. A short slip of one key does not restart the count.
 * Used by the accessibility service, and by the locked screens if that service is off.
 */
object ExitHold {
    const val HOLD_MS = 10_000L
    private const val GRACE_MS = 400L

    private val handler = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var up = false
    private var down = false
    private var armed = false
    private var opened = false

    private val fire = Runnable {
        val ctx = app ?: return@Runnable
        if (up && down && Prefs.isLocked(ctx) && !opened) {
            opened = true
            openUnlock(ctx)
        }
    }

    private val cancel = Runnable {
        if (!(up && down)) {
            armed = false
            opened = false
            handler.removeCallbacks(fire)
        }
    }

    /** Returns true when the key was a volume key and the lock consumed it. */
    fun onKey(context: Context, event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (!Prefs.isLocked(context)) {
            reset()
            return false
        }
        if (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP) return true
        app = context.applicationContext
        val pressed = event.action == KeyEvent.ACTION_DOWN
        if (code == KeyEvent.KEYCODE_VOLUME_UP) up = pressed else down = pressed

        if (up && down) {
            handler.removeCallbacks(cancel)
            if (!armed) {
                armed = true
                opened = false
                handler.removeCallbacks(fire)
                handler.postDelayed(fire, HOLD_MS)
            }
        } else {
            handler.removeCallbacks(cancel)
            handler.postDelayed(cancel, GRACE_MS)
            // A normal single press still changes the volume, without the volume panel.
            if (!pressed && !up && !down && !armed) adjust(context, code)
        }
        return true
    }

    private fun reset() {
        up = false
        down = false
        armed = false
        opened = false
        handler.removeCallbacks(fire)
        handler.removeCallbacks(cancel)
    }

    private fun adjust(context: Context, code: Int) {
        val am = context.getSystemService(AudioManager::class.java) ?: return
        val dir = if (code == KeyEvent.KEYCODE_VOLUME_UP) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        try {
            am.adjustSuggestedStreamVolume(dir, AudioManager.USE_DEFAULT_STREAM_TYPE, 0)
        } catch (_: Exception) {
        }
    }

    private fun openUnlock(context: Context) {
        try {
            context.startActivity(
                Intent(context, UnlockActivity::class.java)
                    .putExtra(UnlockActivity.EXTRA_MODE, UnlockActivity.MODE_EXIT)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        } catch (_: Exception) {
        }
    }
}

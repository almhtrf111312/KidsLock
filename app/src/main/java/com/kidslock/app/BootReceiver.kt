package com.kidslock.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!Prefs.isLocked(context)) return
        if (Kiosk.checkExpiry(context)) return
        Kiosk.startWatcher(context)
        Kiosk.bringBack(context)
    }
}

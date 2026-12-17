package com.kidslock.app

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/** Only purpose: while active, Android refuses to uninstall the app. */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        context.getString(R.string.admin_disable_warning)
}

package com.kidslock.app

import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.view.inputmethod.InputMethodManager

/** Rules shared by the accessibility service, the watcher and the screens. */
object Kiosk {

    /** System screens a child must still be able to see: incoming calls, emergency calls, permission prompts, share sheet. */
    private val ALWAYS_OK = setOf(
        "android",
        "com.android.incallui",
        "com.android.server.telecom",
        "com.android.phone",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.lbe.security.miui",
    )

    /** Status bar, notification shade, control center. */
    val SYSTEM_UI = setOf("com.android.systemui", "miui.systemui.plugin")

    @Volatile private var imeCache: Set<String> = emptySet()
    @Volatile private var imeCacheAt = 0L

    private fun imePackages(c: Context): Set<String> {
        val now = System.currentTimeMillis()
        if (now - imeCacheAt > 30_000L) {
            imeCache = try {
                val imm = c.getSystemService(InputMethodManager::class.java)
                imm?.enabledInputMethodList?.map { it.packageName }?.toSet() ?: emptySet()
            } catch (_: Exception) {
                emptySet()
            }
            imeCacheAt = now
        }
        return imeCache
    }

    fun isAllowed(c: Context, pkg: String): Boolean =
        pkg == c.packageName || pkg in ALWAYS_OK || pkg in Prefs.allowed(c) || pkg in imePackages(c)

    fun isSystemUi(pkg: String) = pkg in SYSTEM_UI

    fun homeIntent(): Intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

    fun isDefaultHome(c: Context): Boolean {
        val ri = c.packageManager.resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)
        return ri?.activityInfo?.packageName == c.packageName
    }

    /** Other launchers installed on the phone (the phone's normal home screen). */
    fun otherHomes(c: Context): List<ComponentName> =
        c.packageManager.queryIntentActivities(homeIntent(), 0)
            .map { it.activityInfo }
            .filter { it.packageName != c.packageName && it.packageName != "com.android.settings" }
            .map { ComponentName(it.packageName, it.name) }

    /** Remember the phone's own home screen while it is still the default one. */
    fun rememberCurrentHome(c: Context) {
        val ri = c.packageManager.resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY) ?: return
        val ai = ri.activityInfo ?: return
        if (ai.packageName == c.packageName || ai.packageName == "android" ||
            ai.packageName == "com.android.settings") return
        Prefs.setFallbackHome(c, ComponentName(ai.packageName, ai.name).flattenToString())
    }

    fun normalHome(c: Context): ComponentName? {
        val homes = otherHomes(c)
        val saved = Prefs.fallbackHome(c)?.let { ComponentName.unflattenFromString(it) }
        if (saved != null && homes.any { it.packageName == saved.packageName }) {
            return homes.firstOrNull { it == saved } ?: homes.first { it.packageName == saved.packageName }
        }
        return homes.firstOrNull()
    }

    /** Opens the phone's normal home screen. Returns false if none was found. */
    fun openNormalHome(c: Context): Boolean {
        val cn = normalHome(c) ?: return false
        return try {
            c.startActivity(
                homeIntent().setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    fun bringBack(c: Context) {
        try {
            c.startActivity(
                Intent(c, LauncherActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                )
            )
        } catch (_: Exception) {
        }
    }

    fun startWatcher(c: Context) {
        if (!Prefs.isLocked(c)) return
        if (!hasUsageAccess(c) || !Settings.canDrawOverlays(c)) return
        try {
            c.startForegroundService(Intent(c, WatchService::class.java))
        } catch (_: Exception) {
        }
    }

    fun stopWatcher(c: Context) {
        c.stopService(Intent(c, WatchService::class.java))
    }

    // ---- permission checks ----

    fun accessibilityEnabled(c: Context): Boolean {
        val flat = ComponentName(c, LockAccessibilityService::class.java).flattenToString()
        val list = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return list.split(':').any { it.equals(flat, ignoreCase = true) } ||
            list.split(':').any { it.equals("${c.packageName}/.LockAccessibilityService", ignoreCase = true) }
    }

    fun hasUsageAccess(c: Context): Boolean {
        val ops = c.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun ignoresBattery(c: Context): Boolean =
        c.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(c.packageName) == true

    fun adminComponent(c: Context) = ComponentName(c, AdminReceiver::class.java)

    fun adminActive(c: Context): Boolean =
        c.getSystemService(DevicePolicyManager::class.java)?.isAdminActive(adminComponent(c)) == true

    fun isXiaomi(): Boolean {
        val m = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
        return m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")
    }
}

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
    /** True while the kids list or the locked video is on screen. */
    @Volatile var kidsVisible = false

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

    fun isAllowed(c: Context, pkg: String): Boolean {
        if (pkg == c.packageName || pkg in ALWAYS_OK || pkg in imePackages(c)) return true
        // Links lock: only KidsLock. App lock: only the one chosen app.
        // Allowed-apps lock: the apps the parent ticked.
        return when (Prefs.lockMode(c)) {
            Prefs.MODE_APP -> pkg == Prefs.lockedApp(c)
            Prefs.MODE_LINKS -> false
            Prefs.MODE_ALLOWED -> pkg in Prefs.allowed(c)
            else -> pkg in Prefs.allowed(c) || pkg == Prefs.lockedApp(c)
        }
    }

    /** True when a lock timer was set and its time has passed. */
    fun lockExpired(c: Context): Boolean {
        val until = Prefs.lockUntil(c)
        return Prefs.isLocked(c) && until > 0L && System.currentTimeMillis() >= until
    }

    /** Ends a lock whose timer ran out. Returns true when it just ended the lock. */
    fun checkExpiry(c: Context): Boolean {
        if (!lockExpired(c)) return false
        stopLock(c)
        return true
    }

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

    // ---- KidsLock as home screen (only while locked) ----

    private fun homeAlias(c: Context) = ComponentName(c.packageName, "com.kidslock.app.KidsHome")

    fun homeEnabled(c: Context): Boolean =
        c.packageManager.getComponentEnabledSetting(homeAlias(c)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    fun setHomeEnabled(c: Context, on: Boolean) {
        try {
            c.packageManager.setComponentEnabledSetting(
                homeAlias(c),
                if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        } catch (_: Exception) {
        }
    }

    /** Ends the lock completely: no guard, no watcher, and KidsLock stops being a home screen. */
    fun stopLock(c: Context) {
        Prefs.setLocked(c, false)
        stopWatcher(c)
        setHomeEnabled(c, false)
    }

    /**
     * Opens the phone's normal home screen. Once the KidsLock home entry is off, a plain HOME
     * intent goes to the phone's own launcher. Returns false if nothing could be opened.
     */
    fun openNormalHome(c: Context): Boolean {
        if (!homeEnabled(c)) {
            try {
                c.startActivity(homeIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: Exception) {
            }
        }
        val cn = normalHome(c) ?: return false
        return try {
            c.startActivity(homeIntent().setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Exception) {
            false
        }
    }

    /** If the lock is still on, and the password screen is not open, put the child back inside the lock. */
    fun holdLock(c: Context) {
        if (!Prefs.isLocked(c) || UnlockActivity.visible) return
        val app = c.applicationContext
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (!Prefs.isLocked(app) || UnlockActivity.visible || kidsVisible) return@postDelayed
            bringBack(app)
        }, 400)
    }

    fun bringBack(c: Context) {
        if (Prefs.lockMode(c) == Prefs.MODE_APP) {
            val pkg = Prefs.lockedApp(c)
            val launch = pkg?.let { c.packageManager.getLaunchIntentForPackage(it) }
            if (launch != null) {
                try {
                    c.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                    return
                } catch (_: Exception) {
                }
            }
        }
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

package com.kidslock.app

import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable

data class AppEntry(val pkg: String, val label: String, val icon: Drawable)

object AppIcons {
    fun launchable(c: Context): List<ResolveInfo> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return c.packageManager.queryIntentActivities(i, 0)
    }

    /** One entry per package, sorted by name. */
    fun load(c: Context, onlyThese: Set<String>? = null): List<AppEntry> {
        val pm = c.packageManager
        val seen = HashSet<String>()
        val out = ArrayList<AppEntry>()
        for (ri in launchable(c)) {
            val pkg = ri.activityInfo.packageName
            if (pkg == c.packageName) continue
            if (onlyThese != null && pkg !in onlyThese) continue
            if (!seen.add(pkg)) continue
            out.add(AppEntry(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm)))
        }
        out.sortBy { it.label.lowercase() }
        return out
    }

    /** The readable name of a package, or null when it is not installed any more. */
    fun labelOf(c: Context, pkg: String): String? = try {
        val pm = c.packageManager
        @Suppress("DEPRECATION")
        val info = pm.getApplicationInfo(pkg, 0)
        pm.getApplicationLabel(info).toString()
    } catch (_: Exception) {
        null
    }
}

package com.kidslock.app

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

/**
 * The home screen while locked: only the apps the parent allowed.
 * While unlocked it just hands over to the phone's normal home screen.
 */
class LauncherActivity : AppCompatActivity() {

    private lateinit var grid: GridView
    private lateinit var warn: TextView
    private lateinit var empty: TextView
    private lateinit var parentBtn: View
    private var apps: List<AppEntry> = emptyList()
    private val io = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = vbox().apply { setPadding(dp(12), dp(24), dp(12), dp(12)) }
        warn = text("", 14f).apply {
            setTextColor(0xFFC62828.toInt())
            visibility = View.GONE
        }
        empty = text("ما في تطبيقات مسموحة بعد", 18f).apply {
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        grid = GridView(this).apply {
            numColumns = 4
            verticalSpacing = dp(16)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            setOnItemClickListener { _, _, pos, _ -> launch(apps[pos].pkg) }
        }
        // Safe way out for the parent if the phone switched the volume-key service off.
        parentBtn = button("ولي الأمر: فك القفل") {
            startActivity(Intent(this, UnlockActivity::class.java)
                .putExtra(UnlockActivity.EXTRA_MODE, UnlockActivity.MODE_EXIT))
        }.apply { visibility = View.GONE }
        root.addView(warn)
        root.addView(parentBtn)
        root.addView(empty)
        root.addView(grid, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!Prefs.isLocked(this@LauncherActivity)) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
                // locked: back does nothing
            }
        })
    }

    override fun onResume() {
        super.onResume()
        if (!Prefs.isLocked(this)) {
            if (Kiosk.openNormalHome(this)) {
                overridePendingTransition(0, 0)
                return
            }
            // No other home screen found: show every app.
            parentBtn.visibility = View.GONE
            loadApps(null)
            return
        }
        Kiosk.startWatcher(this)
        if (!Kiosk.accessibilityEnabled(this) || !LockAccessibilityService.connected) {
            warn.text = "تنبيه لولي الأمر: خدمة KidsLock بإمكانية الوصول مطفية، القفل ضعيف."
            warn.visibility = View.VISIBLE
            parentBtn.visibility = View.VISIBLE
        } else {
            warn.visibility = View.GONE
            parentBtn.visibility = View.GONE
        }
        loadApps(Prefs.allowed(this))
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    private fun loadApps(only: Set<String>?) {
        io.execute {
            val list = try { AppIcons.load(this, only) } catch (_: Exception) { emptyList() }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                apps = list
                empty.visibility = if (list.isEmpty() && only != null) View.VISIBLE else View.GONE
                if (only == null) {
                    warn.text = "القفل مطفي. افتح KidsLock - ولي الأمر لتشغيله."
                    warn.visibility = View.VISIBLE
                }
                grid.adapter = Adapter(list)
            }
        }
    }

    private fun launch(pkg: String) {
        if (Prefs.isLocked(this) && pkg !in Prefs.allowed(this)) return
        val i = packageManager.getLaunchIntentForPackage(pkg) ?: return
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(i)
        } catch (_: Exception) {
        }
    }

    private inner class Adapter(val list: List<AppEntry>) : BaseAdapter() {
        override fun getCount() = list.size
        override fun getItem(position: Int) = list[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val box = (convertView as? LinearLayout) ?: vbox().apply {
                gravity = Gravity.CENTER_HORIZONTAL
                addView(ImageView(context), LinearLayout.LayoutParams(dp(56), dp(56)))
                addView(TextView(context).apply {
                    gravity = Gravity.CENTER
                    maxLines = 2
                    textSize = 12f
                })
            }
            val e = list[position]
            (box.getChildAt(0) as ImageView).setImageDrawable(e.icon)
            (box.getChildAt(1) as TextView).text = e.label
            return box
        }
    }
}

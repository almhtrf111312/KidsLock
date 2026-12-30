package com.kidslock.app

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

/**
 * The kids home screen while locked: a title and the apps the parent allowed, never an empty page.
 * If it is ever opened while unlocked it hands over to the phone's own launcher and closes.
 */
class LauncherActivity : AppCompatActivity() {

    private lateinit var title: TextView
    private lateinit var videoStrip: HorizontalScrollView
    private lateinit var videoRow: LinearLayout
    private lateinit var grid: GridView
    private lateinit var warn: TextView
    private lateinit var info: TextView
    private lateinit var parentBtn: View
    private lateinit var offBox: LinearLayout
    private var apps: List<AppEntry> = emptyList()
    private val io = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = vbox().apply {
            setPadding(dp(16), dp(20), dp(16), dp(12))
            setBackgroundColor(kl(R.color.kl_bg))
        }
        title = text("KidsLock", 22f, true).apply {
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
        }
        videoRow = hbox().apply { setPadding(dp(4), dp(4), dp(4), dp(4)) }
        videoStrip = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = true
            visibility = View.GONE
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(kl(R.color.kl_surface))
            }
            addView(videoRow)
        }
        warn = text("", 14f).apply {
            setTextColor(kl(R.color.kl_danger))
            visibility = View.GONE
        }
        info = text("", 16f).apply { gravity = Gravity.CENTER }
        // Safe way out for the parent if the phone switched the volume-key service off.
        parentBtn = button("ولي الأمر: فك القفل") { openUnlock() }.quiet().apply { visibility = View.GONE }
        grid = GridView(this).apply {
            numColumns = 4
            verticalSpacing = dp(18)
            horizontalSpacing = dp(8)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            setOnItemClickListener { _, _, pos, _ -> launch(apps[pos].pkg) }
        }
        // Shown only if this screen is somehow open while the lock is off.
        offBox = vbox().apply {
            visibility = View.GONE
            addView(text("القفل مطفي", 18f, true))
            addView(button("الشاشة الرئيسية للهاتف") { goNormalHome() }.primary(), wide())
            addView(button("شاشة ولي الأمر") {
                startActivity(Intent(this@LauncherActivity, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            }.quiet(), wide())
        }
        root.addView(
            lockDots(0xFF9E9E9E.toInt()),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        root.addView(header("KidsLock", "الروابط والبرامج المسموحة فقط"))
        root.addView(title.apply { visibility = View.GONE })
        root.addView(videoStrip, wide())
        root.addView(warn)
        root.addView(parentBtn)
        root.addView(text("للخروج: اكبس الصوت فوق وتحت 5 ثواني، بعدين كلمة السر", 14f).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(8))
        })
        root.addView(info)
        root.addView(offBox)
        root.addView(grid, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!Prefs.isLocked(this@LauncherActivity)) finish()
                // locked: back does nothing
            }
        })
    }

    override fun onResume() {
        super.onResume()
        if (!Prefs.isLocked(this)) {
            showOff()
            // Make sure KidsLock is not left as the home screen, then step aside.
            Kiosk.setHomeEnabled(this, false)
            goNormalHome()
            return
        }
        offBox.visibility = View.GONE
        grid.visibility = View.VISIBLE
        title.text = "🔒 KidsLock"
        Kiosk.startWatcher(this)
        if (!Kiosk.accessibilityEnabled(this) || !LockAccessibilityService.connected) {
            warn.text = "تنبيه لولي الأمر: خدمة KidsLock بإمكانية الوصول مطفية، القفل ضعيف."
            warn.visibility = View.VISIBLE
            parentBtn.visibility = View.VISIBLE
        } else {
            warn.visibility = View.GONE
            parentBtn.visibility = View.GONE
        }
        showVideos(Prefs.lockedVideos(this))
        val allowed = Prefs.allowed(this)
        if (allowed.isEmpty()) {
            grid.visibility = View.GONE
            info.text = if (Prefs.lockedVideos(this).isEmpty()) {
                "ما في روابط ولا برامج. ولي الأمر: اكبس الصوت فوق وتحت 5 ثواني وضيف."
            } else {
                "اختار رابط من الشريط فوق."
            }
            info.visibility = View.VISIBLE
            return
        }
        grid.visibility = View.VISIBLE
        if (apps.isEmpty()) info.text = "عم حمّل التطبيقات…"
        info.visibility = View.VISIBLE
        io.execute {
            val list = try { AppIcons.load(this, allowed) } catch (_: Exception) { emptyList() }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                apps = list
                grid.adapter = Adapter(list)
                if (list.isEmpty()) {
                    info.text = "ما في تطبيقات مسموحة. ولي الأمر: اكبس الصوت فوق وتحت 5 ثواني وضيف تطبيقات."
                    info.visibility = View.VISIBLE
                    parentBtn.visibility = View.VISIBLE
                } else {
                    info.visibility = View.GONE
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // If the accessibility service is off, this screen still hears the volume keys.
        if (!LockAccessibilityService.connected && ExitHold.onKey(this, event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    private fun showVideos(ids: List<String>) {
        videoRow.removeAllViews()
        if (ids.isEmpty()) {
            videoStrip.visibility = View.GONE
            return
        }
        videoStrip.visibility = View.VISIBLE
        ids.forEachIndexed { index, id ->
            videoRow.addView(
                button("فيديو ${index + 1}") {
                    startActivity(
                        Intent(this, LockedVideoActivity::class.java)
                            .putExtra(LockedVideoActivity.EXTRA_ID, id)
                    )
                }.primary(),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(8)
                }
            )
        }
    }

    private fun showOff() {
        title.text = "KidsLock"
        warn.visibility = View.GONE
        parentBtn.visibility = View.GONE
        info.visibility = View.GONE
        grid.visibility = View.GONE
        videoStrip.visibility = View.GONE
        offBox.visibility = View.VISIBLE
    }

    private fun goNormalHome() {
        if (Kiosk.openNormalHome(this)) finish()
    }

    private fun openUnlock() {
        startActivity(Intent(this, UnlockActivity::class.java)
            .putExtra(UnlockActivity.EXTRA_MODE, UnlockActivity.MODE_EXIT))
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
                    setTextColor(kl(R.color.kl_text))
                    setPadding(dp(2), dp(6), dp(2), 0)
                })
            }
            val e = list[position]
            (box.getChildAt(0) as ImageView).setImageDrawable(e.icon)
            (box.getChildAt(1) as TextView).apply {
                text = e.label
                setTextColor(kl(R.color.kl_text))
            }
            return box
        }
    }
}

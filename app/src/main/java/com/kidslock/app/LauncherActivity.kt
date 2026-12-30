package com.kidslock.app

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

/**
 * The kids home screen while locked: the saved YouTube links and, in the allowed-apps mode,
 * the apps the parent ticked. If it is ever opened while unlocked it hands over to the
 * phone's own launcher and closes.
 */
class LauncherActivity : AppCompatActivity() {

    private lateinit var root: LinearLayout
    private var allApps: List<AppEntry>? = null
    private var loadingApps = false
    private val io = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = vbox().apply {
            setPadding(dp(16), dp(10), dp(16), dp(12))
            setBackgroundColor(kl(R.color.kl_bg))
        }
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!Prefs.isLocked(this@LauncherActivity)) finish()
                // locked: back does nothing
            }
        })
    }

    override fun onStart() {
        super.onStart()
        Kiosk.kidsVisible = true
    }

    override fun onStop() {
        Kiosk.kidsVisible = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (!Prefs.isLocked(this) || Kiosk.checkExpiry(this)) {
            // Make sure KidsLock is not left as the home screen, then step aside.
            Kiosk.setHomeEnabled(this, false)
            if (Kiosk.openNormalHome(this)) {
                finish()
                return
            }
            paintOff()
            return
        }
        // App lock stays inside the one chosen app. This list is not a way to change it.
        if (Prefs.lockMode(this) == Prefs.MODE_APP) {
            Kiosk.bringBack(this)
            finish()
            return
        }
        Kiosk.startWatcher(this)
        paintLocked()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Home, recents, or a swipe away must not leave the lock.
        Kiosk.holdLock(this)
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

    // ---------- locked screen ----------

    private fun paintLocked() {
        root.removeAllViews()
        // Each lock mode shows only what the parent locked: links, or the allowed apps.
        val mode = Prefs.lockMode(this)
        val videos = if (mode == Prefs.MODE_ALLOWED) emptyList() else Prefs.lockedVideos(this)
        val allowedApps = if (mode == Prefs.MODE_ALLOWED) Prefs.allowed(this) else emptySet()

        root.addView(lockDots(kl(R.color.kl_primary)))
        val sub = when {
            videos.isNotEmpty() && allowedApps.isNotEmpty() -> "اختار فيديو أو برنامج من تحت"
            videos.isNotEmpty() -> "اختار فيديو من تحت"
            allowedApps.isNotEmpty() -> "اختار برنامج من تحت"
            else -> "ما في شي للطفل لحد الآن"
        }
        root.addView(
            header("KidsLock", sub),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            }
        )

        if (!Kiosk.accessibilityEnabled(this) || !LockAccessibilityService.connected) {
            val warn = section().apply { setPadding(dp(14), dp(12), dp(14), dp(12)) }
            warn.addView(
                text("⚠️ تنبيه لولي الأمر: خدمة KidsLock بإمكانية الوصول مطفية، القفل ضعيف.", 14f, true)
                    .apply { setTextColor(kl(R.color.kl_danger)) }
            )
            warn.addView(button("ولي الأمر: فك القفل") { openUnlock() }.quiet(), wide())
            root.addView(warn, sectionGap())
        }

        val scroll = ScrollView(this)
        val list = vbox()
        if (videos.isNotEmpty()) {
            list.addView(cardTitle("🎬  الفيديوهات"), sectionGap())
            videos.forEach { item -> list.addView(videoCard(item), sectionGap()) }
        }
        if (allowedApps.isNotEmpty()) {
            list.addView(cardTitle("📱  البرامج المسموحة"), sectionGap())
            list.addView(appsCard(allowedApps), sectionGap())
        }
        if (videos.isEmpty() && allowedApps.isEmpty()) {
            list.addView(
                muted("ما في روابط. ولي الأمر: اكبس الصوت فوق وتحت 5 ثواني وضيف.", 15f)
                    .apply { gravity = Gravity.CENTER }
            )
        }
        scroll.addView(list)
        root.addView(
            scroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(6) }
        )
        root.addView(
            text("🔒 للخروج: اكبس الصوت فوق وتحت 5 ثواني، بعدين كلمة السر", 13f)
                .apply {
                    gravity = Gravity.CENTER
                    setTextColor(kl(R.color.kl_muted))
                },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        )
    }

    private fun videoCard(item: LockedVideo): LinearLayout {
        val card = section().apply {
            setPadding(dp(10), dp(10), dp(14), dp(10))
            setOnClickListener {
                startActivity(
                    Intent(this@LauncherActivity, LockedVideoActivity::class.java)
                        .putExtra(LockedVideoActivity.EXTRA_ID, item.id)
                )
            }
        }
        val row = hbox()
        val thumb = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(kl(R.color.kl_surface_alt))
            }
            clipToOutline = true
        }
        Thumbs.into(thumb, item.id)
        row.addView(thumb, LinearLayout.LayoutParams(dp(124), dp(70)))
        val col = vbox().apply {
            setPadding(dp(12), 0, 0, 0)
            addView(text(item.name, 16f, true))
            addView(muted("▶ اضغط للتشغيل", 12.5f))
        }
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(row)
        return card
    }

    private fun appsCard(allowed: Set<String>): LinearLayout {
        val card = section()
        val apps = allApps
        if (apps == null) {
            card.addView(muted("عم أحضّر البرامج…"))
            if (Prefs.lockMode(this) == Prefs.MODE_ALLOWED) loadApps()
            return card
        }
        val entries = apps.filter { it.pkg in allowed }
        if (entries.isEmpty()) {
            card.addView(muted("البرامج المختارة مش موجودة على الجهاز."))
            return card
        }
        entries.chunked(4).forEach { chunk ->
            val row = hbox().apply { setPadding(0, dp(4), 0, dp(4)) }
            chunk.forEach { e ->
                val cell = vbox().apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPadding(dp(4), dp(8), dp(4), dp(8))
                    setOnClickListener { launch(e.pkg) }
                    addView(
                        ImageView(this@LauncherActivity).apply { setImageDrawable(e.icon) },
                        LinearLayout.LayoutParams(dp(56), dp(56))
                    )
                    addView(TextView(this@LauncherActivity).apply {
                        text = e.label
                        gravity = Gravity.CENTER
                        maxLines = 2
                        textSize = 12f
                        setTextColor(kl(R.color.kl_text))
                        setPadding(dp(2), dp(6), dp(2), 0)
                    })
                }
                row.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            repeat(4 - chunk.size) {
                row.addView(View(this), LinearLayout.LayoutParams(0, dp(1), 1f))
            }
            card.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        return card
    }

    private fun loadApps() {
        if (loadingApps) return
        loadingApps = true
        io.execute {
            val apps = try { AppIcons.load(this) } catch (_: Exception) { emptyList() }
            runOnUiThread {
                loadingApps = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                allApps = apps
                if (Prefs.isLocked(this@LauncherActivity)) paintLocked()
            }
        }
    }

    private fun paintOff() {
        root.removeAllViews()
        root.addView(lockDots(kl(R.color.kl_muted)))
        root.addView(
            header("KidsLock", "القفل مطفي"),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            }
        )
        val card = section()
        card.addView(cardTitle("القفل مطفي"))
        card.addView(muted("KidsLock مش شغّال دلوقتي."))
        card.addView(button("الشاشة الرئيسية للهاتف") { goNormalHome() }.primary(), wide())
        card.addView(button("شاشة ولي الأمر") {
            startActivity(Intent(this@LauncherActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        }.quiet(), wide())
        root.addView(card, sectionGap())
    }

    private fun goNormalHome() {
        if (Kiosk.openNormalHome(this)) finish()
    }

    private fun openUnlock() {
        startActivity(
            Intent(this, UnlockActivity::class.java)
                .putExtra(UnlockActivity.EXTRA_MODE, UnlockActivity.MODE_EXIT)
        )
    }

    private fun launch(pkg: String) {
        if (Prefs.isLocked(this) && !Kiosk.isAllowed(this, pkg)) return
        val i = packageManager.getLaunchIntentForPackage(pkg) ?: return
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(i)
        } catch (_: Exception) {
        }
    }
}

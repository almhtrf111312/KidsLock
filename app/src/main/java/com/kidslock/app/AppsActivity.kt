package com.kidslock.app

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

/**
 * Parent picks the one app the child stays inside, or (allowed mode) the apps the child may open.
 * A second tap on the same app clears it.
 */
class AppsActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ALLOWED = "pick_allowed"
    }

    private val io = Executors.newSingleThreadExecutor()
    private var allowedMode = false
    private var chosen: String? = null
    private var allowed: MutableSet<String> = HashSet()
    private var all: List<AppEntry> = emptyList()
    private var shown: List<AppEntry> = emptyList()
    private var loading = true
    private lateinit var status: TextView
    private lateinit var list: ListView
    private lateinit var adapter: Adapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!MainActivity.parentOk) {
            finish()
            return
        }
        allowedMode = intent.getBooleanExtra(EXTRA_ALLOWED, false)
        chosen = Prefs.lockedApp(this)
        allowed = Prefs.allowed(this).toMutableSet()

        val root = vbox().apply {
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(kl(R.color.kl_bg))
        }
        val head = header(
            if (allowedMode) "✅ البرامج المسموحة" else "📱 برنامج واحد",
            if (allowedMode) "اختار البرامج اللي الطفل يقدر يستخدمها. اكبس البرنامج يضيفه أو يشيله."
            else "الطفل بيضل جوّا هالبرنامج، وما بيقدر يرجع يغيّره."
        )
        val search = field("دوّر على برنامج…").apply { setSingleLine() }
        status = muted("")
        list = ListView(this).apply {
            divider = null
            clipToOutline = true
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(kl(R.color.kl_surface))
                setStroke(dp(1), kl(R.color.kl_outline))
            }
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        adapter = Adapter()
        list.adapter = adapter
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = filter(s?.toString().orEmpty())
        })

        root.addView(head)
        root.addView(search, wide())
        root.addView(status, wide())
        root.addView(
            list,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(6) }
        )
        root.addView(button("تم", { finish() }).primary(), wide())
        setContentView(root)
        paintStatus()

        io.execute {
            val apps = try { AppIcons.load(this) } catch (_: Exception) { emptyList() }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                all = apps
                loading = false
                filter(search.text?.toString().orEmpty())
            }
        }
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    private fun filter(query: String) {
        val needle = query.trim().lowercase()
        shown = if (needle.isEmpty()) all else all.filter {
            it.label.lowercase().contains(needle) || it.pkg.lowercase().contains(needle)
        }
        adapter.notifyDataSetChanged()
        paintStatus()
    }

    private fun paintStatus() {
        if (loading) {
            status.text = "عم حمّل البرامج…"
            return
        }
        status.text = if (allowedMode) {
            val names = allowed.mapNotNull { AppIcons.labelOf(this, it) }.sorted().take(4).joinToString("، ")
            when {
                allowed.isEmpty() -> "ما في برامج مختارة. اكبس برنامج واحد أو أكتر."
                names.isEmpty() -> "المختار: ${allowed.size} برنامج."
                else -> "المختار: ${allowed.size} — $names${if (allowed.size > 4) "…" else ""}. كبسة تانية بتشيل الاختيار."
            }
        } else {
            val name = chosen?.let { AppIcons.labelOf(this, it) ?: it }
            if (name == null) "ما في برنامج مختار. اكبس برنامج واحد."
            else "البرنامج المختار: $name. كبسة تانية بتشيله."
        }
    }

    private inner class Adapter : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = (convertView as? LinearLayout) ?: hbox().apply {
                setPadding(dp(10), dp(8), dp(10), dp(8))
                minimumHeight = dp(60)
                addView(ImageView(context), LinearLayout.LayoutParams(dp(42), dp(42)))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), 0, dp(8), 0)
                    addView(TextView(context).apply {
                        textSize = 16f
                        setTextColor(kl(R.color.kl_text))
                    })
                    addView(TextView(context).apply {
                        textSize = 11.5f
                        setTextColor(kl(R.color.kl_muted))
                    })
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(TextView(context).apply {
                    textSize = 20f
                    gravity = Gravity.CENTER
                    minWidth = dp(32)
                })
            }
            val e = shown[position]
            (row.getChildAt(0) as ImageView).setImageDrawable(e.icon)
            val col = row.getChildAt(1) as LinearLayout
            (col.getChildAt(0) as TextView).text = e.label
            (col.getChildAt(1) as TextView).text = e.pkg
            val mark = row.getChildAt(2) as TextView
            val picked = if (allowedMode) e.pkg in allowed else e.pkg == chosen
            mark.text = if (allowedMode) (if (picked) "☑" else "☐") else (if (picked) "✓" else "")
            mark.setTextColor(kl(if (picked) R.color.kl_primary else R.color.kl_muted))
            row.background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                if (picked) setColor(kl(R.color.kl_surface_alt))
            }
            row.setOnClickListener {
                if (allowedMode) {
                    if (!allowed.add(e.pkg)) allowed.remove(e.pkg)
                    Prefs.setAllowed(this@AppsActivity, allowed.toSet())
                } else {
                    chosen = if (chosen == e.pkg) null else e.pkg
                    Prefs.setLockedApp(this@AppsActivity, chosen)
                }
                paintStatus()
                notifyDataSetChanged()
            }
            return row
        }
    }
}

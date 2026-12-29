package com.kidslock.app

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

/** Parent picks which apps the child may open. Saved on every tick. */
class AppsActivity : AppCompatActivity() {

    private val io = Executors.newSingleThreadExecutor()
    private val chosen = HashSet<String>()
    private var list: List<AppEntry> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!MainActivity.parentOk) {
            finish()
            return
        }
        chosen.addAll(Prefs.allowed(this))
        val root = vbox().apply {
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(kl(R.color.kl_bg))
        }
        val status = muted("عم حمّل التطبيقات…")
        val lv = ListView(this).apply {
            divider = null
            setBackgroundColor(kl(R.color.kl_surface))
        }
        root.addView(status)
        root.addView(lv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(8) })
        setContentView(root)

        io.execute {
            val apps = try { AppIcons.load(this) } catch (_: Exception) { emptyList() }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                list = apps
                status.text = "علّم التطبيقات اللي بيقدر الطفل يفتحها"
                lv.adapter = Adapter()
            }
        }
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    private fun toggle(pkg: String, on: Boolean) {
        if (on) chosen.add(pkg) else chosen.remove(pkg)
        Prefs.setAllowed(this, chosen)
    }

    private inner class Adapter : BaseAdapter() {
        override fun getCount() = list.size
        override fun getItem(position: Int) = list[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val row = (convertView as? LinearLayout) ?: hbox().apply {
                setPadding(dp(12), dp(10), dp(12), dp(10))
                minimumHeight = dp(56)
                addView(ImageView(context), LinearLayout.LayoutParams(dp(40), dp(40)))
                addView(TextView(context).apply {
                    textSize = 16f
                    setTextColor(kl(R.color.kl_text))
                    setPadding(dp(12), 0, dp(12), 0)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(CheckBox(context).apply { isClickable = false; isFocusable = false })
            }
            val e = list[position]
            (row.getChildAt(0) as ImageView).setImageDrawable(e.icon)
            (row.getChildAt(1) as TextView).apply {
                text = e.label
                setTextColor(kl(R.color.kl_text))
            }
            val cb = row.getChildAt(2) as CheckBox
            cb.isChecked = e.pkg in chosen
            row.setOnClickListener {
                val now = e.pkg !in chosen
                toggle(e.pkg, now)
                cb.isChecked = now
            }
            return row
        }
    }
}

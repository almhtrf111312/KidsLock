package com.kidslock.app

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

/** Parent picks the one app the child stays inside. A second tap on the same app clears it. */
class AppsActivity : AppCompatActivity() {

    private val io = Executors.newSingleThreadExecutor()
    private var chosen: String? = null
    private var list: List<AppEntry> = emptyList()
    private lateinit var status: TextView
    private lateinit var adapter: Adapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!MainActivity.parentOk) {
            finish()
            return
        }
        chosen = Prefs.lockedApp(this)
        val root = vbox().apply {
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(kl(R.color.kl_bg))
        }
        status = muted("عم حمّل التطبيقات…")
        val lv = ListView(this).apply {
            divider = null
            setBackgroundColor(kl(R.color.kl_surface))
        }
        adapter = Adapter()
        root.addView(header("برنامج واحد", "الطفل بيضل جوّا هالبرنامج، وما بيقدر يرجع يغيّره."))
        root.addView(status, wide())
        root.addView(lv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(8) })
        setContentView(root)

        io.execute {
            val apps = try { AppIcons.load(this) } catch (_: Exception) { emptyList() }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                list = apps
                paintStatus()
                lv.adapter = adapter
            }
        }
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    private fun paintStatus() {
        val name = list.firstOrNull { it.pkg == chosen }?.label
        status.text = if (name == null) "ما في برنامج مختار. اكبس برنامج واحد."
        else "البرنامج المختار: $name. كبسة تانية على نفس البرنامج بتشيله."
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
                addView(TextView(context).apply {
                    textSize = 14f
                    setTextColor(kl(R.color.kl_primary))
                })
            }
            val e = list[position]
            (row.getChildAt(0) as ImageView).setImageDrawable(e.icon)
            (row.getChildAt(1) as TextView).apply {
                text = e.label
                setTextColor(kl(R.color.kl_text))
            }
            (row.getChildAt(2) as TextView).text = if (e.pkg == chosen) "مختار" else ""
            row.setOnClickListener {
                chosen = if (chosen == e.pkg) null else e.pkg
                Prefs.setLockedApp(this@AppsActivity, chosen)
                paintStatus()
                notifyDataSetChanged()
            }
            return row
        }
    }
}

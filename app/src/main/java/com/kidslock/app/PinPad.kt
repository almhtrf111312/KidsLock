package com.kidslock.app

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Parent password panel: a full screen with spaced number keys near the hand.
 * The password is digits only. This is a panel, not a text window.
 */
class PinPad(
    private val context: Context,
    title: String,
    subtitle: String,
    confirmLabel: String,
    showBack: Boolean,
    onBack: () -> Unit,
    private val onConfirm: (CharArray) -> Unit,
    extra: View? = null,
) {
    private val digits = StringBuilder()
    private val dots: TextView
    val message: TextView
    val root: LinearLayout

    init {
        dots = context.text("○  ○  ○  ○", 28f, true).apply {
            gravity = Gravity.CENTER
            setTextColor(context.kl(R.color.kl_primary))
            setPadding(0, context.dp(8), 0, context.dp(8))
        }
        message = context.muted("").apply { gravity = Gravity.CENTER }
        val keys = context.vbox().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(context.dp(8), context.dp(8), context.dp(8), context.dp(12))
        }
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("حذف", "0", confirmLabel),
        )
        for (row in rows) {
            val line = context.hbox().apply { gravity = Gravity.CENTER }
            for (label in row) {
                line.addView(key(label), LinearLayout.LayoutParams(0, context.dp(72), 1f).apply {
                    marginStart = context.dp(10)
                    marginEnd = context.dp(10)
                    topMargin = context.dp(10)
                    bottomMargin = context.dp(10)
                })
            }
            keys.addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        root = context.vbox().apply {
            setBackgroundColor(context.kl(R.color.kl_bg))
            setPadding(context.dp(16), context.dp(20), context.dp(16), context.dp(12))
            addView(context.header(title, subtitle), context.sectionGap())
            addView(dots, context.wide())
            addView(message, context.wide())
            addView(View(context), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(keys, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            if (extra != null) addView(extra, context.wide())
            if (showBack) addView(context.button("رجوع", onBack).quiet(), context.wide())
        }
    }

    fun clear() {
        digits.clear()
        paintDots()
    }

    private fun key(label: String): TextView =
        TextView(context).apply {
            text = label
            textSize = if (label.length == 1) 26f else 16f
            gravity = Gravity.CENTER
            setTextColor(context.kl(if (label == "فتح" || label == "حفظ" || label == "متابعة") R.color.kl_on_primary else R.color.kl_primary))
            background = GradientDrawable().apply {
                cornerRadius = context.dp(22).toFloat()
                setColor(context.kl(if (label == "فتح" || label == "حفظ" || label == "متابعة") R.color.kl_primary else R.color.kl_surface))
                setStroke(context.dp(1), context.kl(R.color.kl_primary))
            }
            setOnClickListener { tap(label) }
        }

    private fun tap(label: String) {
        when (label) {
            "حذف" -> if (digits.isNotEmpty()) digits.deleteCharAt(digits.length - 1)
            "فتح", "حفظ", "متابعة" -> {
                if (digits.length < 4) {
                    message.text = "كلمة السر 4 أرقام أو أكتر"
                    return
                }
                val chars = CharArray(digits.length) { digits[it] }
                onConfirm(chars)
                chars.fill('\u0000')
                return
            }
            else -> if (digits.length < 8) digits.append(label)
        }
        paintDots()
    }

    private fun paintDots() {
        val shown = if (digits.isEmpty()) 4 else digits.length
        dots.text = (1..shown).joinToString("  ") { if (it <= digits.length) "●" else "○" }
    }
}

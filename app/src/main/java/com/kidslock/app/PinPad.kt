package com.kidslock.app

import android.content.Context
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton

/**
 * Parent password panel: a full screen with spaced number keys near the hand.
 * The password is digits only. This is a panel, not a text window.
 */
class PinPad(
    private val context: Context,
    title: String,
    subtitle: String,
    private val confirmLabel: String,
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
        dots = context.text("○  ○  ○  ○", 22f, true).apply {
            gravity = Gravity.CENTER
            setTextColor(context.kl(R.color.kl_primary))
            setPadding(0, context.dp(10), 0, context.dp(6))
        }
        message = context.muted("").apply { gravity = Gravity.CENTER }
        val keys = context.vbox().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(context.dp(2), context.dp(4), context.dp(2), context.dp(8))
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
                line.addView(key(label), LinearLayout.LayoutParams(0, context.dp(64), 1f).apply {
                    marginStart = context.dp(6)
                    marginEnd = context.dp(6)
                    topMargin = context.dp(5)
                    bottomMargin = context.dp(5)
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

    private fun key(label: String): MaterialButton {
        val confirm = label == confirmLabel
        val b = context.button(label) { tap(label) }.apply {
            cornerRadius = context.dp(20)
            textSize = if (label.length == 1) 24f else 15f
            minHeight = context.dp(64)
            setPadding(context.dp(4), 0, context.dp(4), 0)
        }
        return if (confirm) {
            b.primary()
        } else {
            b.quiet().apply {
                backgroundTintList = ColorStateList.valueOf(context.kl(R.color.kl_surface))
            }
        }
    }

    private fun tap(label: String) {
        when (label) {
            "حذف" -> if (digits.isNotEmpty()) digits.deleteCharAt(digits.length - 1)
            confirmLabel -> {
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
        val slots = maxOf(4, digits.length)
        dots.text = (1..slots).joinToString("  ") { if (it <= digits.length) "●" else "○" }
    }
}

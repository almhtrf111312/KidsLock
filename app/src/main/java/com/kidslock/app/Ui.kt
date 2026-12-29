package com.kidslock.app

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Tiny helpers to build plain screens in code (looks are not important here). */
fun Context.dp(v: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

fun Context.text(s: CharSequence, sizeSp: Float = 16f, bold: Boolean = false): TextView =
    TextView(this).apply {
        text = s
        textSize = sizeSp
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(6), 0, dp(6))
    }

fun Context.button(s: CharSequence, onClick: () -> Unit): Button =
    Button(this).apply {
        text = s
        isAllCaps = false
        setOnClickListener { onClick() }
    }

fun Context.vbox(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.START
}

fun Context.hbox(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

/** Three small dots in the corner. They only show that the lock screen is open. They are not a button. */
fun Context.lockDots(color: Int): LinearLayout = hbox().apply {
    gravity = Gravity.END
    isClickable = false
    isFocusable = false
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    repeat(3) {
        addView(
            View(this@lockDots).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                }
            },
            LinearLayout.LayoutParams(dp(5), dp(5)).apply { marginStart = dp(4) }
        )
    }
}

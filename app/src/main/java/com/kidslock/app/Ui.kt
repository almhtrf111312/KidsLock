package com.kidslock.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton

/** Tiny helpers for stock Android screens: rounded cards, soft shadows, 48dp buttons. */
fun Context.dp(v: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

fun Context.kl(id: Int): Int = ContextCompat.getColor(this, id)

fun Context.text(s: CharSequence, sizeSp: Float = 16f, bold: Boolean = false): TextView =
    TextView(this).apply {
        text = s
        textSize = sizeSp
        setTextColor(kl(R.color.kl_text))
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(4))
        setLineSpacing(0f, 1.15f)
    }

fun Context.muted(s: CharSequence, sizeSp: Float = 13.5f): TextView =
    text(s, sizeSp).apply { setTextColor(kl(R.color.kl_muted)) }

/** Bold blue heading at the top of a card. */
fun Context.cardTitle(s: CharSequence): TextView =
    text(s, 16.5f, true).apply { setTextColor(kl(R.color.kl_primary)) }

fun Context.button(s: CharSequence, onClick: () -> Unit): MaterialButton =
    MaterialButton(this).apply {
        text = s
        isAllCaps = false
        minHeight = dp(48)
        insetTop = 0
        insetBottom = 0
        cornerRadius = dp(16)
        textSize = 15f
        setOnClickListener { onClick() }
    }

fun MaterialButton.primary(): MaterialButton = apply {
    backgroundTintList = ColorStateList.valueOf(context.kl(R.color.kl_primary))
    setTextColor(context.kl(R.color.kl_on_primary))
    strokeWidth = 0
}

fun MaterialButton.quiet(): MaterialButton = apply {
    backgroundTintList = ColorStateList.valueOf(context.kl(R.color.kl_surface_alt))
    setTextColor(context.kl(R.color.kl_primary))
    strokeColor = ColorStateList.valueOf(context.kl(R.color.kl_primary))
    strokeWidth = context.dp(1)
}

fun MaterialButton.danger(): MaterialButton = apply {
    backgroundTintList = ColorStateList.valueOf(context.kl(R.color.kl_surface_alt))
    setTextColor(context.kl(R.color.kl_danger))
    strokeColor = ColorStateList.valueOf(context.kl(R.color.kl_danger))
    strokeWidth = context.dp(1)
}

/** Compact button for list rows (delete, open). */
fun MaterialButton.small(): MaterialButton = apply {
    minWidth = 0
    minHeight = context.dp(38)
    cornerRadius = context.dp(12)
    textSize = 13f
    setPadding(context.dp(10), 0, context.dp(10), 0)
}

/** Dark player bar: light label, no filled block that covers the video. */
fun Context.barButton(s: CharSequence, onClick: () -> Unit): MaterialButton =
    button(s, onClick).apply {
        backgroundTintList = ColorStateList.valueOf(0xCC1E3A5F.toInt())
        setTextColor(0xFFFFFFFF.toInt())
        strokeColor = ColorStateList.valueOf(0x66FFFFFF)
        strokeWidth = dp(1)
        cornerRadius = dp(14)
        textSize = 14f
    }

fun Context.field(hint: String): EditText =
    EditText(this).apply {
        this.hint = hint
        textSize = 16f
        setTextColor(kl(R.color.kl_text))
        setHintTextColor(kl(R.color.kl_muted))
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(kl(R.color.kl_surface_alt))
            setStroke(dp(1), kl(R.color.kl_outline))
        }
    }

fun Context.vbox(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.START
}

fun Context.hbox(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

fun Context.section(): LinearLayout = vbox().apply {
    background = GradientDrawable().apply {
        cornerRadius = dp(22).toFloat()
        setColor(kl(R.color.kl_surface))
        setStroke(dp(1), kl(R.color.kl_outline))
    }
    elevation = dp(2).toFloat()
    setPadding(dp(16), dp(14), dp(16), dp(14))
}

/** Rounded pill label, used for status badges. */
fun Context.pill(s: CharSequence, bg: Int, fg: Int): TextView =
    TextView(this).apply {
        text = s
        textSize = 12.5f
        setTextColor(fg)
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(dp(12), dp(5), dp(12), dp(5))
        background = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(bg)
        }
    }

/** Blue gradient card with a title, a subtitle and an optional status pill. */
fun Context.header(title: String, subtitle: String, badge: String? = null): LinearLayout = vbox().apply {
    background = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(kl(R.color.kl_header), kl(R.color.kl_header_end))
    ).apply {
        cornerRadius = dp(24).toFloat()
    }
    setPadding(dp(18), dp(18), dp(18), dp(18))
    addView(text(title, 22f, true).apply { setTextColor(0xFFFFFFFF.toInt()) })
    addView(text(subtitle, 14f).apply { setTextColor(0xFFDCEBFF.toInt()) })
    if (!badge.isNullOrEmpty()) {
        addView(
            pill(badge, 0x33FFFFFF, 0xFFFFFFFF.toInt()),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
            }
        )
    }
}

fun Context.wide(): LinearLayout.LayoutParams =
    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
        topMargin = dp(8)
    }

fun Context.sectionGap(): LinearLayout.LayoutParams =
    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
        topMargin = dp(12)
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

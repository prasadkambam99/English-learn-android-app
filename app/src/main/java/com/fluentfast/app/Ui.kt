package com.fluentfast.app

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

object Colors {
    val BG = 0xFFF4F6FB.toInt()
    val CARD = 0xFFFFFFFF.toInt()
    val TEXT = 0xFF1B1F2A.toInt()
    val SUB = 0xFF667085.toInt()
    val PRIMARY = 0xFF4F46E5.toInt()
    val PRIMARY_SOFT = 0xFFEEF0FF.toInt()
    val GREEN = 0xFF15803D.toInt()
    val GREEN_SOFT = 0xFFE7F7EC.toInt()
    val RED = 0xFFDC2626.toInt()
    val RED_SOFT = 0xFFFDECEC.toInt()
    val ORANGE = 0xFFC2410C.toInt()
    val ORANGE_SOFT = 0xFFFFF1E6.toInt()
    val BORDER = 0xFFE4E7EC.toInt()
    val WHITE = 0xFFFFFFFF.toInt()
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.roundRect(color: Int, radiusDp: Int, strokeColor: Int? = null): GradientDrawable {
    val d = GradientDrawable()
    d.setColor(color)
    d.cornerRadius = dp(radiusDp).toFloat()
    if (strokeColor != null) d.setStroke(dp(1), strokeColor)
    return d
}

fun Context.label(
    value: String,
    sizeSp: Float = 16f,
    color: Int = Colors.TEXT,
    bold: Boolean = false
): TextView {
    val t = TextView(this)
    t.text = value
    t.textSize = sizeSp
    t.setTextColor(color)
    if (bold) t.typeface = Typeface.DEFAULT_BOLD
    t.setLineSpacing(0f, 1.15f)
    return t
}

fun Context.button(value: String, bg: Int, fg: Int, onClick: (View) -> Unit): TextView {
    val t = TextView(this)
    t.text = value
    t.textSize = 16f
    t.setTextColor(fg)
    t.typeface = Typeface.DEFAULT_BOLD
    t.gravity = Gravity.CENTER
    t.setPadding(dp(16), dp(14), dp(16), dp(14))
    t.background = RippleDrawable(ColorStateList.valueOf(0x22000000), roundRect(bg, 14), null)
    t.isClickable = true
    t.isFocusable = true
    t.setOnClickListener { v -> onClick(v) }
    return t
}

fun Context.card(bg: Int = Colors.CARD): LinearLayout {
    val l = LinearLayout(this)
    l.orientation = LinearLayout.VERTICAL
    l.setPadding(dp(18), dp(16), dp(18), dp(16))
    l.background = roundRect(bg, 18, if (bg == Colors.CARD) Colors.BORDER else null)
    return l
}

fun Context.vlp(topDp: Int = 0): LinearLayout.LayoutParams {
    val p = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )
    p.topMargin = dp(topDp)
    return p
}

fun Context.weightLp(leftDp: Int = 0): LinearLayout.LayoutParams {
    val p = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    p.leftMargin = dp(leftDp)
    return p
}

@Suppress("DEPRECATION")
fun Activity.styleWindow() {
    window.statusBarColor = Colors.BG
    window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
}

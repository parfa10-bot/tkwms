package com.inboundguard

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

internal const val MATCH = -1 // ViewGroup.LayoutParams.MATCH_PARENT
internal const val WRAP = -2  // ViewGroup.LayoutParams.WRAP_CONTENT

internal object Palette {
    val PANEL = Color.parseColor("#F2121A24")
    val ALERT = Color.parseColor("#F24A0E0E")
    val BOX = Color.parseColor("#FF1E2733")
    val KEY = Color.parseColor("#FF2E3B4E")
    val GREY = Color.parseColor("#FF55606E")
    val MUTED = Color.parseColor("#FFB0BEC5")
    val BLUE = Color.parseColor("#FF1565C0")
    val GREEN = Color.parseColor("#FF2E7D32")
    val RED = Color.parseColor("#FFC62828")
    val ORANGE = Color.parseColor("#FFE65100")
    val AMBER = Color.parseColor("#FFFFB300")
}

internal fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

private fun Context.systemDimen(name: String): Int {
    val id = resources.getIdentifier(name, "dimen", "android")
    return if (id > 0) resources.getDimensionPixelSize(id) else 0
}

internal fun Context.statusBarPx(): Int = systemDimen("status_bar_height")
internal fun Context.navBarPx(): Int = systemDimen("navigation_bar_height")

internal fun rounded(color: Int, radiusPx: Float) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radiusPx
}

internal fun Context.label(
    text: CharSequence,
    sizeSp: Float = 16f,
    bold: Boolean = false,
    color: Int = Color.WHITE,
): TextView = TextView(this).apply {
    this.text = text
    textSize = sizeSp
    setTextColor(color)
    if (bold) setTypeface(typeface, Typeface.BOLD)
}

internal fun Context.bigButton(
    text: CharSequence,
    color: Int,
    sizeSp: Float = 20f,
    onClick: () -> Unit,
): Button = Button(this).apply {
    this.text = text
    textSize = sizeSp
    isAllCaps = false
    setTextColor(Color.WHITE)
    background = rounded(color, dp(10).toFloat())
    minHeight = dp(56)
    setOnClickListener { onClick() }
}

internal fun Context.column(padDp: Int = 16): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    val p = dp(padDp)
    setPadding(p, p, p, p)
}

internal fun lp(w: Int, h: Int, weight: Float = 0f, topMarginPx: Int = 0) =
    LinearLayout.LayoutParams(w, h, weight).apply { topMargin = topMarginPx }

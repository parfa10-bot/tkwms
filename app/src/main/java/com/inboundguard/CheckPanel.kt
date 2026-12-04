package com.inboundguard

import android.content.Context
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Full-screen quantity check:
 *  1. ENTER    – user types the quantity a second time on a large keypad.
 *  2. MISMATCH – shown if it differs from the quantity on the WMS screen.
 *  3. CONFIRM  – "Receive 24 into container Y?" The Yes button sits on the opposite
 *                side of the screen from the WMS Confirm button and the keypad OK key,
 *                and only becomes active after a short pause, so fast repeated
 *                tapping cannot pass through.
 */
class CheckPanel(
    private val ctx: Context,
    private val screenQty: String,
    private val goods: String,
    private val container: String,
    private val yesAtTop: Boolean,
    private val listener: Listener,
) {
    interface Listener {
        fun onApproved()
        fun onCancelled()
        fun onMismatch(typed: String)
    }

    private enum class Stage { ENTER, MISMATCH, CONFIRM }

    val view: FrameLayout = FrameLayout(ctx).apply {
        setBackgroundColor(Palette.PANEL)
        isClickable = true // swallow touches so nothing reaches the WMS app underneath
        setPadding(0, ctx.statusBarPx(), 0, ctx.navBarPx())
    }

    private val typed = StringBuilder()
    private var stage = Stage.ENTER
    private var display: TextView? = null
    private var yesArmed = false

    init {
        showEnter()
    }

    private fun header(col: LinearLayout, title: String, withCancel: Boolean) {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(ctx.label(title, 22f, bold = true), LinearLayout.LayoutParams(0, WRAP, 1f))
        if (withCancel) {
            row.addView(
                ctx.bigButton(ctx.getString(R.string.cancel), Palette.GREY, 16f) { listener.onCancelled() },
                LinearLayout.LayoutParams(WRAP, WRAP),
            )
        }
        col.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun info(col: LinearLayout) {
        if (goods.isNotBlank()) {
            col.addView(
                ctx.label(ctx.getString(R.string.goods_label) + ": " + goods, 14f, color = Palette.MUTED),
                lp(MATCH, WRAP, topMarginPx = ctx.dp(8)),
            )
        }
        if (container.isNotBlank()) {
            col.addView(
                ctx.label(ctx.getString(R.string.container_label) + ": " + container, 14f, color = Palette.MUTED),
                lp(MATCH, WRAP),
            )
        }
    }

    private fun showEnter() {
        stage = Stage.ENTER
        typed.setLength(0)
        view.removeAllViews()
        view.setBackgroundColor(Palette.PANEL)

        val col = ctx.column()
        header(col, ctx.getString(R.string.check_title), withCancel = true)
        info(col)
        col.addView(ctx.label(ctx.getString(R.string.type_again), 18f), lp(MATCH, WRAP, topMarginPx = ctx.dp(16)))
        val d = ctx.label("", 44f, bold = true).apply {
            gravity = Gravity.CENTER
            background = rounded(Palette.BOX, ctx.dp(10).toFloat())
            minHeight = ctx.dp(80)
        }
        display = d
        col.addView(d, lp(MATCH, WRAP, topMarginPx = ctx.dp(8)))
        col.addView(View(ctx), lp(MATCH, 0, 1f))
        col.addView(Keypad(ctx) { onChar(it) }.view, lp(MATCH, WRAP))
        view.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
        updateDisplay()
    }

    private fun updateDisplay() {
        display?.text = if (typed.isEmpty()) "–" else typed.toString()
    }

    private fun onChar(c: Char) {
        if (stage != Stage.ENTER) return
        when (c) {
            '<' -> if (typed.isNotEmpty()) typed.setLength(typed.length - 1)
            'K' -> { submit(); return }
            else -> if (c.isDigit() && typed.length < MAX_DIGITS) typed.append(c)
        }
        updateDisplay()
    }

    private fun submit() {
        if (typed.isEmpty()) return
        val t = typed.toString()
        if (norm(t) == norm(screenQty)) {
            showConfirm()
        } else {
            listener.onMismatch(t)
            showMismatch(t)
        }
    }

    private fun showMismatch(t: String) {
        stage = Stage.MISMATCH
        view.removeAllViews()
        view.setBackgroundColor(Palette.ALERT)

        val col = ctx.column()
        header(col, ctx.getString(R.string.mismatch_title), withCancel = false)
        col.addView(
            ctx.label(ctx.getString(R.string.mismatch_detail, screenQty, t), 26f, bold = true),
            lp(MATCH, WRAP, topMarginPx = ctx.dp(24)),
        )
        col.addView(ctx.label(ctx.getString(R.string.mismatch_hint), 16f), lp(MATCH, WRAP, topMarginPx = ctx.dp(16)))
        col.addView(View(ctx), lp(MATCH, 0, 1f))
        col.addView(ctx.bigButton(ctx.getString(R.string.type_again_btn), Palette.BLUE) { showEnter() }, lp(MATCH, WRAP))
        col.addView(
            ctx.bigButton(ctx.getString(R.string.back_to_screen), Palette.GREY) { listener.onCancelled() },
            lp(MATCH, WRAP, topMarginPx = ctx.dp(12)),
        )
        view.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun showConfirm() {
        stage = Stage.CONFIRM
        view.removeAllViews()
        view.setBackgroundColor(Palette.PANEL)
        val pad = ctx.dp(16)

        val middle = ctx.column().apply { gravity = Gravity.CENTER }
        fun centered(t: String, size: Float, bold: Boolean = false, color: Int = android.graphics.Color.WHITE) =
            ctx.label(t, size, bold, color).apply { gravity = Gravity.CENTER }
        middle.addView(centered(ctx.getString(R.string.confirm_question), 20f), lp(MATCH, WRAP))
        middle.addView(centered(screenQty, 64f, bold = true), lp(MATCH, WRAP))
        if (goods.isNotBlank()) middle.addView(centered(goods, 16f), lp(MATCH, WRAP))
        if (container.isNotBlank()) {
            middle.addView(centered(ctx.getString(R.string.confirm_into), 14f, color = Palette.MUTED), lp(MATCH, WRAP, topMarginPx = ctx.dp(8)))
            middle.addView(centered(container, 18f, bold = true), lp(MATCH, WRAP))
        }
        view.addView(middle, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER))

        val yes = ctx.bigButton(ctx.getString(R.string.yes_confirm), Palette.GREEN, 22f) {
            if (yesArmed) listener.onApproved()
        }.apply {
            minHeight = ctx.dp(72)
            alpha = 0.35f
        }
        val edit = ctx.bigButton(ctx.getString(R.string.edit), Palette.GREY) { showEnter() }

        // Yes goes to the opposite half from the WMS Confirm button. When it has to sit at the
        // bottom, it takes the left half only, away from the keypad OK key (bottom-right).
        val half = ctx.resources.displayMetrics.widthPixels / 2 - pad
        val yesLp = if (yesAtTop) FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP)
        else FrameLayout.LayoutParams(half, WRAP, Gravity.BOTTOM or Gravity.START)
        val editLp = if (yesAtTop) FrameLayout.LayoutParams(half, WRAP, Gravity.BOTTOM or Gravity.END)
        else FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP)
        yesLp.setMargins(pad, pad, pad, pad)
        editLp.setMargins(pad, pad, pad, pad)
        view.addView(yes, yesLp)
        view.addView(edit, editLp)

        yesArmed = false
        view.postDelayed({
            if (stage == Stage.CONFIRM) {
                yesArmed = true
                yes.alpha = 1f
            }
        }, ARM_DELAY_MS)
    }

    /** Hardware keys while the panel is open. Everything is consumed so it never reaches the WMS app. */
    fun onKey(ev: KeyEvent): Boolean {
        if (ev.action != KeyEvent.ACTION_DOWN) return true
        if (ev.keyCode == KeyEvent.KEYCODE_BACK) {
            if (stage == Stage.CONFIRM) showEnter() else listener.onCancelled()
            return true
        }
        // Enter on the confirmation step is ignored on purpose: Yes must be tapped.
        Keypad.charFor(ev)?.let { onChar(it) }
        return true
    }

    companion object {
        private const val ARM_DELAY_MS = 800L
        private const val MAX_DIGITS = 7

        /** "024" and "24" are the same quantity. */
        fun norm(s: String): String {
            val digits = s.filter { it.isDigit() }
            val trimmed = digits.trimStart('0')
            return if (trimmed.isEmpty() && digits.isNotEmpty()) "0" else trimmed
        }
    }
}

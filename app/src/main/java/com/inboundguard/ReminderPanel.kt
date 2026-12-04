package com.inboundguard

import android.content.Context
import android.os.SystemClock
import android.text.format.DateFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Date

/**
 * "Container still open" screen.
 * blocking = true  → shown on the start-new-receipt screen; covers it until the container
 *                    is closed or a team leader releases it. Back still works, so the user
 *                    can return and close the container.
 * blocking = false → opened from the banner on the home screen; can be hidden.
 */
class ReminderPanel(
    private val ctx: Context,
    private val open: OpenContainer,
    val blocking: Boolean,
    private val pinOk: (String) -> Boolean,
    private val listener: Listener,
) {
    interface Listener {
        fun onReleased()
        fun onHide()
    }

    val view: FrameLayout = FrameLayout(ctx).apply {
        setBackgroundColor(Palette.ALERT)
        isClickable = true
        setPadding(0, ctx.statusBarPx(), 0, ctx.navBarPx())
    }

    private val pin = StringBuilder()
    private var pinMode = false
    private var pinDisplay: TextView? = null
    private var pinError: TextView? = null

    init {
        showInfo()
    }

    private fun showInfo() {
        pinMode = false
        view.removeAllViews()
        val col = ctx.column()
        col.addView(ctx.label(ctx.getString(R.string.reminder_title), 26f, bold = true), lp(MATCH, WRAP))
        col.addView(
            ctx.label(ctx.getString(if (blocking) R.string.reminder_block else R.string.reminder_info), 18f),
            lp(MATCH, WRAP, topMarginPx = ctx.dp(12)),
        )

        val box = ctx.column(12).apply { background = rounded(Palette.BOX, ctx.dp(10).toFloat()) }
        box.addView(ctx.label(ctx.getString(R.string.container_label) + ": " + open.container, 18f, bold = true))
        if (open.goods.isNotBlank()) box.addView(ctx.label(ctx.getString(R.string.goods_label) + ": " + open.goods, 15f))
        if (open.qty.isNotBlank()) box.addView(ctx.label(ctx.getString(R.string.qty_label) + ": " + open.qty, 15f))
        val time = DateFormat.getTimeFormat(ctx).format(Date(open.since))
        box.addView(ctx.label(ctx.getString(R.string.since, time), 15f, color = Palette.MUTED))
        col.addView(box, lp(MATCH, WRAP, topMarginPx = ctx.dp(16)))

        col.addView(ctx.label(ctx.getString(R.string.reminder_how), 16f), lp(MATCH, WRAP, topMarginPx = ctx.dp(16)))
        col.addView(View(ctx), lp(MATCH, 0, 1f))
        if (!blocking) {
            col.addView(ctx.bigButton(ctx.getString(R.string.hide), Palette.GREY) { listener.onHide() }, lp(MATCH, WRAP))
        }
        col.addView(
            ctx.bigButton(ctx.getString(R.string.tl_release), Palette.ORANGE) { showPin() },
            lp(MATCH, WRAP, topMarginPx = ctx.dp(12)),
        )
        view.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun showPin() {
        pinMode = true
        pin.setLength(0)
        view.removeAllViews()
        val col = ctx.column()

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(ctx.label(ctx.getString(R.string.pin_title), 22f, bold = true), LinearLayout.LayoutParams(0, WRAP, 1f))
        row.addView(
            ctx.bigButton(ctx.getString(R.string.back), Palette.GREY, 16f) { showInfo() },
            LinearLayout.LayoutParams(WRAP, WRAP),
        )
        col.addView(row, lp(MATCH, WRAP))

        val d = ctx.label("", 40f, bold = true).apply {
            gravity = Gravity.CENTER
            background = rounded(Palette.BOX, ctx.dp(10).toFloat())
            minHeight = ctx.dp(72)
        }
        pinDisplay = d
        col.addView(d, lp(MATCH, WRAP, topMarginPx = ctx.dp(16)))
        val err = ctx.label("", 16f, color = Palette.AMBER)
        pinError = err
        col.addView(err, lp(MATCH, WRAP, topMarginPx = ctx.dp(8)))
        col.addView(View(ctx), lp(MATCH, 0, 1f))
        col.addView(Keypad(ctx) { onPinChar(it) }.view, lp(MATCH, WRAP))
        view.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
        if (SystemClock.uptimeMillis() < lockedUntil) pinError?.text = ctx.getString(R.string.pin_locked)
        updatePin()
    }

    private fun updatePin() {
        pinDisplay?.text = if (pin.isEmpty()) "–" else "•".repeat(pin.length)
    }

    private fun onPinChar(c: Char) {
        when (c) {
            '<' -> if (pin.isNotEmpty()) pin.setLength(pin.length - 1)
            'K' -> {
                if (SystemClock.uptimeMillis() < lockedUntil) {
                    pinError?.text = ctx.getString(R.string.pin_locked)
                } else if (pinOk(pin.toString())) {
                    failures = 0
                    listener.onReleased()
                    return
                } else {
                    failures++
                    if (failures >= MAX_FAILURES) {
                        failures = 0
                        lockedUntil = SystemClock.uptimeMillis() + LOCK_MS
                        pinError?.text = ctx.getString(R.string.pin_locked)
                    } else {
                        pinError?.text = ctx.getString(R.string.wrong_pin)
                    }
                }
                pin.setLength(0)
            }
            else -> if (pin.length < 12) {
                pin.append(c)
                pinError?.text = ""
            }
        }
        updatePin()
    }

    /** Hardware keys while the reminder is open. */
    fun onKey(ev: KeyEvent): Boolean {
        if (ev.keyCode == KeyEvent.KEYCODE_BACK) {
            if (pinMode) {
                if (ev.action == KeyEvent.ACTION_DOWN) showInfo()
                return true
            }
            if (!blocking) {
                if (ev.action == KeyEvent.ACTION_DOWN) listener.onHide()
                return true
            }
            return false // blocking: let the WMS app go back to where the container can be closed
        }
        if (ev.action != KeyEvent.ACTION_DOWN) return true
        if (pinMode) Keypad.charFor(ev)?.let { onPinChar(it) }
        return true
    }

    companion object {
        private const val MAX_FAILURES = 5
        private const val LOCK_MS = 60_000L
        // Shared across panels so closing and reopening does not reset the lockout.
        private var failures = 0
        private var lockedUntil = 0L
    }
}

package com.inboundguard

import android.content.Context
import android.view.KeyEvent
import android.widget.LinearLayout

/**
 * Large on-screen number pad. Reports '0'..'9', '<' (delete) and 'K' (OK).
 * OK sits bottom-right, so the final "Yes" button is never placed there.
 */
class Keypad(ctx: Context, onKey: (Char) -> Unit) {

    val view: LinearLayout = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

    init {
        for (row in listOf("123", "456", "789", "<0K")) {
            val line = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in row) {
                val (text, color) = when (c) {
                    '<' -> "⌫" to Palette.GREY
                    'K' -> ctx.getString(R.string.ok) to Palette.BLUE
                    else -> c.toString() to Palette.KEY
                }
                val button = ctx.bigButton(text, color, 24f) { onKey(c) }
                val m = ctx.dp(4)
                line.addView(button, LinearLayout.LayoutParams(0, ctx.dp(60), 1f).apply { setMargins(m, m, m, m) })
            }
            view.addView(line, LinearLayout.LayoutParams(MATCH, WRAP))
        }
    }

    companion object {
        /** Maps hardware keys (PDA keypad) to keypad characters. */
        fun charFor(ev: KeyEvent): Char? = when (ev.keyCode) {
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> '0' + (ev.keyCode - KeyEvent.KEYCODE_0)
            in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> '0' + (ev.keyCode - KeyEvent.KEYCODE_NUMPAD_0)
            KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_FORWARD_DEL -> '<'
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> 'K'
            else -> null
        }
    }
}

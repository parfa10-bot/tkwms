package com.inboundguard

import android.content.Context

/** A container that had a quantity confirmed but has not been closed yet. */
data class OpenContainer(
    val container: String,
    val goods: String,
    val qty: String,
    val since: Long,
)

/** Settings and the open-container record, stored on the device. */
class GuardState(ctx: Context) {

    private val prefs = ctx.applicationContext.getSharedPreferences("guard", Context.MODE_PRIVATE)

    var doubleEntry: Boolean
        get() = prefs.getBoolean(K_DOUBLE, true)
        set(v) { prefs.edit().putBoolean(K_DOUBLE, v).apply() }

    var reminder: Boolean
        get() = prefs.getBoolean(K_REMINDER, true)
        set(v) { prefs.edit().putBoolean(K_REMINDER, v).apply() }

    var pin: String
        get() = prefs.getString(K_PIN, DEFAULT_PIN) ?: DEFAULT_PIN
        set(v) { prefs.edit().putString(K_PIN, v).apply() }

    val openContainer: OpenContainer?
        get() {
            val c = prefs.getString(K_OPEN, null) ?: return null
            return OpenContainer(
                container = c,
                goods = prefs.getString(K_GOODS, "") ?: "",
                qty = prefs.getString(K_QTY, "") ?: "",
                since = prefs.getLong(K_SINCE, 0L),
            )
        }

    fun setOpen(o: OpenContainer) {
        prefs.edit()
            .putString(K_OPEN, o.container)
            .putString(K_GOODS, o.goods)
            .putString(K_QTY, o.qty)
            .putLong(K_SINCE, o.since)
            .commit()
    }

    fun clearOpen() {
        prefs.edit().remove(K_OPEN).remove(K_GOODS).remove(K_QTY).remove(K_SINCE).commit()
    }

    companion object {
        const val DEFAULT_PIN = "1234"
        private const val K_DOUBLE = "double_entry"
        private const val K_REMINDER = "reminder"
        private const val K_PIN = "pin"
        private const val K_OPEN = "open_container"
        private const val K_GOODS = "open_goods"
        private const val K_QTY = "open_qty"
        private const val K_SINCE = "open_since"
    }
}

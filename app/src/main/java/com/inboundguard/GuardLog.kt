package com.inboundguard

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Simple tab-separated log on the device: time, event, detail.
 * Events: SERVICE_STARTED, CONFIRMED, MISMATCH, CHECK_CANCELLED, CLOSE_TAPPED,
 * NEW_RECEIPT_BLOCKED, PIN_RELEASE, SETTING.
 */
object GuardLog {
    private const val FILE = "guard_log.txt"
    private const val MAX_BYTES = 512_000L
    private const val KEEP_LINES = 3000

    @Synchronized
    fun add(ctx: Context, event: String, detail: String = "") {
        try {
            val f = File(ctx.filesDir, FILE)
            if (f.exists() && f.length() > MAX_BYTES) {
                val keep = f.readLines().takeLast(KEEP_LINES)
                f.writeText(keep.joinToString("\n", postfix = "\n"))
            }
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val clean = detail.replace('\n', ' ').replace('\t', ' ')
            f.appendText("$time\t$event\t$clean\n")
        } catch (_: Exception) {
            // Logging must never break the guard.
        }
    }

    @Synchronized
    fun read(ctx: Context): List<String> {
        val f = File(ctx.filesDir, FILE)
        return if (f.exists()) f.readLines().filter { it.isNotBlank() } else emptyList()
    }
}

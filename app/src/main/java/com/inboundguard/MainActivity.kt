package com.inboundguard

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.format.DateFormat
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Date

/** Status, team leader settings, open container and log. */
class MainActivity : Activity() {

    private lateinit var state: GuardState
    private lateinit var body: LinearLayout
    private var unlocked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        state = GuardState(this)
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(16)
            setPadding(p, p, p, p)
        }
        setContentView(ScrollView(this).apply { addView(body) })
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onPause() {
        super.onPause()
        unlocked = false // settings lock again when the screen is left
    }

    private fun render() {
        body.removeAllViews()
        add(text(getString(R.string.app_name), 24f, bold = true))

        val on = serviceEnabled()
        add(text(getString(if (on) R.string.status_on else R.string.status_off), 20f, true, if (on) Palette.GREEN else Palette.RED), 8)
        if (!on) {
            add(text(getString(R.string.setup_steps), 15f), 8)
            add(button(getString(R.string.open_a11y)) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, 8)
        }
        if (!wmsInstalled()) add(text(getString(R.string.wms_missing), 15f, color = Palette.ORANGE), 8)

        section(R.string.open_container_section)
        val open = state.openContainer
        if (open == null) {
            add(text(getString(R.string.none_open), 15f))
        } else {
            val time = DateFormat.getTimeFormat(this).format(Date(open.since))
            add(
                text(
                    getString(R.string.container_label) + ": " + open.container + "\n" +
                        getString(R.string.goods_label) + ": " + open.goods + "\n" +
                        getString(R.string.qty_label) + ": " + open.qty + "\n" +
                        getString(R.string.since, time),
                    15f,
                ),
            )
            add(button(getString(R.string.release_pin)) {
                askPin {
                    GuardLog.add(this, "PIN_RELEASE", open.container + " (settings screen)")
                    state.clearOpen()
                    render()
                }
            }, 8)
        }

        section(R.string.settings_section)
        if (state.pin == GuardState.DEFAULT_PIN) add(text(getString(R.string.default_pin_warning), 15f, color = Palette.ORANGE))
        if (!unlocked) {
            add(button(getString(R.string.unlock)) { askPin { unlocked = true; render() } }, 8)
        } else {
            add(switch(getString(R.string.opt_double), state.doubleEntry) {
                state.doubleEntry = it
                GuardLog.add(this, "SETTING", "double_entry=$it")
            }, 8)
            add(switch(getString(R.string.opt_reminder), state.reminder) {
                state.reminder = it
                GuardLog.add(this, "SETTING", "reminder=$it")
            }, 8)
            add(button(getString(R.string.change_pin)) { changePin() }, 8)
            add(button(getString(R.string.lock)) { unlocked = false; render() }, 8)
        }

        val log = GuardLog.read(this)
        fun count(event: String) = log.count { it.split('\t').getOrNull(1) == event }
        section(R.string.stats_section)
        add(text(getString(R.string.stats, count("CONFIRMED"), count("MISMATCH"), count("PIN_RELEASE"), count("NEW_RECEIPT_BLOCKED")), 15f))

        section(R.string.log_section)
        add(button(getString(R.string.share_log)) { shareLog(log) })
        add(text(log.takeLast(100).reversed().joinToString("\n"), 12f).apply { typeface = Typeface.MONOSPACE }, 8)
    }

    // ---------------------------------------------------------------- dialogs

    private fun askPin(onOk: () -> Unit) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.pin_title)
            .setView(input)
            .setPositiveButton(R.string.ok) { _, _ ->
                if (input.text.toString() == state.pin) onOk()
                else Toast.makeText(this, R.string.wrong_pin, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun changePin() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = getString(R.string.new_pin)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.change_pin)
            .setView(input)
            .setPositiveButton(R.string.ok) { _, _ ->
                val pin = input.text.toString()
                if (pin.length < 4 || !pin.all { it.isDigit() }) {
                    Toast.makeText(this, R.string.pin_too_short, Toast.LENGTH_LONG).show()
                } else {
                    state.pin = pin
                    GuardLog.add(this, "SETTING", "PIN changed")
                    Toast.makeText(this, R.string.pin_changed, Toast.LENGTH_SHORT).show()
                    render()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun shareLog(log: List<String>) {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.app_name) + " log")
            .putExtra(Intent.EXTRA_TEXT, log.takeLast(2000).joinToString("\n"))
        startActivity(Intent.createChooser(send, getString(R.string.share_log)))
    }

    // ---------------------------------------------------------------- checks

    private fun serviceEnabled(): Boolean {
        val me = ComponentName(this, GuardService::class.java)
        val list = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return list.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    private fun wmsInstalled(): Boolean = try {
        packageManager.getPackageInfo(Wms.PKG, 0)
        true
    } catch (_: Exception) {
        false
    }

    // ---------------------------------------------------------------- small view helpers

    private fun add(v: View, topDp: Int = 0) {
        body.addView(v, lp(MATCH, WRAP, topMarginPx = dp(topDp)))
    }

    private fun section(res: Int) = add(text(getString(res), 18f, bold = true), 24)

    private fun text(s: String, sizeSp: Float, bold: Boolean = false, color: Int? = null) = TextView(this).apply {
        text = s
        textSize = sizeSp
        if (bold) setTypeface(typeface, Typeface.BOLD)
        if (color != null) setTextColor(color)
    }

    private fun button(s: String, onClick: () -> Unit) = Button(this).apply {
        text = s
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun switch(s: String, value: Boolean, onChange: (Boolean) -> Unit) = Switch(this).apply {
        text = s
        textSize = 16f
        isChecked = value
        setOnCheckedChangeListener { _, checked -> onChange(checked) }
    }
}

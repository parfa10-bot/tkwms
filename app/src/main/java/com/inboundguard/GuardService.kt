package com.inboundguard

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.TextView
import android.widget.Toast

/**
 * Watches the WMS app and adds two local safeguards on top of it, without changing it:
 *
 *  A. Quantity check. On the quantity screen, the WMS Confirm button is covered by an orange
 *     "check & confirm" button. Tapping it (or pressing Enter on the keypad) opens the check
 *     panel. Only after the quantity is typed again and confirmed does the guard press the
 *     real Confirm button.
 *
 *  B. Open-container reminder. After a confirmed quantity, the container is remembered as open
 *     until a "Close container" button is tapped. While it is open, starting a new receipt is
 *     blocked and the home screen shows a warning banner. A team leader PIN can release it.
 */
class GuardService : AccessibilityService() {

    private val ui = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private lateinit var state: GuardState
    private val themed by lazy { ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault) }

    /** Last WMS screen (activity class) seen in front. */
    private var screen: String? = null
    private var wmsInFront = false
    private val activityCache = HashMap<String, Boolean>()

    private var shield: TextView? = null
    private val shieldRect = Rect()
    private var shieldSuppressedUntil = 0L
    private var check: CheckPanel? = null
    private var reminder: ReminderPanel? = null
    private var banner: TextView? = null

    private var refreshPending = false
    private val refreshTask = Runnable {
        refreshPending = false
        try {
            refresh()
        } catch (t: Throwable) {
            Log.w(TAG, "refresh failed", t)
        }
    }

    // ---------------------------------------------------------------- lifecycle

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        state = GuardState(this)
        GuardLog.add(this, "SERVICE_STARTED")
        schedule(0)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        if (::wm.isInitialized) {
            removeOverlay(check?.view); check = null
            removeOverlay(reminder?.view); reminder = null
            removeOverlay(banner); banner = null
            removeOverlay(shield); shield = null
        }
        super.onDestroy()
    }

    // ---------------------------------------------------------------- events

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null || !::state.isInitialized) return
        val pkg = e.packageName?.toString()
        when (e.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (pkg == Wms.PKG) {
                    val cls = e.className?.toString()
                    if (cls != null && isWmsActivity(cls)) screen = cls
                }
                schedule(0)
            }
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> schedule(100)
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> if (pkg == Wms.PKG) schedule(150)
            AccessibilityEvent.TYPE_VIEW_CLICKED -> if (pkg == Wms.PKG) onWmsClick(e)
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        check?.let { return it.onKey(event) }
        reminder?.let { return it.onKey(event) }
        // Enter on the PDA keypad would confirm the quantity directly. Route it to the check instead.
        if (shield != null && wmsInFront && screen == Wms.QTY_SCREEN && event.keyCode in ENTER_KEYS) {
            if (event.action == KeyEvent.ACTION_UP) ui.post { openCheck() }
            return true
        }
        return false
    }

    private fun schedule(delayMs: Long) {
        if (delayMs == 0L) {
            ui.removeCallbacks(refreshTask)
            refreshPending = true
            ui.post(refreshTask)
        } else if (!refreshPending) {
            refreshPending = true
            ui.postDelayed(refreshTask, delayMs)
        }
    }

    /** Decides which overlays should be visible right now. */
    private fun refresh() {
        val root = topAppRoot() ?: return
        val front = root.packageName?.toString() ?: return
        wmsInFront = front == Wms.PKG
        if (!wmsInFront) {
            hideAll()
            return
        }

        val open = if (state.reminder) state.openContainer else null
        val cur = screen
        when {
            open != null && cur == Wms.START_NEW_RECEIPT_SCREEN -> {
                hideBanner()
                if (check != null) dismissCheck(logCancel = true)
                if (reminder?.blocking != true) showReminder(open, blocking = true)
            }
            open != null && cur != null && cur in Wms.HOME_SCREENS -> {
                if (reminder?.blocking == true) hideReminder()
                if (reminder == null) showBanner(open) else hideBanner()
            }
            else -> {
                hideReminder()
                hideBanner()
            }
        }

        if (state.doubleEntry && cur == Wms.QTY_SCREEN && check == null && reminder == null) {
            val btn = findConfirmButton(root)
            if (btn != null) placeShield(btn) else removeShield()
        } else {
            removeShield()
        }
    }

    private fun hideAll() {
        if (check != null) dismissCheck(logCancel = true)
        hideReminder()
        hideBanner()
        removeShield()
    }

    // ---------------------------------------------------------------- A. quantity check

    private fun findConfirmButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? =
        Wms.CONFIRM_BUTTON_IDS.asSequence()
            .flatMap { root.findAccessibilityNodeInfosByViewId(it).asSequence() }
            .firstOrNull { it.isVisibleToUser && it.isEnabled }

    private fun placeShield(btn: AccessibilityNodeInfo) {
        if (SystemClock.uptimeMillis() < shieldSuppressedUntil) {
            removeShield()
            schedule(300)
            return
        }
        val r = Rect()
        btn.getBoundsInScreen(r)
        if (r.isEmpty) {
            removeShield()
            return
        }
        val existing = shield
        if (existing != null) {
            if (r != shieldRect) {
                try {
                    wm.updateViewLayout(existing, params(r.left, r.top, r.width(), r.height()))
                    shieldRect.set(r)
                } catch (t: Throwable) {
                    removeShield()
                }
            }
            return
        }
        val v = TextView(themed).apply {
            text = getString(R.string.shield_label)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            background = rounded(Palette.ORANGE, dp(6).toFloat())
            setOnClickListener { openCheck() }
        }
        if (addOverlay(v, params(r.left, r.top, r.width(), r.height()))) {
            shield = v
            shieldRect.set(r)
        }
    }

    private fun removeShield() {
        removeOverlay(shield)
        shield = null
        shieldRect.setEmpty()
    }

    private fun openCheck() {
        if (check != null) return
        val root = topAppRoot() ?: return
        if (root.packageName?.toString() != Wms.PKG) return
        val qty = readQuantity(root)
        if (qty == null) {
            toast(R.string.enter_qty_first)
            return
        }
        val goods = texts(root, listOf(Wms.GOODS_ID), 3)
        val container = texts(root, Wms.CONTAINER_IDS, 4)
        val yesAtTop = shieldRect.centerY() > resources.displayMetrics.heightPixels / 2
        removeShield()

        val panel = CheckPanel(themed, qty, goods, container, yesAtTop, object : CheckPanel.Listener {
            override fun onApproved() {
                dismissCheck(logCancel = false)
                pressConfirm(qty, goods, container)
            }

            override fun onCancelled() {
                dismissCheck(logCancel = true)
            }

            override fun onMismatch(typed: String) {
                GuardLog.add(this@GuardService, "MISMATCH", "screen=$qty typed=$typed | $goods | $container")
            }
        })
        if (addOverlay(panel.view, params(0, 0, MATCH, MATCH))) check = panel else schedule(0)
    }

    private fun dismissCheck(logCancel: Boolean) {
        val c = check ?: return
        check = null
        removeOverlay(c.view)
        if (logCancel) GuardLog.add(this, "CHECK_CANCELLED")
        schedule(50)
    }

    /** Presses the real WMS Confirm button after a successful check. */
    private fun pressConfirm(qty: String, goods: String, container: String) {
        val root = topAppRoot()
        val btn = if (root?.packageName?.toString() == Wms.PKG) findConfirmButton(root) else null
        if (btn == null) {
            toast(R.string.confirm_failed)
            return
        }
        // Keep the shield away for a moment so it cannot catch the tap below.
        shieldSuppressedUntil = SystemClock.uptimeMillis() + 1000
        removeShield()

        var n: AccessibilityNodeInfo? = btn
        while (n != null && !n.isClickable) n = n.parent
        val clicked = n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        if (!clicked) {
            val r = Rect()
            btn.getBoundsInScreen(r)
            tap(r.exactCenterX(), r.exactCenterY())
        }

        GuardLog.add(this, "CONFIRMED", "qty=$qty | $goods | $container")
        if (state.reminder) {
            state.setOpen(OpenContainer(container.ifBlank { "?" }, goods, qty, System.currentTimeMillis()))
        }
        schedule(300)
    }

    private fun tap(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 50))
            .build()
        dispatchGesture(gesture, null, null)
    }

    /** Digits of the quantity field, or null if it is empty. */
    private fun readQuantity(root: AccessibilityNodeInfo): String? {
        for (id in Wms.QTY_FIELD_IDS) {
            for (n in root.findAccessibilityNodeInfosByViewId(id)) {
                if (!n.isVisibleToUser || n.isShowingHintText) continue
                val digits = n.text?.toString()?.filter { it.isDigit() } ?: continue
                if (digits.isNotEmpty()) return digits
            }
        }
        return null
    }

    // ---------------------------------------------------------------- B. open-container reminder

    private fun onWmsClick(e: AccessibilityEvent) {
        val words = ArrayList<String>()
        e.text?.forEach { t -> if (t != null) words.add(t.toString()) }
        e.contentDescription?.let { words.add(it.toString()) }
        e.source?.let { collectTexts(it, words, 6) }
        val isClose = words.any { w -> Wms.CLOSE_LABELS.any { label -> w.trim().equals(label, ignoreCase = true) } }
        if (!isClose) return
        GuardLog.add(this, "CLOSE_TAPPED", state.openContainer?.container ?: "")
        state.clearOpen()
        schedule(0)
    }

    private fun showReminder(open: OpenContainer, blocking: Boolean) {
        hideReminder()
        hideBanner()
        removeShield()
        val panel = ReminderPanel(themed, open, blocking, { it == state.pin }, object : ReminderPanel.Listener {
            override fun onReleased() {
                GuardLog.add(this@GuardService, "PIN_RELEASE", open.container)
                state.clearOpen()
                hideReminder()
                schedule(0)
            }

            override fun onHide() {
                hideReminder()
                schedule(0)
            }
        })
        if (addOverlay(panel.view, params(0, 0, MATCH, MATCH))) {
            reminder = panel
            if (blocking) GuardLog.add(this, "NEW_RECEIPT_BLOCKED", open.container)
        }
    }

    private fun hideReminder() {
        removeOverlay(reminder?.view)
        reminder = null
    }

    private fun showBanner(open: OpenContainer) {
        if (banner != null) return
        val v = TextView(themed).apply {
            text = getString(R.string.banner, open.container)
            setTextColor(Color.BLACK)
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setBackgroundColor(Palette.AMBER)
            val p = dp(10)
            setPadding(p, p + statusBarPx(), p, p)
            setOnClickListener { state.openContainer?.let { showReminder(it, blocking = false) } }
        }
        if (addOverlay(v, params(0, 0, MATCH, WRAP))) banner = v
    }

    private fun hideBanner() {
        removeOverlay(banner)
        banner = null
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Root of the app window the user is working in. The guard's own overlays are skipped:
     * while someone touches an overlay, Android may report it as the "active" window,
     * and the guard would wrongly conclude that the WMS app had left the screen.
     */
    private fun topAppRoot(): AccessibilityNodeInfo? {
        val appWindows = try {
            windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        } catch (_: Throwable) {
            emptyList()
        }
        val preferred = appWindows.firstOrNull { it.isFocused }
            ?: appWindows.firstOrNull { it.isActive }
            ?: appWindows.firstOrNull()
        preferred?.root?.let { return it }
        val r = rootInActiveWindow ?: return null
        return if (r.packageName?.toString() == packageName) null else r
    }

    private fun isWmsActivity(cls: String): Boolean = activityCache.getOrPut(cls) {
        try {
            packageManager.getActivityInfo(ComponentName(Wms.PKG, cls), 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun texts(root: AccessibilityNodeInfo, ids: List<String>, max: Int): String {
        val out = ArrayList<String>()
        for (id in ids) {
            for (n in root.findAccessibilityNodeInfosByViewId(id)) collectTexts(n, out, max)
        }
        return out.distinct().joinToString(" · ")
    }

    private fun collectTexts(n: AccessibilityNodeInfo?, out: MutableList<String>, max: Int, depth: Int = 0) {
        if (n == null || out.size >= max || depth > 12) return
        val t = n.text?.toString()?.trim()
        if (!t.isNullOrEmpty() && !n.isShowingHintText) out.add(t)
        for (i in 0 until n.childCount) collectTexts(n.getChild(i), out, max, depth + 1)
    }

    private fun params(x: Int, y: Int, w: Int, h: Int) = WindowManager.LayoutParams(
        w, h,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        this.x = x
        this.y = y
        if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun addOverlay(v: View, p: WindowManager.LayoutParams): Boolean = try {
        wm.addView(v, p)
        true
    } catch (t: Throwable) {
        Log.w(TAG, "addView failed", t)
        false
    }

    private fun removeOverlay(v: View?) {
        if (v == null) return
        try {
            wm.removeViewImmediate(v)
        } catch (_: Throwable) {
        }
    }

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_LONG).show()

    companion object {
        private const val TAG = "InboundGuard"
        private val ENTER_KEYS = setOf(
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_DPAD_CENTER,
        )
    }
}

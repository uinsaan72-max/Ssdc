package com.nutbot.auto

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class BotService : AccessibilityService() {

    // ---------- settings (zarurat ho to badlo) ----------
    private val capacity = 4                 // ek bolt me max nuts
    private val restartX = 0.29f             // restart (↻) button, screen ke fraction me
    private val restartY = 0.868f
    private val fallbackNextX = 0.5f         // Next ka koi template/text na mile to yaha tap (15s baad)
    private val fallbackNextY = 0.78f

    // ---------- internal ----------
    @Volatile private var running = false
    private var worker: Thread? = null
    private var targetPkg: String? = null
    private var button: TextView? = null
    private var nextTemplate: Bitmap? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() { stopBot() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        nextTemplate = try { assets.open("next_button.png").use { BitmapFactory.decodeStream(it) } } catch (e: Exception) { null }
        addFloatingButton()
    }

    override fun onDestroy() { stopBot(); super.onDestroy() }

    // ================= floating START/STOP =================
    private fun addFloatingButton() {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val tv = TextView(this).apply {
            text = "▶ START"; setTextColor(Color.WHITE); textSize = 13f
            setBackgroundColor(0xCC000000.toInt()); setPadding(26, 16, 26, 16)
            setOnClickListener { toggle() }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 8; y = 240 }
        wm.addView(tv, lp)
        button = tv
    }

    private fun toggle() {
        if (running) { stopBot(); return }
        val pkg = rootInActiveWindow?.packageName?.toString()
        if (pkg == null || pkg == packageName || pkg.contains("systemui") || pkg.contains("launcher")) {
            Toast.makeText(this, "Pehle game kholo, phir START dabao", Toast.LENGTH_LONG).show()
            return
        }
        targetPkg = pkg
        running = true
        button?.text = "■ STOP"
        worker = Thread { loop() }.also { it.isDaemon = true; it.start() }
    }

    private fun stopBot() {
        running = false
        button?.post { button?.text = "▶ START" }
    }

    // ================= main loop =================
    private fun loop() {
        var lastRead: String? = null
        var acceptedTotal = -1
        var lastMoveFromKey: String? = null
        var failMoves = 0
        val visits = HashMap<String, Int>()
        var nonGameSince = 0L
        var doneSince = 0L
        var lastBack = 0L
        var lastCorner = 0L
        var cornerFlip = false

        while (running) {
            try {
                Thread.sleep(380)
                val pkg = rootInActiveWindow?.packageName?.toString()
                if (pkg != null && pkg != targetPkg && pkg != packageName) {
                    // ad ne Play Store/browser khol diya -> wapas
                    performGlobalAction(GLOBAL_ACTION_BACK); Thread.sleep(1500); continue
                }
                val bmp = screenshot() ?: continue
                val w = bmp.width; val h = bmp.height
                val px = IntArray(w * h)
                bmp.getPixels(px, 0, w, 0, 0, w, h)
                bmp.recycle()
                val now = System.currentTimeMillis()
                val board = Vision.readBoard(px, w, h)

                // ---------- game board nahi: Next / ad ----------
                if (board == null) {
                    if (nonGameSince == 0L) nonGameSince = now
                    lastRead = null; acceptedTotal = -1; doneSince = 0L; visits.clear()
                    if (clickByNode()) { Thread.sleep(1200); continue }
                    val tpl = nextTemplate
                    if (tpl != null) {
                        val hit = Vision.findTemplate(px, w, h, tpl)
                        if (hit != null) { tap(hit.first, hit.second); Thread.sleep(1200); continue }
                    }
                    val t = now - nonGameSince
                    if (t > 7000 && now - lastBack > 5000) {     // ad ka timer khatam hone ke baad Back
                        performGlobalAction(GLOBAL_ACTION_BACK); lastBack = now
                    }
                    if (t > 16000 && now - lastCorner > 6000) {  // aakhri upay: close (X) wale corner
                        cornerFlip = !cornerFlip
                        val x = if (cornerFlip) w - (60 * w / 720f).toInt() else (60 * w / 720f).toInt()
                        tap(x, (90 * w / 720f).toInt()); lastCorner = now
                    }
                    continue
                }
                nonGameSince = 0L

                // ---------- stable read: 2 baar same + nuts ginti same ----------
                val st = board.stacks
                val sig = st.joinToString("|") { it.joinToString(",") }
                if (st.any { it.size > 7 }) { lastRead = null; continue }
                val total = st.sumOf { it.size }
                if (sig != lastRead) { lastRead = sig; continue }
                if (acceptedTotal != -1 && total != acceptedTotal) continue   // nut hawa me hai (animation)
                acceptedTotal = total
                val cap = maxOf(capacity, st.maxOf { it.size })
                val key = sig

                if (lastMoveFromKey != null) {
                    if (key == lastMoveFromKey) failMoves++ else failMoves = 0
                    lastMoveFromKey = null
                }

                // ---------- level complete ----------
                if (Solver.isDone(st, cap)) {
                    if (doneSince == 0L) doneSince = now
                    val waited = now - doneSince
                    if (clickByNode()) { Thread.sleep(1200); continue }
                    val tpl = nextTemplate
                    if (tpl != null) {
                        val hit = Vision.findTemplate(px, w, h, tpl)
                        if (hit != null) { tap(hit.first, hit.second); Thread.sleep(1200); continue }
                    }
                    if (waited > 15000) { tap((w * fallbackNextX).toInt(), (h * fallbackNextY).toInt()); doneSince = now }
                    continue
                }
                doneSince = 0L

                // ---------- chaal chalo ----------
                val seenCount = (visits[key] ?: 0) + 1
                visits[key] = seenCount
                if (failMoves >= 6 || seenCount > 4) {
                    tap((w * restartX).toInt(), (h * restartY).toInt())
                    visits.clear(); failMoves = 0; lastRead = null; acceptedTotal = -1
                    Thread.sleep(1800); continue
                }
                val plan = Solver.plan(st, cap)
                if (plan == null || plan.isEmpty()) {
                    tap((w * restartX).toInt(), (h * restartY).toInt())
                    visits.clear(); lastRead = null; acceptedTotal = -1
                    Thread.sleep(1800); continue
                }
                val (a, b) = plan[0]
                tapBolt(board.bolts[a]); Thread.sleep(380)
                tapBolt(board.bolts[b])
                lastMoveFromKey = key
                lastRead = null
                Thread.sleep(1100)
            } catch (e: InterruptedException) {
                return
            } catch (e: Exception) {
                try { Thread.sleep(800) } catch (_: InterruptedException) { return }
            }
        }
    }

    // ================= helpers =================
    private fun tapBolt(b: Bolt) = tap(b.cx, (b.baseY - 120 * b.scale).toInt())

    private fun tap(x: Int, y: Int) {
        val p = Path().apply { moveTo(x.toFloat(), y.toFloat()); lineTo(x.toFloat() + 1f, y.toFloat()) }
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 60)).build()
        val latch = CountDownLatch(1)
        dispatchGesture(g, object : GestureResultCallback() {
            override fun onCompleted(d: GestureDescription?) { latch.countDown() }
            override fun onCancelled(d: GestureDescription?) { latch.countDown() }
        }, null)
        latch.await(1, TimeUnit.SECONDS)
    }

    private fun screenshot(): Bitmap? {
        val latch = CountDownLatch(1)
        var out: Bitmap? = null
        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(r: ScreenshotResult) {
                val hb = r.hardwareBuffer
                val hw = Bitmap.wrapHardwareBuffer(hb, r.colorSpace)
                out = hw?.copy(Bitmap.Config.ARGB_8888, false)
                hw?.recycle(); hb.close(); latch.countDown()
            }
            override fun onFailure(errorCode: Int) { latch.countDown() }
        })
        latch.await(2, TimeUnit.SECONDS)
        return out
    }

    // ---- accessibility-tree se Close / Skip / Next dhundhna (Install/Open jaise buttons KABHI nahi) ----
    private val exact = setOf(
        "close", "close ad", "skip", "skip ad", "dismiss", "no thanks", "not now", "next", "next level",
        "continue", "tap to continue", "×", "✕", "x",
        "बंद करें", "विज्ञापन बंद करें", "छोड़ें", "अगला", "आगे बढ़ें", "जारी रखें"
    )
    private val blacklist = listOf(
        "install", "download", "open", "get", "learn more", "play now", "shop", "buy", "sign up",
        "इंस्टॉल", "डाउनलोड", "खोलें", "और जानें", "अभी खेलें"
    )

    private fun label(n: AccessibilityNodeInfo): String =
        ((n.text?.toString() ?: "") + " " + (n.contentDescription?.toString() ?: "")).trim().lowercase()

    private fun matches(n: AccessibilityNodeInfo): Boolean {
        val l = label(n)
        if (l.isEmpty()) return false
        if (blacklist.any { l.contains(it) }) return false
        return l in exact || l.startsWith("skip") || l == "close ad"
    }

    private fun search(n: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (n == null || depth > 40) return null
        if (n.isVisibleToUser && matches(n)) return n
        for (i in 0 until n.childCount) search(n.getChild(i), depth + 1)?.let { return it }
        return null
    }

    private fun clickByNode(): Boolean {
        val roots = ArrayList<AccessibilityNodeInfo>()
        windows?.forEach { wi -> wi.root?.let { roots.add(it) } }
        if (roots.isEmpty()) rootInActiveWindow?.let { roots.add(it) }
        for (r in roots) {
            val hit = search(r, 0) ?: continue
            var c: AccessibilityNodeInfo? = hit
            while (c != null && !c.isClickable) c = c.parent
            if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            val rect = Rect(); hit.getBoundsInScreen(rect)
            if (!rect.isEmpty) { tap(rect.centerX(), rect.centerY()); return true }
        }
        return false
    }
}

package vn.docto.app

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import kotlin.math.abs

/**
 * Dịch vụ trợ năng: hiện nút nổi, lấy chữ trên màn hình khi anh chạm nút, lọc lấy nội dung
 * rồi đọc to. Không chạy gì ngầm khi anh không chạm nút (chỉ ghi nhận lúc anh bấm Sao chép).
 */
class ReaderService : AccessibilityService() {

    companion object {
        @Volatile var lastDump: String = ""
        var instance: ReaderService? = null; private set
        private val COPY_WORDS = setOf("sao chép", "sao chép văn bản", "sao chép tin nhắn", "copy", "copy text", "copy message", "chép")
        private val EXPAND_WORDS = setOf("xem thêm", "see more", "… xem thêm", "... xem thêm", "thêm", "more", "… more")
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private var bubble: TextView? = null
    private var bubbleLp: WindowManager.LayoutParams? = null
    private var picker: View? = null
    private var copiedAt = 0L

    override fun onServiceConnected() {
        instance = this
        wm = getSystemService(WindowManager::class.java)
        Speaker.init(this)
        Speaker.onState = { speaking ->
            main.post {
                paint(if (speaking) State.SPEAKING else if (story) State.STORY else State.IDLE)
                // Chế độ truyện: đọc xong phần này thì đọc tiếp / sang chương sau.
                if (!speaking && story) main.postDelayed({ if (story && !Speaker.speaking && !storyBusy) storyStep() }, 350)
            }
        }
        if (Pin.shown(this)) showBubble()
        Pin.post(this)
        Guard.clear(this)
        Updater.checkDaily(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Pin.clear(this)
        // Quyền trợ năng vừa bị tắt: báo ngay để bật lại.
        Guard.warn(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance != null) Guard.warn(this)
        instance = null
        Speaker.stop()
        Speaker.onState = null
        removePicker()
        hideChip()
        bubble?.let { runCatching { wm.removeView(it) } }
        Pin.clear(this)
        super.onDestroy()
    }

    override fun onInterrupt() { Speaker.stop() }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        e ?: return
        if (e.packageName == packageName) return
        val txt = (e.text.joinToString(" ") + " " + (e.contentDescription ?: "")).trim().lowercase()
        when (e.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                // Anh tự bấm "Sao chép": lần chạm nút nổi sau sẽ đọc đoạn đó.
                if (isCopyWord(txt)) copiedAt = System.currentTimeMillis()
                hideChip()
            }
            AccessibilityEvent.TYPE_VIEW_LONG_CLICKED -> {
                // Vừa giữ vào bài/tin nhắn: chờ menu của app hiện ra rồi gắn thêm nút "Đọc" cạnh nó.
                longAt = System.currentTimeMillis()
                for (d in longArrayOf(250, 600, 1100, 1800)) main.postDelayed({ scanMenu() }, d)
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (txt.contains("đã sao chép") || txt.contains("copied")) copiedAt = System.currentTimeMillis()
                // Menu dạng bảng trượt/hộp thoại có thể không phát sự kiện giữ: quét khi vừa giữ hoặc khi một bảng/menu bật lên.
                val cls = e.className?.toString() ?: ""
                val popup = listOf("Dialog", "Popup", "BottomSheet", "Menu", "Sheet").any { cls.contains(it) }
                if (popup || System.currentTimeMillis() - longAt < 3000) main.postDelayed({ scanMenu() }, 200)
            }
            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED ->
                if (txt.contains("đã sao chép") || txt.contains("copied")) copiedAt = System.currentTimeMillis()
        }
    }

    private fun isCopyWord(t: String): Boolean {
        val s = t.trim().lowercase()
        if (s.contains("liên kết") || s.contains("link")) return false
        return s in COPY_WORDS || s.startsWith("sao chép")
    }

    // ---------- Nút "Đọc" gắn vào menu giữ của app khác ----------

    private var longAt = 0L
    private var chip: TextView? = null
    private val hideChipTask = Runnable { hideChip() }

    /** Tìm mục "Sao chép" đang hiện trong menu của app; có thì hiện nút "Đọc" ngay cạnh. */
    private fun scanMenu() {
        if (chip != null) return
        val copy = findCopyNode() ?: return
        val r = Rect(); copy.getBoundsInScreen(r)
        showChip(r)
    }

    private fun findCopyNode(): AccessibilityNodeInfo? {
        var found: AccessibilityNodeInfo? = null
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || found != null || depth > 40 || !n.isVisibleToUser) return
            val t = (n.text ?: n.contentDescription)?.toString()
            if (t != null && t.length <= 30 && isCopyWord(t)) {
                var c: AccessibilityNodeInfo? = n
                var k = 0
                while (c != null && !c.isClickable && k < 4) { c = c.parent; k++ }
                if (c != null && c.isClickable) { found = c; return }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        runCatching {
            for (w in windows) {
                if (w.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
                val root = w.root ?: continue
                if (root.packageName == packageName) continue
                walk(root, 0)
                if (found != null) break
            }
        }
        return found
    }

    private fun showChip(anchor: Rect) {
        val c = TextView(this).apply {
            text = "🔊 Đọc"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(16), 0, dp(16), 0)
            elevation = dp(8).toFloat()
            background = GradientDrawable().apply { setColor(0xF20F2A44.toInt()); cornerRadius = dp(22).toFloat() }
            contentDescription = "Đọc to đoạn này"
        }
        val h = dp(44)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, h,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // Đặt ngay trên mục "Sao chép"; sát mép trên thì đặt bên dưới.
            x = anchor.left.coerceAtLeast(dp(8))
            y = if (anchor.top - h - dp(6) > dp(24)) anchor.top - h - dp(6) else anchor.bottom + dp(6)
        }
        c.setOnClickListener { readViaCopy() }
        chip = c
        runCatching { wm.addView(c, lp) }.onFailure { chip = null; return }
        c.scaleX = 0.6f; c.scaleY = 0.6f; c.alpha = 0f
        c.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(140).start()
        main.removeCallbacks(hideChipTask)
        main.postDelayed(hideChipTask, 7000)
    }

    private fun hideChip() {
        main.removeCallbacks(hideChipTask)
        chip?.let { runCatching { wm.removeView(it) } }
        chip = null
    }

    /** Bấm hộ mục "Sao chép" của app, rồi đọc đoạn vừa chép. */
    private fun readViaCopy() {
        val copy = findCopyNode()
        hideChip()
        if (copy == null || !copy.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            Speaker.speak(listOf("Không bấm được Sao chép trong app này.")); return
        }
        copiedAt = 0
        main.postDelayed({
            startActivity(Intent(this, ClipActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS))
        }, 300)
    }

    // ---------- Nút nổi ----------

    private enum class State { IDLE, SPEAKING, PICK, STORY }
    private val BUBBLE = 64

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        val prefs = getSharedPreferences("doc", 0)
        val b = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 26f
            setTextColor(Color.WHITE)
            elevation = dp(10).toFloat()
            contentDescription = "Đọc to"
        }
        val size = dp(BUBBLE)
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt("bx", resources.displayMetrics.widthPixels - size - dp(4))
            y = prefs.getInt("by", resources.displayMetrics.heightPixels * 35 / 100)
        }
        clamp(lp, size)
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        val longMs = ViewConfiguration.getLongPressTimeout().toLong()
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
        var moved = false; var longFired = false
        val longPress = Runnable { longFired = true; b.performHapticFeedback(0); enterPick() }
        b.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY; startX = lp.x; startY = lp.y
                    moved = false; longFired = false
                    v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(80).start()
                    main.postDelayed(longPress, longMs)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downX; val dy = ev.rawY - downY
                    if (!moved && (abs(dx) > slop || abs(dy) > slop)) { moved = true; main.removeCallbacks(longPress) }
                    if (moved) { lp.x = startX + dx.toInt(); lp.y = startY + dy.toInt(); wm.updateViewLayout(v, lp) }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(longPress)
                    v.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
                    if (moved) snapToEdge()
                    else if (!longFired && ev.actionMasked == MotionEvent.ACTION_UP) onTap()
                }
            }
            true
        }
        bubble = b; bubbleLp = lp
        wm.addView(b, lp)
        paint(State.IDLE)
    }

    /**
     * Giữ nút trong màn hình. Fold mở rộng ~2 lần khi mở: vị trí lưu lúc mở máy nằm ngoài màn khi gập,
     * nên trước đây nút "mất" dù quyền vẫn bật.
     */
    private fun clamp(lp: WindowManager.LayoutParams, size: Int) {
        val w = resources.displayMetrics.widthPixels
        val h = resources.displayMetrics.heightPixels
        lp.x = if (lp.x + size / 2 < w / 2) dp(4) else w - size - dp(4)
        lp.y = lp.y.coerceIn(dp(24), maxOf(dp(24), h - size - dp(24)))
    }

    /** Hiện/ẩn nút nổi theo lựa chọn ở thông báo ghim. Ẩn thì dừng đọc. */
    fun applyBubble() {
        main.post {
            if (Pin.shown(this)) {
                if (bubble == null) showBubble()
            } else {
                if (story) stopStory()
                Speaker.stop()
                removePicker(); hideChip()
                bubble?.let { runCatching { wm.removeView(it) } }
                bubble = null
            }
            Pin.post(this)
        }
    }

    /** Đưa nút về chỗ mặc định (nút "Hiện lại nút nổi" trong app). */
    fun resetBubble() {
        main.post {
            getSharedPreferences("doc", 0).edit().remove("bx").remove("by").putBoolean("bubble_on", true).apply()
            Pin.post(this)
            bubble?.let { runCatching { wm.removeView(it) } }
            bubble = null
            showBubble()
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // Gập/mở máy hoặc xoay màn: đặt lại nút vào trong màn hình mới.
        main.postDelayed({
            val b = bubble ?: return@postDelayed; val lp = bubbleLp ?: return@postDelayed
            clamp(lp, dp(BUBBLE))
            runCatching { wm.updateViewLayout(b, lp) }
        }, 300)
    }

    private fun snapToEdge() {
        val b = bubble ?: return; val lp = bubbleLp ?: return
        val w = resources.displayMetrics.widthPixels
        lp.x = if (lp.x + b.width / 2 < w / 2) dp(4) else w - b.width - dp(4)
        lp.y = lp.y.coerceIn(dp(24), resources.displayMetrics.heightPixels - b.height - dp(24))
        wm.updateViewLayout(b, lp)
        getSharedPreferences("doc", 0).edit().putInt("bx", lp.x).putInt("by", lp.y).apply()
    }

    private fun paint(s: State) {
        val b = bubble ?: return
        val (bg, icon) = when (s) {
            State.IDLE -> 0xFF111418.toInt() to "🔊"
            State.SPEAKING -> 0xFF1F9D8A.toInt() to "■"
            State.PICK -> 0xFFE0803A.toInt() to "☝"
            State.STORY -> 0xFF6D4AC2.toInt() to "📖"
        }
        // Nút to, dày, đặc màu (kiểu nút nổi Wispr Flow): nền đặc + viền trắng dày.
        b.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL; setColor(bg); setStroke(dp(3), 0xF2FFFFFF.toInt())
        }
        b.text = icon
    }

    private fun onTap() {
        if (picker != null) { removePicker(); return }
        if (story) { stopStory(); return }
        if (Speaker.speaking) { Speaker.stop(); return }
        val sel = selectedText()
        if (sel != null) { Speaker.speak(listOf(sel)); return }
        if (System.currentTimeMillis() - copiedAt < 120_000) {
            copiedAt = 0
            // Màn trong suốt đọc bộ nhớ tạm (Android chỉ cho app đang hiện đọc).
            startActivity(Intent(this, ClipActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS))
            return
        }
        val texts = pageTexts()
        if (StoryText.isStoryPage(texts)) { startStory(); return }
        // Cổng quảng cáo che cả chương (truyenmoi.app): bấm "Bỏ qua, đọc tiếp" rồi xem lại
        if (texts.any { StoryText.isGate(it) } && dismissAds()) {
            main.postDelayed({ if (StoryText.isStoryPage(pageTexts())) startStory() else readScreen() }, 900)
            return
        }
        readScreen()
    }

    // ---------- Chế độ đọc truyện (truyenmoi.app và trang truyện cùng kiểu) ----------

    @Volatile private var story = false
    @Volatile private var storyBusy = false
    private var storyTitle = ""
    private val storyRead = HashSet<String>()
    private var stuck = 0

    /** Chữ của cả trang theo thứ tự trong trang, gồm cả phần chưa cuộn tới (trình duyệt vẫn cho đọc). */
    private fun pageTexts(): List<String> {
        val out = ArrayList<String>()
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 300) return
            val t = n.text?.toString()?.takeIf { it.isNotBlank() } ?: n.contentDescription?.toString()?.takeIf { it.isNotBlank() }
            if (t != null && !n.isEditable && !n.isPassword) out.add(t)
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        for (root in appRoots()) walk(root, 0)
        return out
    }

    private fun startStory() {
        story = true; storyTitle = ""; storyRead.clear(); stuck = 0; adTaps = 0
        keepScreenOn(true)
        paint(State.STORY)
        storyStep()
    }

    private fun stopStory() {
        story = false; storyBusy = false
        keepScreenOn(false)
        Speaker.stop()
        paint(State.IDLE)
    }

    /** Một bước: đọc đoạn chưa đọc; hết chương thì bấm "Chương sau" và chờ chương mới. */
    private fun storyStep() {
        if (!story) return
        storyBusy = true
        // Quảng cáo che trang (cửa sổ nổi, cổng "Bỏ qua, đọc tiếp"): bấm đóng rồi đọc tiếp
        if (adTaps < 6 && dismissAds()) { adTaps++; main.postDelayed({ storyStep() }, 800); return }
        val c = StoryText.chapter(pageTexts())
        if (c != null && c.title != storyTitle) { storyTitle = c.title; storyRead.clear(); stuck = 0; adTaps = 0 }
        val fresh = c?.paragraphs?.filter { storyRead.add(it) } ?: emptyList()
        if (c != null && fresh.isNotEmpty()) {
            val parts = if (storyRead.size == fresh.size) listOf(c.title) + fresh else fresh
            storyBusy = false
            Speaker.speak(parts)
            return
        }
        // Trang chưa cho thấy hết chương: cuộn xuống để trình duyệt nạp tiếp.
        if (c != null && !c.complete && stuck < 3 && scrollForward()) {
            stuck++
            main.postDelayed({ storyStep() }, 700)
            return
        }
        val next = findNext()
        if (next == null || !next.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            storyBusy = false
            Speaker.speak(listOf("Hết chương, không thấy nút chương sau."))
            story = false; keepScreenOn(false)
            return
        }
        adTaps = 0
        waitNewChapter(storyTitle, System.currentTimeMillis())
    }

    private fun waitNewChapter(old: String, since: Long) {
        if (!story) return
        if (adTaps < 6 && dismissAds()) adTaps++   // chương mới thường mở kèm cổng/cửa sổ quảng cáo
        val c = StoryText.chapter(pageTexts())
        if (c != null && c.title != old && c.paragraphs.isNotEmpty()) { storyStep(); return }
        if (System.currentTimeMillis() - since > 20_000) {
            storyBusy = false
            Speaker.speak(listOf("Chương sau chưa tải được, đã dừng."))
            story = false; keepScreenOn(false)
            return
        }
        main.postDelayed({ waitNewChapter(old, since) }, 600)
    }

    private var adTaps = 0

    /** Bấm nút đóng quảng cáo / bỏ qua cổng quảng cáo nếu có. Chỉ dùng ở chế độ truyện. */
    private fun dismissAds(): Boolean {
        var hit = false
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || hit || depth > 300) return
            val t = (n.text ?: n.contentDescription)?.toString()?.trim()?.lowercase()
            if (t != null && t in StoryText.DISMISS && n.isVisibleToUser) {
                var c: AccessibilityNodeInfo? = n; var k = 0
                while (c != null && !c.isClickable && k < 3) { c = c.parent; k++ }
                if (c != null && c.isClickable && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { hit = true; return }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        for (root in appRoots()) { walk(root, 0); if (hit) break }
        return hit
    }

    private fun findNext(): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestRank = 99
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 300) return
            val t = (n.text ?: n.contentDescription)?.toString()?.trim()?.lowercase()
            if (t != null && t in StoryText.NEXT) {
                val rank = if (t == "chương sau") 0 else 1
                var c: AccessibilityNodeInfo? = n; var k = 0
                while (c != null && !c.isClickable && k < 4) { c = c.parent; k++ }
                // Lấy nút ở cuối trang (lần gặp sau cùng) vì nằm ngay dưới nội dung.
                if (c != null && c.isClickable && rank <= bestRank) { best = c; bestRank = rank }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        for (root in appRoots()) walk(root, 0)
        return best
    }

    private fun scrollForward(): Boolean {
        var done = false
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || done || depth > 300) return
            if (n.isScrollable && n.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD }) {
                if (n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) { done = true; return }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        for (root in appRoots()) walk(root, 0)
        return done
    }

    /** Giữ màn hình sáng khi đang nghe truyện (trình duyệt chỉ chuyển chương được khi màn còn sáng). */
    private fun keepScreenOn(on: Boolean) {
        val b = bubble ?: return; val lp = bubbleLp ?: return
        lp.flags = if (on) lp.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            else lp.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON.inv()
        runCatching { wm.updateViewLayout(b, lp) }
    }

    // ---------- Đọc ----------

    /** Đọc mọi nội dung trên màn hình. Gọi từ nút nổi hoặc từ ClipActivity khi không có đoạn vừa chép. */
    fun readScreen() {
        main.postDelayed({
            if (expandSeeMore()) main.postDelayed({ speakArea(null) }, 450) else speakArea(null)
        }, 120)
    }

    private fun speakArea(area: Block?) {
        val all = collect()
        lastDump = dump(all)
        val parts = ContentFilter.pick(all, area)
        if (parts.isEmpty()) Speaker.speak(listOf("Không thấy nội dung để đọc.")) else Speaker.speak(parts)
    }

    private fun appRoots(): List<AccessibilityNodeInfo> {
        val out = ArrayList<AccessibilityNodeInfo>()
        runCatching {
            for (w in windows) {
                if (w.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) continue
                w.root?.let { if (it.packageName != packageName) out.add(it) }
            }
        }
        if (out.isEmpty()) rootInActiveWindow?.let { if (it.packageName != packageName) out.add(it) }
        return out
    }

    /** Lấy mọi khối chữ đang hiện trên màn hình kèm vị trí. */
    private fun collect(): List<Block> {
        val blocks = ArrayList<Block>()
        val r = Rect()
        fun textOf(n: AccessibilityNodeInfo): String? =
            if (n.isEditable || n.isPassword) null
            else n.text?.toString()?.takeIf { it.isNotBlank() } ?: n.contentDescription?.toString()?.takeIf { it.isNotBlank() }
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            // Trang web và Facebook lồng rất sâu: giới hạn cũ 60 tầng làm rơi cả bài.
            if (n == null || depth > 300) return
            if (!n.isVisibleToUser) return
            val t = textOf(n)
            if (t != null) {
                n.getBoundsInScreen(r)
                blocks.add(Block(t, r.left, r.top, r.right, r.bottom, n.isClickable))
            }
            // Đoạn văn trên web bị cắt thành nhiều mẩu nhỏ (chữ thường + link + chữ đậm):
            // gộp các mẩu lá liền nhau của cùng một khung thành một câu, để bộ lọc không bỏ từng mẩu ngắn.
            val leaves = ArrayList<String>()
            var lt = Int.MAX_VALUE; var ll = Int.MAX_VALUE; var lr = 0; var lb = 0
            fun flush() {
                if (leaves.size >= 2) blocks.add(Block(leaves.joinToString(" "), ll, lt, lr, lb, false))
                else if (leaves.size == 1) blocks.add(Block(leaves[0], ll, lt, lr, lb, lastLeafClickable))
                leaves.clear(); lt = Int.MAX_VALUE; ll = Int.MAX_VALUE; lr = 0; lb = 0
            }
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                if (t == null && c.childCount == 0 && c.isVisibleToUser) {
                    val ct = textOf(c)
                    if (ct != null) {
                        c.getBoundsInScreen(r)
                        leaves.add(ct.trim()); lastLeafClickable = c.isClickable
                        lt = minOf(lt, r.top); ll = minOf(ll, r.left); lr = maxOf(lr, r.right); lb = maxOf(lb, r.bottom)
                        continue
                    }
                }
                flush()
                walk(c, depth + 1)
            }
            flush()
        }
        for (root in appRoots()) walk(root, 0)
        return blocks
    }

    private var lastLeafClickable = false

    /** Bản ghi các khối chữ của lần đọc gần nhất, để anh chép gửi Claude khi app đọc sai (chỉ giữ trong máy). */
    private fun dump(b: List<Block>) = buildString {
        append("app: ").append(appRoots().firstOrNull()?.packageName).append('\n')
        for (x in b) append("[${x.left},${x.top},${x.right},${x.bottom}${if (x.clickable) ",bấm" else ""}] ")
            .append(x.text.replace('\n', ' ').take(160)).append('\n')
    }

    /** Đoạn chữ đang được bôi chọn (nếu có). */
    private fun selectedText(): String? {
        var found: String? = null
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || found != null || depth > 300) return
            val s = n.textSelectionStart; val e = n.textSelectionEnd
            val t = n.text
            if (t != null && s >= 0 && e > s && e <= t.length) { found = t.subSequence(s, e).toString(); return }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        for (root in appRoots()) walk(root, 0)
        return found?.takeIf { it.isNotBlank() }
    }

    /** Bấm các nút "Xem thêm" đứng riêng đang hiện để mở hết bài. Trả về true nếu đã bấm. */
    private fun expandSeeMore(): Boolean {
        var clicked = false
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 300 || !n.isVisibleToUser) return
            val t = n.text?.toString()?.trim()?.lowercase()
            if (t != null && t in EXPAND_WORDS && n.isClickable) {
                if (n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) clicked = true
                return
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        for (root in appRoots()) walk(root, 0)
        return clicked
    }

    // ---------- Chế độ chạm một bài ----------

    @SuppressLint("ClickableViewAccessibility")
    private fun enterPick() {
        Speaker.stop()
        removePicker()
        // Lớp mờ + dòng chữ hướng dẫn, để anh biết đang ở chế độ "chạm một bài để đọc bài đó".
        val v = android.widget.FrameLayout(this).apply {
            setBackgroundColor(0x14000000)
            addView(TextView(this@ReaderService).apply {
                text = "Chạm vào bài muốn nghe\nChạm nút cam để huỷ"
                textSize = 16f; gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(dp(20), dp(12), dp(20), dp(12))
                background = GradientDrawable().apply { setColor(0xE60F2A44.toInt()); cornerRadius = dp(18).toFloat() }
            }, android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(80) })
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        v.setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_UP) {
                val x = ev.rawX.toInt(); val y = ev.rawY.toInt()
                removePicker()
                main.postDelayed({ readPostAt(x, y) }, 80)
            }
            true
        }
        picker = v
        wm.addView(v, lp)
        // Đưa nút nổi lên trên lớp chọn để chạm lại nút là thoát.
        bubble?.let { b -> runCatching { wm.removeView(b); wm.addView(b, bubbleLp) } }
        paint(State.PICK)
        main.postDelayed({ if (picker === v) removePicker() }, 8000)
    }

    private fun removePicker() {
        picker?.let { runCatching { wm.removeView(it) } }
        if (picker != null) paint(if (Speaker.speaking) State.SPEAKING else State.IDLE)
        picker = null
    }

    /** Tìm khung bài viết chứa điểm chạm: đi ngược lên từ phần tử nhỏ nhất ở điểm đó. */
    private fun readPostAt(x: Int, y: Int) {
        val screenH = resources.displayMetrics.heightPixels
        val r = Rect()
        var deepest: AccessibilityNodeInfo? = null
        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 300 || !n.isVisibleToUser) return
            n.getBoundsInScreen(r)
            if (!r.contains(x, y)) return
            deepest = n
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
        }
        for (root in appRoots()) walk(root, 0)
        val all = collect()
        var node = deepest
        var best: Rect? = null
        while (node != null) {
            node.getBoundsInScreen(r)
            if (r.height() > screenH * 0.8) break
            best = Rect(r)
            // Khung có đủ chữ nội dung là đủ, không lan sang bài khác.
            val area = Block("", r.left, r.top, r.right, r.bottom)
            val got = ContentFilter.pick(all, area)
            if (got.sumOf { ContentFilter.words(it) } >= 12 && r.height() > screenH * 0.15) break
            node = node.parent
        }
        val b = best ?: return speakArea(null)
        speakArea(Block("", b.left, b.top, b.right, b.bottom))
    }
}

package vn.docto.app

import vn.docto.app.vieneu.VieNeuVoice
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Màn cài đặt duy nhất: bật nút nổi, chọn giọng + tốc độ, nghe thử. Dùng hằng ngày không cần mở màn này. */
class MainActivity : Activity() {
    private val ink = 0xFF0F2A44.toInt()
    private val teal = 0xFF1F9D8A.toInt()
    private val bg = 0xFFF4F6F8.toInt()
    private lateinit var col: LinearLayout
    private var update: Updater.Info? = null
    private var updating = false
    private var scroller: ScrollView? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Speaker.init(this)
        LocalVoice.cleanup(this)
        window.statusBarColor = bg
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i) }

    override fun onResume() {
        super.onResume()
        Guard.check(this)
        if (intent?.getBooleanExtra("enable", false) == true && !serviceOn()) {
            intent.removeExtra("enable"); openA11y()
        }
        Speaker.onUi = { runOnUiThread { render() } }
        VieNeuVoice.onStatus = { runOnUiThread { render() } }
        if (Speaker.voice(this) == "local" && Speaker.localPack(this) == "vieneu") VieNeuVoice.preload(this)
        render()
        Thread {
            val i = Updater.fetch()
            if (i != null && i.code > Updater.current(this)) runOnUiThread { update = i; render() }
        }.start()
    }

    override fun onPause() {
        super.onPause()
        Speaker.onUi = null; VieNeuVoice.onStatus = null
    }

    private fun doUpdate(i: Updater.Info) {
        if (!packageManager.canRequestPackageInstalls()) {
            Toast.makeText(this, "Bật \"Cho phép từ nguồn này\" rồi quay lại bấm Cập nhật", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        updating = true; render()
        Thread {
            val f = Updater.download(this, i)
            runOnUiThread {
                updating = false; render()
                if (f != null) Updater.install(this, f)
                else Toast.makeText(this, "Tải bản mới chưa được, thử lại sau", Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    private fun serviceOn(): Boolean {
        val want = ComponentName(this, ReaderService::class.java).flattenToString()
        val list = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return list.split(':').any { it.equals(want, true) }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(16), dp(18), dp(16))
        background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(18).toFloat() }
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) }
    }

    private fun text(s: String, size: Float, color: Int = ink, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        typeface = Ui.font(this@MainActivity, if (bold) 700 else 400)
        setLineSpacing(0f, 1.25f)
    }

    private fun button(s: String, fill: Int, onClick: () -> Unit) = Button(this).apply {
        text = s; isAllCaps = false; textSize = 15f; typeface = Ui.font(this@MainActivity, 600)
        setTextColor(if (fill == Color.WHITE) ink else Color.WHITE)
        background = GradientDrawable().apply {
            setColor(fill); cornerRadius = dp(14).toFloat()
            if (fill == Color.WHITE) setStroke(dp(1), 0xFFD5DCE3.toInt())
        }
        minHeight = dp(52)
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) }
        setOnClickListener { onClick() }
    }

    private fun render() {
        val on = serviceOn()
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(28), dp(16), dp(24))
        }
        col.addView(text("Đọc", 30f, bold = true))
        col.addView(text("Đọc to bài viết trên màn hình, bỏ tên, menu, số đếm.", 15f, 0xFF5B6B7B.toInt()).apply {
            setPadding(0, dp(4), 0, dp(18))
        })

        update?.let { i ->
            card().also { c ->
                (c.background as GradientDrawable).setColor(0xFFE6F5F2.toInt())
                c.addView(text("Có bản mới ${i.name}", 18f, teal, true))
                if (i.notes.isNotBlank()) c.addView(text(i.notes, 14f))
                c.addView(button(if (updating) "Đang tải…" else "Cập nhật", teal) { if (!updating) doUpdate(i) })
                col.addView(c)
            }
        }

        // Thời gian nghe: tóm tắt, chạm để mở trang thống kê
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(18), dp(18), dp(18))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF123456.toInt(), 0xFF0F2A44.toInt(), 0xFF0B2036.toInt())).apply { cornerRadius = dp(24).toFloat() }
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) }
            val today = Stats.day(this@MainActivity, java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()))
            val m = Stats.thisMonth(this@MainActivity)
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(text("HÔM NAY NGHE", 11f, Ui.HERO_MUTE).apply { typeface = Ui.font(this@MainActivity, 600); letterSpacing = 0.12f })
                addView(TextView(this@MainActivity).apply {
                    text = Ui.dur(this@MainActivity, today.ms, 36, 15, Color.WHITE, Ui.HERO_MUTE); setPadding(0, dp(6), 0, dp(6))
                })
                addView(TextView(this@MainActivity).apply {
                    text = Ui.dur(this@MainActivity, m.ms, 13, 13, Ui.MINT, Ui.MINT).let { "Tháng này  " + it }
                    setTextColor(Ui.MINT); textSize = 13f; typeface = Ui.font(this@MainActivity, 600)
                })
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(TextView(this@MainActivity).apply {
                text = "›"; textSize = 20f; setTextColor(Ui.MINT); gravity = Gravity.CENTER; typeface = Ui.font(this@MainActivity, 600)
                background = GradientDrawable().apply { setColor(0x1AFFFFFF); cornerRadius = dp(20).toFloat() }
            }, LinearLayout.LayoutParams(dp(40), dp(40)))
            setOnClickListener { startActivity(Intent(this@MainActivity, StatsActivity::class.java)) }
            col.addView(this)
        }

        // 1. Nút nổi
        card().also { c ->
            val alive = on && ReaderService.instance != null
            c.addView(text(when {
                alive -> "● Nút nổi đang bật"
                on -> "◐ Quyền đã bật nhưng dịch vụ đang dừng"
                else -> "○ Nút nổi chưa bật"
            }, 18f, if (alive) teal else 0xFFC2410C.toInt(), true))
            if (on && !alive) c.addView(text("Máy đã tự dừng Đọc (thường sau cập nhật hoặc tiết kiệm pin). Chạm nút dưới, tắt rồi bật lại công tắc Đọc.", 15f).apply { setPadding(0, dp(6), 0, 0) })
            if (!on) {
                c.addView(text("Bật một lần: chạm nút dưới, chọn \"Đọc: nút đọc to\", bật công tắc.", 15f).apply { setPadding(0, dp(6), 0, 0) })
                c.addView(button("Bật nút nổi", ink) { openA11y() })
                c.addView(text("Nếu mục bị mờ không bật được: chạm nút dưới, chọn ⋮ ở góc trên › \"Cho phép cài đặt bị hạn chế\", rồi bật lại.", 13f, 0xFF5B6B7B.toInt()).apply { setPadding(0, dp(12), 0, 0) })
                c.addView(button("Mở thông tin ứng dụng", Color.WHITE) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                })
            } else {
                c.addView(button("Không thấy nút nổi? Hiện lại", ink) {
                    val svc = ReaderService.instance
                    if (svc != null) { svc.resetBubble(); Toast.makeText(this, "Nút nổi đã về mép phải màn hình", Toast.LENGTH_SHORT).show() }
                    else { Toast.makeText(this, "Dịch vụ đang dừng: tắt rồi bật lại công tắc Đọc", Toast.LENGTH_LONG).show(); openA11y() }
                })
                c.addView(button("Tắt hoặc chỉnh", Color.WHITE) { openA11y() })
            }
            col.addView(c)
        }

        // 2. Giọng đọc
        card().also { c ->
            val v = Speaker.voice(this)
            c.addView(text("Giọng đọc", 18f, bold = true))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
            listOf("google" to "Google\ntrong máy", "local" to "Tải về máy\nmiễn phí", "gemini" to "Gemini\nAlgieba").forEach { (id, name) ->
                row.addView(chip(name, v == id, dp(56)) {
                    prefs().edit().putString("voice", id).putString("gerr", "").apply()
                    render()
                    val ok = when (id) {
                        "gemini" -> Speaker.geminiKey(this).isNotBlank()
                        "local" -> if (Speaker.localPack(this) == "vieneu") VieNeuVoice.installed(this)
                            else LocalVoice.pack(Speaker.localPack(this))?.let { LocalVoice.installed(this, it) } == true
                        else -> true
                    }
                    if (ok) sample()
                })
            }
            c.addView(row)
            // Tốc độ + Nghe thử ngay dưới chọn giọng: chọn xong nghe được liền, không phải cuộn
            c.addView(text("Tốc độ", 13f, 0xFF5B6B7B.toInt()).apply { setPadding(0, dp(14), 0, 0) })
            val sp = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(6), 0, 0) }
            val cur = Speaker.rate(this)
            listOf("Chậm" to 1.0f, "Vừa" to 1.25f, "Nhanh" to 1.5f, "Rất nhanh" to 1.8f).forEach { (name, r) ->
                sp.addView(chip(name, abs(cur - r) < 0.01f, dp(44)) { Speaker.setRate(this, r); render(); sample() })
            }
            c.addView(sp)
            // Đang đọc thì nút thành Dừng, ngay trong app (không phải tìm nút nổi)
            val label = when {
                Speaker.speaking && VieNeuVoice.warming -> "Đang nạp giọng…  ■ Dừng"
                Speaker.speaking -> "■  Dừng đọc thử"
                else -> "▶  Nghe thử"
            }
            c.addView(button(label, if (Speaker.speaking) 0xFFC2410C.toInt() else teal) {
                if (Speaker.speaking) Speaker.stop() else sample()
            })
            if (v == "google" && Speaker.ready && !Speaker.viOk) {
                c.addView(text("Chưa thấy giọng tiếng Việt. Chạm nút dưới để tải giọng Việt của Google.", 13f, 0xFFC2410C.toInt()).apply { setPadding(0, dp(12), 0, 0) })
                c.addView(button("Cài giọng tiếng Việt", Color.WHITE) {
                    runCatching { startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).setPackage("com.google.android.tts")) }
                        .onFailure { runCatching { startActivity(Intent("com.android.settings.TTS_SETTINGS")) } }
                })
            }
            val err = Speaker.lastError(this)
            if (err.isNotBlank() && v != "google") c.addView(text("Lần trước giọng này lỗi, đã đọc bằng giọng Google: $err", 12f, 0xFFC2410C.toInt()).apply { setPadding(0, dp(8), 0, 0) })
            when (v) {
                "google" -> c.addView(note("Có sẵn trong máy, miễn phí, đọc ngay."))
                "local" -> localVoices(c)
                else -> geminiBox(c)
            }
            col.addView(c)
        }

        // 4. Cách dùng
        card().also { c ->
            c.addView(text("Cách dùng", 18f, bold = true))
            c.addView(text(
                "• Chạm nút nổi: đọc mọi bài trên màn hình. Chạm lần nữa: dừng.\n" +
                    "• Giữ nút nổi rồi chạm vào một bài: chỉ đọc bài đó.\n" +
                    "• Đang mở một chương truyện (vd truyenmoi.app): chạm nút là nghe cả chương, hết tự sang chương sau. Màn hình giữ sáng; chạm nút 📖 để dừng.\n" +
                    "• Giữ chữ để chọn → mục \"Đọc\" trên thanh Sao chép (có thể nằm trong ⋮).\n" +
                    "• Giữ vào bài, bình luận, tin nhắn: menu của app hiện kèm nút \"🔊 Đọc\" ngay trên mục Sao chép.\n" +
                    "• Kéo nút nổi để dời chỗ.", 15f,
            ).apply { setPadding(0, dp(8), 0, 0) })
            col.addView(c)
        }
        // App đọc sai trang nào: chép dữ liệu lần đọc vừa rồi gửi Claude để sửa bộ lọc
        if (ReaderService.lastDump.isNotBlank()) col.addView(TextView(this).apply {
            text = "Đọc sai? Chạm để chép dữ liệu lần đọc vừa rồi, rồi dán gửi Claude"
            textSize = 13f; setTextColor(teal); gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0)
            setOnClickListener {
                val cm = getSystemService(android.content.ClipboardManager::class.java)
                cm.setPrimaryClip(android.content.ClipData.newPlainText("doc-du-lieu", ReaderService.lastDump))
                Toast.makeText(this@MainActivity, "Đã chép. Dán vào tin nhắn gửi Claude.", Toast.LENGTH_LONG).show()
            }
        })
        col.addView(text("Bản ${packageManager.getPackageInfo(packageName, 0).versionName} · không lưu chữ đã đọc", 12f, 0xFF8A97A5.toInt()).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0)
        })

        val wrap = FrameLayout(this).apply {
            addView(col, FrameLayout.LayoutParams(minOf(MATCH_PARENT.let { resources.displayMetrics.widthPixels }, dp(560)), WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
        }
        val keepY = scroller?.scrollY ?: 0
        val sv = ScrollView(this).apply { setBackgroundColor(bg); addView(wrap) }
        scroller = sv
        setContentView(sv)
        sv.post { sv.scrollTo(0, keepY) }
    }

    private fun prefs() = getSharedPreferences("doc", 0)

    private fun note(s: String) = text(s, 13f, 0xFF5B6B7B.toInt()).apply { setPadding(0, dp(10), 0, 0) }

    private fun chip(name: String, sel: Boolean, h: Int, onClick: () -> Unit) = TextView(this).apply {
        text = name; textSize = 14f; gravity = Gravity.CENTER; typeface = Ui.font(this@MainActivity, 500)
        setTextColor(if (sel) Color.WHITE else ink)
        background = GradientDrawable().apply { setColor(if (sel) teal else 0xFFEEF2F5.toInt()); cornerRadius = dp(12).toFloat() }
        minHeight = h
        layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
        setOnClickListener { onClick() }
    }

    /** Danh sách bộ giọng tải về máy: tải, chọn, chọn người đọc, xoá. */
    private fun localVoices(c: LinearLayout) {
        c.addView(note("Giọng mã nguồn mở, tải một lần rồi đọc không cần mạng, miễn phí mãi. Nên tải qua Wi-Fi."))
        val cur = Speaker.localPack(this)
        if (VieNeuVoice.supported()) vieneuBox(c, cur)
        else c.addView(text("Giọng VieNeu chưa chạy được trên máy này: ${vn.docto.app.vieneu.VieNeuBridge.error.take(120)}", 12f, 0xFFC2410C.toInt()).apply { setPadding(0, dp(8), 0, 0) })
        for (p in LocalVoice.PACKS) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                val selected = cur == p.id && LocalVoice.installed(this@MainActivity, p)
                background = GradientDrawable().apply {
                    setColor(if (selected) 0xFFE6F5F2.toInt() else 0xFFF7F9FA.toInt()); cornerRadius = dp(14).toFloat()
                    if (selected) setStroke(dp(2), teal)
                }
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) }
            }
            box.addView(text(p.name, 16f, bold = true))
            box.addView(text("${p.desc} · ${p.sizeMb} MB", 13f, 0xFF5B6B7B.toInt()))
            val prog = LocalVoice.progress[p.id]
            when {
                prog != null && prog in 0..99 -> box.addView(text("Đang tải… $prog%", 14f, teal, true).apply { setPadding(0, dp(8), 0, 0) })
                LocalVoice.installed(this, p) -> {
                    if (cur != p.id) box.addView(button("Dùng giọng này", teal) {
                        prefs().edit().putString("pack", p.id).putInt("sid", 0).putString("gerr", "").apply(); render(); sample()
                    })
                    else if (p.speakers > 1) {
                        box.addView(text("Người đọc (chạm là nghe luôn):", 13f).apply { setPadding(0, dp(8), 0, dp(4)) })
                        val sid = Speaker.localSid(this)
                        var line: LinearLayout? = null
                        for (k in 0 until p.speakers) {
                            if (k % 5 == 0) { line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, 0) }; box.addView(line) }
                            line!!.addView(chip(LocalVoice.SPEAKERS.getOrElse(k) { "${k + 1}" }, k == sid, dp(44)) {
                                prefs().edit().putInt("sid", k).apply(); render(); sample()
                            }.apply { textSize = 13f; isSingleLine = true })   // "Nam 2" không xuống dòng ở Fold gập
                        }
                    }
                    box.addView(TextView(this).apply {
                        text = "Xoá bộ giọng"; textSize = 13f; setTextColor(0xFF8A97A5.toInt()); setPadding(0, dp(10), 0, 0)
                        setOnClickListener { LocalVoice.delete(this@MainActivity, p); render() }
                    })
                }
                else -> {
                    if (prog == -1) box.addView(text("Tải chưa được, thử lại.", 13f, 0xFFC2410C.toInt()).apply { setPadding(0, dp(6), 0, 0) })
                    box.addView(button("Tải ${p.sizeMb} MB", Color.WHITE) {
                        prefs().edit().putString("pack", p.id).putInt("sid", 0).apply()
                        LocalVoice.download(this, p) { runOnUiThread { render(); if (LocalVoice.installed(this, p) && Speaker.voice(this) == "local") sample() } }
                    })
                }
            }
            c.addView(box)
        }
    }

    /** Giọng VieNeu (Ngọc Linh và 24 giọng khác): tải, chọn người đọc, xoá. */
    private fun vieneuBox(c: LinearLayout, cur: String) {
        val inst = VieNeuVoice.installed(this)
        val selected = cur == "vieneu" && inst
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(if (selected) 0xFFE6F5F2.toInt() else 0xFFF7F9FA.toInt()); cornerRadius = dp(14).toFloat()
                if (selected) setStroke(dp(2), teal)
            }
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) }
        }
        box.addView(text("VieNeu", 16f, bold = true))
        box.addView(text("25 người đọc, có Ngọc Linh · hợp nghe truyện · ${VieNeuVoice.SIZE_MB} MB", 13f, 0xFF5B6B7B.toInt()))
        val prog = VieNeuVoice.progress
        when {
            prog != null && prog in 0..99 -> box.addView(text("Đang tải… $prog%", 14f, teal, true).apply { setPadding(0, dp(8), 0, 0) })
            inst -> {
                if (cur != "vieneu") box.addView(button("Dùng giọng này", teal) {
                    prefs().edit().putString("pack", "vieneu").putString("gerr", "").apply(); render(); sample()
                })
                else {
                    box.addView(text("Người đọc (chạm là nghe luôn):", 13f).apply { setPadding(0, dp(8), 0, dp(4)) })
                    val vid = Speaker.vieneuVoice(this)
                    var line: LinearLayout? = null
                    for ((k, v) in VieNeuVoice.VOICES.withIndex()) {
                        if (k % 3 == 0) { line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, 0) }; box.addView(line) }
                        line!!.addView(chip("${v.name}\n${v.note}", v.id == vid, dp(52)) {
                            prefs().edit().putString("vvoice", v.id).apply(); render(); sample()
                        }.apply { textSize = 13f })
                    }
                    // Hàng cuối thiếu ô: thêm ô trống cho các ô đều cỡ
                    repeat((3 - VieNeuVoice.VOICES.size % 3) % 3) {
                        line?.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply { marginEnd = dp(6) } })
                    }
                }
                box.addView(TextView(this).apply {
                    text = "Xoá bộ giọng"; textSize = 13f; setTextColor(0xFF8A97A5.toInt()); setPadding(0, dp(10), 0, 0)
                    setOnClickListener { VieNeuVoice.delete(this@MainActivity); render() }
                })
            }
            else -> {
                if (prog == -1) box.addView(text("Tải chưa được, thử lại.", 13f, 0xFFC2410C.toInt()).apply { setPadding(0, dp(6), 0, 0) })
                box.addView(button("Tải ${VieNeuVoice.SIZE_MB} MB", Color.WHITE) {
                    prefs().edit().putString("pack", "vieneu").apply()
                    VieNeuVoice.download(this) { runOnUiThread { render(); if (VieNeuVoice.installed(this) && Speaker.voice(this) == "local") sample() } }
                })
            }
        }
        c.addView(box)
    }

    private fun geminiBox(c: LinearLayout) {
        c.addView(note("Giọng Google Gemini. Cần mạng và khoá; khoá miễn phí bị giới hạn số lượt mỗi ngày và Google được dùng nội dung gửi lên. Lỗi hoặc mất mạng thì tự đọc bằng giọng Google trong máy."))
        val key = EditText(this).apply {
            hint = "Dán khoá Gemini API"
            setText(Speaker.geminiKey(this@MainActivity))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            textSize = 15f
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) }
        }
        c.addView(key)
        c.addView(button("Lưu khoá và nghe thử", teal) {
            prefs().edit().putString("gkey", key.text.toString().trim()).putString("gerr", "").apply()
            render(); sample()
        })
        c.addView(button("Mở trang lấy khoá (Google AI Studio)", Color.WHITE) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
        })
        c.addView(text("Khoá chỉ lưu trong máy này.", 12f, 0xFF8A97A5.toInt()).apply { setPadding(0, dp(8), 0, 0) })
    }

    private fun dur(ms: Long): String {
        val m = ms / 60000
        return if (m < 60) "$m phút" else if (m % 60 == 0L) "${m / 60} giờ" else "${m / 60} giờ ${m % 60} phút"
    }

    /** Một kiểu số thống nhất: đủ số, dấu chấm ngăn cách. */
    private fun num(n: Long): String = String.format(java.util.Locale.US, "%,d", n).replace(',', '.')

    private fun abs(f: Float) = if (f < 0) -f else f

    private fun sample() = Speaker.speak(listOf("Xin chào anh. Đây là giọng đọc của app Đọc, tốc độ này đã vừa chưa?"))

    private fun openA11y() {
        val comp = ComponentName(this, ReaderService::class.java).flattenToString()
        val i = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            putExtra(":settings:fragment_args_key", comp)
            putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", comp) })
        }
        startActivity(i)
    }
}

package vn.docto.app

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

/** Màn cài đặt duy nhất: bật nút nổi, chọn tốc độ, nghe thử. Dùng hằng ngày không cần mở màn này. */
class MainActivity : Activity() {
    private val ink = 0xFF0F2A44.toInt()
    private val teal = 0xFF1F9D8A.toInt()
    private val bg = 0xFFF4F6F8.toInt()
    private lateinit var col: LinearLayout
    private var update: Updater.Info? = null
    private var updating = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Speaker.init(this)
        window.statusBarColor = bg
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        render()
        Thread {
            val i = Updater.fetch()
            if (i != null && i.code > Updater.current(this)) runOnUiThread { update = i; render() }
        }.start()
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
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setLineSpacing(0f, 1.25f)
    }

    private fun button(s: String, fill: Int, onClick: () -> Unit) = Button(this).apply {
        text = s; isAllCaps = false; textSize = 16f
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

        // 1. Nút nổi
        card().also { c ->
            c.addView(text(if (on) "● Nút nổi đang bật" else "○ Nút nổi chưa bật", 18f, if (on) teal else 0xFFC2410C.toInt(), true))
            if (!on) {
                c.addView(text("Bật một lần: chạm nút dưới, chọn \"Đọc: nút đọc to\", bật công tắc.", 15f).apply { setPadding(0, dp(6), 0, 0) })
                c.addView(button("Bật nút nổi", ink) { openA11y() })
                c.addView(text("Nếu mục bị mờ không bật được: chạm nút dưới, chọn ⋮ ở góc trên › \"Cho phép cài đặt bị hạn chế\", rồi bật lại.", 13f, 0xFF5B6B7B.toInt()).apply { setPadding(0, dp(12), 0, 0) })
                c.addView(button("Mở thông tin ứng dụng", Color.WHITE) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                })
            } else {
                c.addView(button("Tắt hoặc chỉnh", Color.WHITE) { openA11y() })
            }
            col.addView(c)
        }

        // 2. Giọng đọc
        card().also { c ->
            val v = Speaker.voice(this)
            c.addView(text("Giọng đọc", 18f, bold = true))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
            listOf("google" to "Google\ntrong máy", "gemini" to "Gemini\nAlgieba").forEach { (id, name) ->
                val sel = v == id
                row.addView(TextView(this).apply {
                    text = name; textSize = 15f; gravity = Gravity.CENTER
                    setTextColor(if (sel) Color.WHITE else ink)
                    background = GradientDrawable().apply {
                        setColor(if (sel) teal else 0xFFEEF2F5.toInt()); cornerRadius = dp(12).toFloat()
                    }
                    minHeight = dp(56)
                    layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
                    setOnClickListener {
                        getSharedPreferences("doc", 0).edit().putString("voice", id).putString("gerr", "").apply()
                        render(); if (id == "google" || Speaker.geminiKey(this@MainActivity).isNotBlank()) sample()
                    }
                })
            }
            c.addView(row)
            if (v == "google") {
                c.addView(text("Miễn phí, không cần mạng, đọc ngay.", 13f, 0xFF5B6B7B.toInt()).apply { setPadding(0, dp(10), 0, 0) })
            } else {
                c.addView(text("Giọng tự nhiên hơn. Cần mạng; mỗi đoạn đọc được gửi lên Google để tạo giọng (khoảng vài trăm đồng mỗi phút nghe nếu dùng khoá trả phí). Mất mạng hoặc lỗi thì tự chuyển sang giọng trong máy.", 13f, 0xFF5B6B7B.toInt()).apply { setPadding(0, dp(10), 0, 0) })
                val key = EditText(this).apply {
                    hint = "Dán khoá Gemini API"
                    setText(Speaker.geminiKey(this@MainActivity))
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                    textSize = 15f
                    layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) }
                }
                c.addView(key)
                c.addView(button("Lưu khoá và nghe thử", teal) {
                    getSharedPreferences("doc", 0).edit().putString("gkey", key.text.toString().trim()).putString("gerr", "").apply()
                    render(); sample()
                })
                c.addView(button("Mở trang lấy khoá (Google AI Studio)", Color.WHITE) {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
                })
                c.addView(text("Khoá chỉ lưu trong máy này.", 12f, 0xFF8A97A5.toInt()).apply { setPadding(0, dp(8), 0, 0) })
                val err = Speaker.lastError(this)
                if (err.isNotBlank()) c.addView(text("Lần trước Gemini lỗi, đã đọc bằng giọng trong máy: $err", 12f, 0xFFC2410C.toInt()).apply { setPadding(0, dp(8), 0, 0) })
            }
            col.addView(c)
        }

        // 3. Tốc độ + nghe thử
        card().also { c ->
            c.addView(text("Tốc độ đọc", 18f, bold = true))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
            val cur = Speaker.rate(this)
            listOf("Chậm" to 1.0f, "Vừa" to 1.25f, "Nhanh" to 1.5f, "Rất nhanh" to 1.8f).forEach { (name, r) ->
                val sel = abs(cur - r) < 0.01f
                row.addView(TextView(this).apply {
                    text = name; textSize = 15f; gravity = Gravity.CENTER
                    setTextColor(if (sel) Color.WHITE else ink)
                    background = GradientDrawable().apply {
                        setColor(if (sel) teal else 0xFFEEF2F5.toInt()); cornerRadius = dp(12).toFloat()
                    }
                    minHeight = dp(48)
                    layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
                    setOnClickListener { Speaker.setRate(this@MainActivity, r); render(); sample() }
                })
            }
            c.addView(row)
            c.addView(button("Nghe thử", teal) { sample() })
            if (Speaker.ready && !Speaker.viOk) {
                c.addView(text("Chưa thấy giọng tiếng Việt. Chạm nút dưới để tải giọng Việt của Google.", 13f, 0xFFC2410C.toInt()).apply { setPadding(0, dp(12), 0, 0) })
                c.addView(button("Cài giọng tiếng Việt", Color.WHITE) {
                    runCatching { startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).setPackage("com.google.android.tts")) }
                        .onFailure { runCatching { startActivity(Intent("com.android.settings.TTS_SETTINGS")) } }
                })
            }
            col.addView(c)
        }

        // 4. Cách dùng
        card().also { c ->
            c.addView(text("Cách dùng", 18f, bold = true))
            c.addView(text(
                "• Chạm nút nổi: đọc mọi bài trên màn hình. Chạm lần nữa: dừng.\n" +
                    "• Giữ nút nổi rồi chạm vào một bài: chỉ đọc bài đó.\n" +
                    "• Giữ chữ để chọn → mục \"Đọc\" trên thanh Sao chép (có thể nằm trong ⋮).\n" +
                    "• Giữ vào bài, bình luận, tin nhắn: menu của app hiện kèm nút \"🔊 Đọc\" ngay trên mục Sao chép.\n" +
                    "• Kéo nút nổi để dời chỗ.", 15f,
            ).apply { setPadding(0, dp(8), 0, 0) })
            col.addView(c)
        }
        col.addView(text("Bản ${packageManager.getPackageInfo(packageName, 0).versionName} · không lưu chữ đã đọc", 12f, 0xFF8A97A5.toInt()).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0)
        })

        val wrap = FrameLayout(this).apply {
            addView(col, FrameLayout.LayoutParams(minOf(MATCH_PARENT.let { resources.displayMetrics.widthPixels }, dp(560)), WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(bg); addView(wrap) })
    }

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

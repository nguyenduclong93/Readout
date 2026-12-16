package vn.docto.app

import android.app.Activity
import android.content.ClipboardManager
import android.os.Bundle

/**
 * Màn trong suốt, mở trong tích tắc khi chạm nút nổi. Android chỉ cho app đang hiện
 * đọc bộ nhớ tạm, nên cần màn này để lấy đoạn anh vừa "Sao chép" trong Facebook, IG...
 * Đoạn chép trong 2 phút gần nhất và chưa đọc thì đọc nó; ngược lại báo dịch vụ đọc màn hình.
 */
class ClipActivity : Activity() {
    private var done = false

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || done) return
        done = true
        var text: String? = null
        try {
            val cm = getSystemService(ClipboardManager::class.java)
            val desc = cm.primaryClipDescription
            val clip = cm.primaryClip
            val ts = desc?.timestamp ?: 0L
            val prefs = getSharedPreferences("doc", 0)
            val fresh = ts > 0 && System.currentTimeMillis() - ts < 120_000 && ts != prefs.getLong("clipTs", 0)
            if (fresh && clip != null && clip.itemCount > 0) {
                text = clip.getItemAt(0).coerceToText(this)?.toString()
                prefs.edit().putLong("clipTs", ts).apply()
            }
        } catch (e: Exception) { }
        finish()
        overridePendingTransition(0, 0)
        if (!text.isNullOrBlank()) Speaker.speak(listOf(text!!))
        else ReaderService.instance?.readScreen()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Speaker.init(this)
    }
}

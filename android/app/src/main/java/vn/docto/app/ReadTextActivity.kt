package vn.docto.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Mục "Đọc" trong thanh chọn chữ của Android (cạnh Sao chép, Chia sẻ...).
 * Nhận đoạn đã chọn, đọc to rồi đóng ngay, không đổi gì trong app đang mở.
 */
class ReadTextActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            ?: intent?.getStringExtra(Intent.EXTRA_TEXT)
        if (!text.isNullOrBlank()) {
            Speaker.init(this)
            Speaker.speak(listOf(text))
        }
        finish()
        overridePendingTransition(0, 0)
    }
}

package vn.docto.app

import android.content.Context

/** Chỗ đang nghe truyện: địa chỉ chương, tiêu đề chương, số đoạn đã nghe. Chỉ lưu trong máy. */
object StoryPos {
    data class Pos(val url: String?, val title: String, val index: Int, val at: Long)

    fun save(c: Context, url: String?, title: String, index: Int) {
        c.getSharedPreferences("story", 0).edit()
            .putString("url", url).putString("title", title).putInt("idx", index)
            .putLong("at", System.currentTimeMillis()).apply()
    }

    fun load(c: Context): Pos? {
        val p = c.getSharedPreferences("story", 0)
        val t = p.getString("title", null) ?: return null
        return Pos(p.getString("url", null), t, p.getInt("idx", 0), p.getLong("at", 0))
    }
}

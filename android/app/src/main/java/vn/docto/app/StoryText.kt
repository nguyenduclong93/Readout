package vn.docto.app

/**
 * Chế độ đọc truyện: từ danh sách chữ của trang (theo thứ tự trong trang), lấy tiêu đề chương
 * và các đoạn nội dung nằm giữa tiêu đề và thanh "Chương trước / Chương sau".
 * Dùng cho mọi trang truyện chữ kiểu truyenmoi.app (tiêu đề "Chương N", nút "Chương sau").
 */
object StoryText {
    private val HEADING = Regex("^(chương|chapter)\\s*\\d+", RegexOption.IGNORE_CASE)
    private val NAV = setOf("chương trước", "chương sau", "trước", "sau", "chương tiếp", "chương kế",
        "previous chapter", "next chapter", "danh sách chương", "mục lục", "báo lỗi", "đánh giá")
    val NEXT = setOf("chương sau", "chương tiếp", "chương kế", "next chapter", "sau", "next")

    data class Chapter(val title: String, val paragraphs: List<String>, val complete: Boolean)

    fun isStoryPage(texts: List<String>): Boolean =
        texts.any { HEADING.containsMatchIn(it.trim()) && it.length < 200 } &&
            texts.any { it.trim().lowercase() in NEXT }

    fun chapter(texts: List<String>): Chapter? {
        val t = texts.map { it.replace('\u00A0', ' ').trim() }
        // Tiêu đề: dòng "Chương N..." ngắn, có nội dung dài ngay sau (bỏ qua mục lục / link chương).
        var h = -1
        for (i in t.indices) {
            if (t[i].length < 200 && HEADING.containsMatchIn(t[i]) && t[i].lowercase() !in NAV) {
                val after = t.drop(i + 1).take(6).sumOf { ContentFilter.words(it) }
                if (after >= 30) { h = i; break }
            }
        }
        if (h < 0) return null
        val out = ArrayList<String>()
        var complete = false
        for (i in h + 1 until t.size) {
            val low = t[i].lowercase()
            if (low in NAV) { complete = out.isNotEmpty(); if (complete) break else continue }
            if (HEADING.containsMatchIn(t[i]) && t[i].length < 200 && out.isNotEmpty()) { complete = true; break }
            if (ContentFilter.isUi(t[i])) continue
            if (out.lastOrNull() == t[i]) continue
            out.add(t[i])
        }
        return Chapter(t[h], out, complete)
    }
}

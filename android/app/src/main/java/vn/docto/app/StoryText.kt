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
    /** Bỏ mũi tên, ký hiệu ở hai đầu: "Sau ›", "Chương sau →", "« Trước". */
    fun norm(t: String) = t.lowercase().trim().trim { !it.isLetterOrDigit() }.trim()
    fun isNext(t: String) = norm(t) in NEXT
    val NEXT = setOf("chương sau", "chương tiếp", "chương kế", "next chapter", "sau", "next")

    /** Quảng cáo, mời nâng cấp, hướng dẫn của trang chen giữa chương (truyenmoi.app, 29/12): không đọc. */
    private val AD = listOf("thành viên pro", "moi pro", "gói pro", "nâng cấp", "affiliate", "shopee", "moicash",
        "vuốt sang phải", "vuốt sang trái", "bạn thích truyện này", "hãy đánh giá", "tải miễn phí",
        "bỏ qua, đọc tiếp", "xem bảng giá", "xem sản phẩm", "hoàn tiền", "quảng cáo", "game giải đố",
        "được tài trợ", "sponsored", "advertisement", "adchoices", "ad choices", "mua ngay", "cài đặt ngay",
        "tải ngay", "install now", "shop now", "lazada", "tiktok shop", "flash sale", "voucher", "mã giảm")
    fun isAd(line: String): Boolean {
        val low = line.lowercase()
        return line.length < 220 && AD.any { it in low }
    }

    /**
     * Ô quảng cáo là một khung riêng (ảnh + tên sản phẩm + nút): cả khung nhỏ có một dòng quảng cáo
     * thì bỏ cả khung, kể cả các dòng không có chữ "quảng cáo" (tên hàng, giá).
     */
    fun isAdBox(lines: List<String>): Boolean {
        if (lines.isEmpty()) return false
        val total = lines.sumOf { it.length }
        return total < 600 && lines.none { it.length > 300 } && lines.any { isAd(it) } &&
            lines.none { HEADING.containsMatchIn(it.trim()) && it.length < 200 }
    }

    private val CHAP_URL = Regex("(chuong-)(\\d+)")
    /** Địa chỉ chương sau đoán từ địa chỉ chương này (…/chuong-12 → …/chuong-13). */
    fun nextUrl(url: String): String? {
        val m = CHAP_URL.findAll(url).lastOrNull() ?: return null
        val n = m.groupValues[2].toInt() + 1
        return url.substring(0, m.range.first) + "chuong-" + n + url.substring(m.range.last + 1)
    }

    /** Chữ của nút đóng quảng cáo / bỏ qua cổng quảng cáo: chế độ truyện tự bấm. */
    val DISMISS = setOf("đóng", "bỏ qua, đọc tiếp", "bỏ qua", "close", "×", "✕")

    /** Dòng của cổng quảng cáo che nội dung chương. */
    fun isGate(line: String) = line.trim().lowercase() == "bỏ qua, đọc tiếp"

    data class Chapter(val title: String, val paragraphs: List<String>, val complete: Boolean)

    fun isStoryPage(texts: List<String>): Boolean =
        texts.any { HEADING.containsMatchIn(it.trim()) && it.length < 200 } &&
            texts.any { isNext(it) }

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
            val low = norm(t[i])
            if (low in NAV) { complete = out.isNotEmpty(); if (complete) break else continue }
            if (HEADING.containsMatchIn(t[i]) && t[i].length < 200 && out.isNotEmpty()) { complete = true; break }
            if (ContentFilter.isUi(t[i]) || isAd(t[i])) continue
            if (out.isEmpty() && (t[i] == t[h] || HEADING.containsMatchIn(t[i]) && t[i].length < 200)) continue   // tiêu đề lặp
            if (t[i] == "Xem ›" || t[i] == "Xem") continue
            if (out.lastOrNull() == t[i]) continue
            out.add(t[i])
        }
        return Chapter(t[h], out, complete)
    }
}

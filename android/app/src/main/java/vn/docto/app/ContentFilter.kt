package vn.docto.app

/**
 * Bộ lọc nội dung: nhận các khối chữ lấy từ màn hình, trả về các câu đáng đọc
 * theo thứ tự từ trên xuống. Bỏ tên người, menu, nút, số đếm, giờ đăng, quảng cáo,
 * mô tả ảnh tự sinh. Thuần Kotlin, không phụ thuộc Android để kiểm thử được.
 */
data class Block(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val clickable: Boolean = false,
)

object ContentFilter {

    // Chữ của nút, menu, tab trên Facebook, Instagram, Threads, X, Zalo, Chrome (Việt + Anh).
    private val UI_WORDS = setOf(
        "thích", "like", "liked", "đã thích", "bình luận", "comment", "comments", "chia sẻ", "share",
        "gửi", "send", "theo dõi", "follow", "following", "đang theo dõi", "follow back", "theo dõi lại",
        "trả lời", "reply", "replies", "đăng lại", "repost", "trích dẫn", "quote", "lưu", "save", "saved",
        "xem thêm", "see more", "more", "thêm", "… thêm", "... thêm", "ẩn bớt", "see less",
        "xem bản dịch", "see translation", "dịch", "translate", "được tài trợ", "sponsored", "quảng cáo",
        "tài trợ", "ad", "ads", "trang chủ", "home", "tìm kiếm", "search", "thông báo", "notifications",
        "menu", "reels", "video", "watch", "marketplace", "bạn bè", "friends", "nhóm", "groups",
        "tin", "stories", "story", "tin của bạn", "your story", "tạo tin", "create story",
        "bạn đang nghĩ gì?", "what's on your mind?", "viết bình luận...", "viết bình luận…",
        "write a comment...", "write a comment…", "có gì mới?", "what's new?", "start a thread...",
        "công khai", "public", "bạn bè của bạn", "chỉ mình tôi", "only me", "đã chỉnh sửa", "edited",
        "ghim", "pinned", "đã ghim", "gợi ý cho bạn", "suggested for you", "dành cho bạn", "for you",
        "tham gia", "join", "kết bạn", "add friend", "xoá", "remove", "ẩn", "hide", "đóng", "close",
        "quay lại", "back", "tuỳ chọn khác", "tùy chọn khác", "more options", "khác", "other",
        "phát", "play", "tạm dừng", "pause", "tắt tiếng", "mute", "bật tiếng", "unmute",
        "tác giả", "author", "người đóng góp nổi bật", "top fan", "fan cứng", "phù hợp nhất", "most relevant",
        "mới nhất", "newest", "tất cả bình luận", "all comments", "trả lời...", "phản hồi", "hồ sơ", "profile",
        "nhắn tin", "message", "messenger", "bản dịch", "xem tất cả", "see all", "tiếp", "next",
    )

    private val COUNT = Regex(
        "^[\\d.,]+\\s*(k|n|tr|m|b|nghìn|triệu)?\\s*" +
            "(lượt thích|lượt chia sẻ|lượt bày tỏ cảm xúc|cảm xúc|bình luận|lượt xem|người theo dõi|" +
            "đang theo dõi|lượt trả lời|câu trả lời|lượt đăng lại|lượt phát|người khác|" +
            "likes?|comments?|shares?|views?|plays?|replies|reply|reposts?|followers?|quotes?|reactions?)?$",
        RegexOption.IGNORE_CASE,
    )
    private val TIME = Regex(
        "^(\\d+\\s*(giây|phút|giờ|ngày|tuần|tháng|năm|g|p|ph|s|m|h|d|w|y|sec|min|mins|hr|hrs|hours?|days?|weeks?|months?|years?)" +
            "(\\s*(trước|ago))?|vừa xong|just now|hôm qua|yesterday|hôm nay|today)" +
            "(\\s*(lúc|at)\\s*\\d{1,2}[:h]\\d{2})?$",
        RegexOption.IGNORE_CASE,
    )
    private val DATE = Regex(
        "^\\d{1,2}\\s*(tháng|th)\\s*\\d{1,2}(,?\\s*\\d{4})?(\\s*(lúc|at)\\s*\\d{1,2}[:h]\\d{2})?$|" +
            "^\\d{1,2}[/-]\\d{1,2}([/-]\\d{2,4})?$|" +
            "^(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?\\s+\\d{1,2}(,?\\s*\\d{4})?$",
        RegexOption.IGNORE_CASE,
    )
    private val IMAGE_ALT = Regex(
        "^(có thể là|may be|có thể có|ảnh của|hình ảnh của|photo by|photo of|image of|no photo description|" +
            "không có mô tả ảnh|ảnh đại diện|profile picture|avatar|ảnh bìa|cover photo|video của|biểu tượng|icon)",
        RegexOption.IGNORE_CASE,
    )
    private val URL = Regex("^(https?://|www\\.)\\S+$", RegexOption.IGNORE_CASE)
    private val HASHTAGS_ONLY = Regex("^([#@][\\p{L}\\p{N}_.]+\\s*)+$")
    private val IG_USER_PREFIX = Regex("^[a-z0-9._]{3,30}\\s+")
    private val SEE_MORE_TAIL = Regex(
        "(\\s*(…|\\.\\.\\.)\\s*(thêm|more))$|\\s*(…|\\.\\.\\.)?\\s*(xem thêm|see more|xem bản dịch|see translation)\\s*$",
        RegexOption.IGNORE_CASE,
    )
    private val SPACES = Regex("\\s+")
    private val SPLIT = Regex("\\n+|\\s+[·•|]\\s+")
    private val LETTER = Regex("\\p{L}")

    /** Đếm số "từ" có chữ cái (bỏ emoji, số, ký hiệu). */
    fun words(s: String): Int = s.split(SPACES).count { LETTER.containsMatchIn(it) }

    private fun norm(s: String): String = s.replace(' ', ' ').replace(SPACES, " ").trim()

    private fun endsLikeSentence(s: String): Boolean =
        s.trimEnd().let { it.endsWith('.') || it.endsWith('!') || it.endsWith('?') || it.endsWith('…') }

    /** Tên người, tên trang: mọi từ đều viết hoa chữ đầu và không có dấu câu. */
    private fun looksLikeName(s: String): Boolean {
        if (s.any { it in ".,!?:;…\"" }) return false
        val ws = s.split(SPACES).filter { LETTER.containsMatchIn(it) }
        return ws.isNotEmpty() && ws.all { it.first().isUpperCase() || it.first().isDigit() }
    }

    /** Chắc chắn là giao diện: chữ nút/menu, số đếm, giờ đăng, mô tả ảnh, link, hashtag. */
    fun isUi(raw: String): Boolean {
        val s = norm(raw)
        if (s.length < 2 || words(s) == 0) return true
        if (s.lowercase() in UI_WORDS) return true
        if (COUNT.matches(s) || TIME.matches(s) || DATE.matches(s)) return true
        if (IMAGE_ALT.containsMatchIn(s)) return true
        return URL.matches(s) || HASHTAGS_ONLY.matches(s)
    }

    /** Một khối ngắn đứng riêng có phải là giao diện (tên, nút, tiêu đề tab...) không? */
    fun isJunk(raw: String, clickable: Boolean = false): Boolean {
        val s = norm(raw)
        if (isUi(s)) return true
        val w = words(s)
        if (clickable && w < 4 && !endsLikeSentence(s)) return true
        if (w < 3 && !endsLikeSentence(s)) return true
        if (w <= 6 && looksLikeName(s)) return true
        return false
    }

    /** Tách một khối chữ thành các đoạn sạch. Bỏ đoạn rác ở hai đầu chuỗi nối bằng dấu phẩy. */
    /** Nhãn tab của thanh điều hướng: "Reels, Tab 2 of 6", "Bạn bè, thẻ 3 trên 6", "Thông báo, tab 4/6". */
    private val TAB = Regex("(?i)(^|[\\s,])(tab|thẻ)\\s*\\d+")
    fun isTab(raw: String) = raw.length < 120 && TAB.containsMatchIn(raw)

    fun clean(raw: String, clickable: Boolean = false): List<String> {
        if (isTab(raw)) return emptyList()
        val out = ArrayList<String>()
        val pieces = raw.split(SPLIT)
        // Khối đủ dài là bài viết: dòng ngắn bên trong ("Đẹp quá", "Hôm nay, trời mưa") vẫn là nội dung.
        val body = words(raw) >= 12 && pieces.count { !isUi(it) } >= 1
        for (piece in pieces) {
            var line = norm(piece)
            if (line.isEmpty()) continue
            line = line.replace(SEE_MORE_TAIL, "").trim()
            // Facebook gộp "Tên, giờ, Công khai, bài, Thích, Bình luận": có từ 2 mẩu giao diện thì cắt rác hai đầu.
            if (line.split(", ").count { isUi(it) } >= 2) line = trimEdges(line)
            if (line.isEmpty()) continue
            // Chú thích Instagram bắt đầu bằng tên tài khoản không dấu (vd "ten.tai_khoan Hôm nay...")
            if (words(line) > 5) {
                val m = IG_USER_PREFIX.find(line)
                if (m != null) {
                    val tok = m.value.trim()
                    if (tok.any { it == '.' || it == '_' || it.isDigit() }) line = line.substring(m.value.length)
                }
            }
            if (if (body) !isUi(line) else !isJunk(line, clickable)) out.add(line)
        }
        return out
    }

    /** Facebook hay nối "Tên, 3 giờ, Công khai, <bài>, Thích, Bình luận": bỏ phần rác ở hai đầu. */
    private fun trimEdges(line: String): String {
        val parts = line.split(", ").toMutableList()
        if (parts.size < 2) return line
        while (parts.size > 1 && isJunk(parts.first())) parts.removeAt(0)
        while (parts.size > 1 && isJunk(parts.last())) parts.removeAt(parts.size - 1)
        return parts.joinToString(", ")
    }

    private fun key(s: String): String =
        s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /**
     * Chọn các đoạn đáng đọc từ danh sách khối, theo thứ tự đọc (trên xuống, trái sang).
     * Khối nằm ngoài [area] (nếu có) bị bỏ. Đoạn trùng hoặc nằm trong đoạn dài hơn chỉ đọc một lần.
     */
    fun pick(blocks: List<Block>, area: Block? = null): List<String> {
        val strict = pickWith(blocks, area) { b -> clean(b.text, b.clickable) }
        if (strict.isNotEmpty()) return strict
        return pickWith(blocks, area) { b ->
            if (isTab(b.text)) emptyList()
            else b.text.split(SPLIT).map { norm(it) }.filter { it.isNotEmpty() && !isUi(it) && words(it) >= 2 }
        }
    }

    private fun pickWith(blocks: List<Block>, area: Block?, segOf: (Block) -> List<String>): List<String> {
        val inside = if (area == null) dropRails(blocks) else blocks.filter {
            val cx = (it.left + it.right) / 2
            val cy = (it.top + it.bottom) / 2
            cx in area.left..area.right && cy in area.top..area.bottom
        }
        val ordered = inside.sortedWith(compareBy({ it.top }, { it.left }))
        val segs = ArrayList<String>()
        for (b in ordered) segs.addAll(segOf(b))
        val keys = segs.map { key(it) }
        val keep = ArrayList<String>()
        val seen = HashSet<String>()
        for (i in segs.indices) {
            val k = keys[i]
            if (k.isEmpty() || !seen.add(k)) continue
            val inLonger = keys.anyIndexed { j, o -> j != i && o.length > k.length && o.contains(k) }
            if (!inLonger) keep.add(segs[i])
        }
        return keep
    }

    /**
     * Bỏ cột/thanh điều hướng ở mép màn (Facebook trên Fold mở: cột nút dọc bên trái; thanh tab trên/dưới):
     * khối nằm gọn trong 18% mép trái/phải mà ngắn (≤ 6 từ). Không có khối nào khác thì giữ nguyên.
     */
    fun dropRails(blocks: List<Block>): List<Block> {
        if (blocks.isEmpty()) return blocks
        val w = blocks.maxOf { it.right }.coerceAtLeast(1)
        val kept = blocks.filter { b ->
            val narrowLeft = b.right <= w * 0.18 && words(b.text) <= 6
            val narrowRight = b.left >= w * 0.82 && words(b.text) <= 6
            !(narrowLeft || narrowRight) && !isTab(b.text)
        }
        return if (kept.isEmpty()) blocks else kept
    }

    private inline fun List<String>.anyIndexed(p: (Int, String) -> Boolean): Boolean {
        for (i in indices) if (p(i, this[i])) return true
        return false
    }
}

package vn.docto.app

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.TypefaceSpan

/** Phông Be Vietnam Pro (OFL) và cách viết số + đơn vị có thứ bậc: số to đậm, đơn vị nhỏ nhạt. */
object Ui {
    const val INK = 0xFF0F2A44.toInt()
    const val TEAL = 0xFF1F9D8A.toInt()
    const val MUTE = 0xFF6B7B8C.toInt()
    const val BG = 0xFFF3F5F7.toInt()
    const val HERO_MUTE = 0xFF8FA9C2.toInt()
    const val MINT = 0xFF7FE0CC.toInt()
    val HEAT = intArrayOf(0xFFEEF2F5.toInt(), 0xFFD3EFE9.toInt(), 0xFF9FDCCF.toInt(), 0xFF4FB8A5.toInt(), 0xFF1F8F7D.toInt())

    private var cache: Map<Int, Typeface>? = null

    /** w: 400, 500, 600, 700. */
    fun font(c: Context, w: Int): Typeface {
        val m = cache ?: mapOf(
            400 to c.resources.getFont(R.font.bvp_regular),
            500 to c.resources.getFont(R.font.bvp_medium),
            600 to c.resources.getFont(R.font.bvp_semibold),
            700 to c.resources.getFont(R.font.bvp_bold),
        ).also { cache = it }
        return m[w] ?: m.getValue(400)
    }

    /** Mức đậm nhạt của lịch theo số phút: 0 không nghe, 1 <15, 2 <30, 3 <60, 4 ≥60. */
    fun level(ms: Long): Int {
        val m = ms / 60000
        return if (ms <= 0) 0 else if (m < 15) 1 else if (m < 30) 2 else if (m < 60) 3 else 4
    }

    /**
     * "1 giờ 35 phút" với số cỡ [numSp] đậm màu [numColor], đơn vị cỡ [unitSp] vừa màu [unitColor].
     */
    fun dur(c: Context, ms: Long, numSp: Int, unitSp: Int, numColor: Int, unitColor: Int): CharSequence {
        val m = ms / 60000
        val parts = ArrayList<Pair<String, String>>()
        if (m < 60) parts.add("$m" to "phút")
        else { parts.add("${m / 60}" to "giờ"); if (m % 60 != 0L) parts.add("${m % 60}" to "phút") }
        val b = SpannableStringBuilder()
        parts.forEachIndexed { i, (n, u) ->
            if (i > 0) b.append("  ")
            span(c, b, n, numSp, numColor, 700)
            b.append("\u2009")
            span(c, b, u, unitSp, unitColor, 500)
        }
        return b
    }

    /** Một số và một đơn vị tuỳ ý, vd "24" + "/ 26", "4" + "ngày liền". */
    fun numUnit(c: Context, n: String, u: String, numSp: Int, unitSp: Int, numColor: Int, unitColor: Int): CharSequence {
        val b = SpannableStringBuilder()
        span(c, b, n, numSp, numColor, 700)
        if (u.isNotEmpty()) {
            if (u != "′") b.append("\u2009")
            span(c, b, u, unitSp, unitColor, 500)
        }
        return b
    }

    private fun span(c: Context, b: SpannableStringBuilder, s: String, sp: Int, color: Int, w: Int) {
        val st = b.length
        b.append(s)
        val en = b.length
        b.setSpan(AbsoluteSizeSpan(sp, true), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        b.setSpan(ForegroundColorSpan(color), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        b.setSpan(TypefaceSpan(font(c, w)), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}

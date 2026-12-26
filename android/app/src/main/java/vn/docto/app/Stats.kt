package vn.docto.app

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Thống kê cơ bản theo tháng: số phiên nghe, số từ đã đọc, số phút nghe. Chỉ lưu con số trong máy,
 * không lưu chữ. Một phiên = các lượt đọc liền nhau, nghỉ quá 2 phút thì tính phiên mới
 * (chế độ truyện đọc nhiều chương liền vẫn là một phiên).
 */
object Stats {
    private const val PREFS = "stats"
    private const val GAP_MS = 120_000L
    private var startedAt = 0L

    data class Month(val key: String, val sessions: Int, val words: Long, val ms: Long)
    /** Một ngày: số phiên, số từ, thời gian nghe, phiên dài nhất. */
    data class Day(val key: String, val sessions: Int, val words: Long, val ms: Long, val longest: Long)

    private var sessionMs = 0L

    private fun dayKey(t: Long) = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(t))

    fun day(c: Context, key: String): Day {
        val v = c.getSharedPreferences(PREFS, 0).getString("d.$key", null)?.split(",")
        return if (v == null || v.size < 4) Day(key, 0, 0, 0, 0) else Day(key, v[0].toInt(), v[1].toLong(), v[2].toLong(), v[3].toLong())
    }

    private fun writeDay(c: Context, d: Day) {
        c.getSharedPreferences(PREFS, 0).edit().putString("d.${d.key}", "${d.sessions},${d.words},${d.ms},${d.longest}").apply()
    }

    /** Các ngày có nghe, theo khoá yyyy-MM-dd. */
    fun days(c: Context): Map<String, Day> =
        c.getSharedPreferences(PREFS, 0).all.keys.filter { it.startsWith("d.") }
            .associate { it.removePrefix("d.") to day(c, it.removePrefix("d.")) }

    /** Số ngày nghe liên tiếp tính tới hôm nay (hoặc hôm qua nếu hôm nay chưa nghe). */
    fun streak(c: Context): Int {
        val all = days(c)
        val cal = java.util.Calendar.getInstance()
        if ((all[dayKey(cal.timeInMillis)]?.ms ?: 0) == 0L) cal.add(java.util.Calendar.DATE, -1)
        var n = 0
        while ((all[dayKey(cal.timeInMillis)]?.ms ?: 0) > 0L) { n++; cal.add(java.util.Calendar.DATE, -1) }
        return n
    }

    private fun monthKey(t: Long) = SimpleDateFormat("yyyy-MM", Locale.US).format(Date(t))

    private fun read(c: Context, key: String): Month {
        val v = c.getSharedPreferences(PREFS, 0).getString("m.$key", null)?.split(",")
        return if (v == null || v.size < 3) Month(key, 0, 0, 0) else Month(key, v[0].toInt(), v[1].toLong(), v[2].toLong())
    }

    private fun write(c: Context, m: Month) {
        c.getSharedPreferences(PREFS, 0).edit().putString("m.${m.key}", "${m.sessions},${m.words},${m.ms}").apply()
    }

    /** Gọi khi bắt đầu đọc một lượt, với các đoạn sẽ đọc. */
    @Synchronized fun begin(c: Context, parts: List<String>) {
        val now = System.currentTimeMillis()
        val p = c.getSharedPreferences(PREFS, 0)
        val m = read(c, monthKey(now))
        val newSession = now - p.getLong("lastEnd", 0) > GAP_MS && startedAt == 0L
        val w = parts.sumOf { ContentFilter.words(it).toLong() }
        write(c, m.copy(sessions = m.sessions + if (newSession) 1 else 0, words = m.words + w))
        val d = day(c, dayKey(now))
        writeDay(c, d.copy(sessions = d.sessions + if (newSession) 1 else 0, words = d.words + w))
        if (newSession) sessionMs = 0
        if (startedAt == 0L) startedAt = now
    }

    /** Gọi khi dừng hoặc đọc xong: cộng thời gian nghe thật. */
    @Synchronized fun end(c: Context) {
        if (startedAt == 0L) return
        val now = System.currentTimeMillis()
        val m = read(c, monthKey(startedAt))
        val dur = (now - startedAt).coerceIn(0, 6 * 3600_000L)
        write(c, m.copy(ms = m.ms + dur))
        sessionMs += dur
        val d = day(c, dayKey(startedAt))
        writeDay(c, d.copy(ms = d.ms + dur, longest = maxOf(d.longest, sessionMs)))
        startedAt = 0L
        c.getSharedPreferences(PREFS, 0).edit().putLong("lastEnd", now).apply()
    }

    /** Các tháng đã có số liệu, mới nhất trước. */
    fun months(c: Context): List<Month> =
        c.getSharedPreferences(PREFS, 0).all.keys.filter { it.startsWith("m.") }.map { it.removePrefix("m.") }
            .sortedDescending().map { read(c, it) }

    fun thisMonth(c: Context): Month = read(c, monthKey(System.currentTimeMillis()))
}

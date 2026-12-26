package vn.docto.app

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Calendar
import java.util.Locale

/**
 * Trang thống kê: trọng tâm là thời gian nghe mỗi ngày (nghe có lâu không), số phiên và số từ là phụ.
 * Lịch tháng tô đậm nhạt theo số phút, chạm một ngày để xem chi tiết. Fold mở: 2 cột.
 */
class StatsActivity : Activity() {
    private val ink = 0xFF0F2A44.toInt()
    private val teal = 0xFF1F9D8A.toInt()
    private val bg = 0xFFF4F6F8.toInt()
    private val mute = 0xFF5B6B7B.toInt()
    private var year = 0
    private var month = 0 // 0..11
    private var selected: String? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        val now = Calendar.getInstance()
        year = now.get(Calendar.YEAR); month = now.get(Calendar.MONTH)
        selected = key(now)
        render()
    }

    private fun key(c: Calendar) = String.format(Locale.US, "%04d-%02d-%02d",
        c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))

    /** "45 phút", "1 giờ 20 phút". */
    private fun dur(ms: Long): String {
        val m = ms / 60000
        return if (m < 60) "$m phút" else if (m % 60 == 0L) "${m / 60} giờ" else "${m / 60} giờ ${m % 60} phút"
    }

    private fun num(n: Long) = String.format(Locale.US, "%,d", n).replace(',', '.')

    private fun text(s: String, size: Float, color: Int = ink, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun card(fill: Int = Color.WHITE) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(16), dp(18), dp(16))
        background = GradientDrawable().apply { setColor(fill); cornerRadius = dp(20).toFloat() }
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) }
    }

    private fun render() {
        val days = Stats.days(this)
        val today = Calendar.getInstance()
        val todayMs = days[key(today)]?.ms ?: 0
        val prefix = String.format(Locale.US, "%04d-%02d-", year, month + 1)
        val inMonth = days.filterKeys { it.startsWith(prefix) }.values.filter { it.ms > 0 }
        val monthMs = inMonth.sumOf { it.ms }
        val avg = if (inMonth.isEmpty()) 0 else monthMs / inMonth.size
        val longest = inMonth.maxOfOrNull { it.longest } ?: 0
        val isThisMonth = year == today.get(Calendar.YEAR) && month == today.get(Calendar.MONTH)
        val daysSoFar = if (isThisMonth) today.get(Calendar.DAY_OF_MONTH)
            else Calendar.getInstance().apply { set(year, month, 1) }.getActualMaximum(Calendar.DAY_OF_MONTH)

        // Thẻ chính: hôm nay (hoặc tổng tháng khi xem tháng cũ)
        val hero = card(ink).apply {
            addView(text(if (isThisMonth) "Hôm nay" else "Tháng ${month + 1}/$year", 15f, 0xFFB8C7D6.toInt()))
            addView(text(dur(if (isThisMonth) todayMs else monthMs), 40f, Color.WHITE, true))
            val streak = Stats.streak(this@StatsActivity)
            val line = if (isThisMonth) "Tháng này ${dur(monthMs)}" + (if (streak > 1) " · $streak ngày liền" else "")
                else "${inMonth.size} ngày có nghe"
            addView(text(line, 15f, 0xFF7FD3C4.toInt(), true).apply { setPadding(0, dp(4), 0, 0) })
        }

        // 3 ô phụ
        val tiles = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) }
            listOf(
                dur(avg) to "mỗi ngày nghe",
                dur(longest) to "phiên dài nhất",
                "${inMonth.size}/$daysSoFar" to "ngày có nghe",
            ).forEachIndexed { i, (v, l) ->
                addView(LinearLayout(this@StatsActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(12), dp(12), dp(12))
                    background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(16).toFloat() }
                    addView(text(v, 18f, ink, true))
                    addView(text(l, 12f, mute))
                    layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { if (i < 2) marginEnd = dp(8) }
                })
            }
        }

        // Lịch tháng
        val calCard = card().apply {
            val head = LinearLayout(this@StatsActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            fun arrow(s: String, d: Int) = text(s, 22f, ink, true).apply {
                setPadding(dp(14), dp(4), dp(14), dp(4))
                setOnClickListener {
                    month += d
                    if (month < 0) { month = 11; year-- }; if (month > 11) { month = 0; year++ }
                    selected = null; render()
                }
            }
            head.addView(arrow("‹", -1))
            head.addView(text("Tháng ${month + 1}/$year", 17f, ink, true).apply {
                gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
            })
            head.addView(arrow("›", 1).apply { visibility = if (isThisMonth) View.INVISIBLE else View.VISIBLE })
            addView(head)

            val grid = GridLayout(this@StatsActivity).apply { columnCount = 7; setPadding(0, dp(8), 0, 0) }
            listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEach {
                grid.addView(text(it, 11f, mute, true).apply { gravity = Gravity.CENTER }, cell(dp(20)))
            }
            val first = Calendar.getInstance().apply { set(year, month, 1) }
            val lead = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7
            repeat(lead) { grid.addView(View(this@StatsActivity), cell(dp(50))) }
            val maxMs = maxOf(inMonth.maxOfOrNull { it.ms } ?: 0, 30 * 60000L)
            val n = first.getActualMaximum(Calendar.DAY_OF_MONTH)
            for (d in 1..n) {
                val c = Calendar.getInstance().apply { set(year, month, d) }
                val k = key(c)
                val ms = days[k]?.ms ?: 0
                val future = c.after(today) && k != key(today)
                // Đậm nhạt theo số phút (ngày nghe lâu nhất tháng = đậm nhất)
                val a = if (ms <= 0) 0f else 0.18f + 0.82f * (ms.toFloat() / maxMs).coerceAtMost(1f)
                val fill = if (ms <= 0) 0xFFEEF2F5.toInt() else blend(0xFFEEF2F5.toInt(), teal, a)
                val dark = a > 0.55f
                val box = LinearLayout(this@StatsActivity).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    background = GradientDrawable().apply {
                        setColor(fill); cornerRadius = dp(10).toFloat()
                        if (k == key(today)) setStroke(dp(2), ink)
                        if (k == selected) setStroke(dp(3), 0xFFE0803A.toInt())
                    }
                    alpha = if (future) 0.35f else 1f
                    addView(text("$d", 12f, if (dark) Color.WHITE else ink, true).apply { gravity = Gravity.CENTER })
                    if (ms > 0) addView(text("${ms / 60000}′", 11f, if (dark) Color.WHITE else ink).apply { gravity = Gravity.CENTER })
                    setOnClickListener { selected = k; render() }
                }
                grid.addView(box, cell(dp(50)))
            }
            addView(grid)

            // Chi tiết ngày đã chọn
            selected?.let { k ->
                val d = days[k]
                val (y, mo, dd) = k.split("-")
                val box = LinearLayout(this@StatsActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = GradientDrawable().apply { setColor(0xFFF7F9FA.toInt()); cornerRadius = dp(14).toFloat() }
                    layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) }
                }
                box.addView(text("Ngày ${dd.toInt()}/${mo.toInt()}/$y", 14f, mute, true))
                if (d == null || d.ms <= 0) box.addView(text("Chưa nghe", 18f, ink, true))
                else {
                    box.addView(text(dur(d.ms), 22f, ink, true))
                    box.addView(text("${d.sessions} phiên · dài nhất ${dur(d.longest)} · ${num(d.words)} từ", 13f, mute))
                }
                addView(box)
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(24))
        }
        val title = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(14))
            addView(text("‹", 30f, ink, true).apply { setPadding(0, 0, dp(14), 0); setOnClickListener { finish() } })
            addView(text("Thời gian nghe", 24f, ink, true))
        }
        root.addView(title)

        val wide = resources.configuration.screenWidthDp >= 600
        if (wide) {
            // Fold mở: trái = số chính, phải = lịch
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            left.addView(hero); left.addView(tiles)
            row.addView(left, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(12) })
            row.addView(calCard, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.2f))
            root.addView(row)
        } else {
            root.addView(hero); root.addView(tiles); root.addView(calCard)
        }
        val keepY = (window.decorView.findViewWithTag<ScrollView>("sv"))?.scrollY ?: 0
        val sv = ScrollView(this).apply { tag = "sv"; setBackgroundColor(bg); addView(FrameLayout(this@StatsActivity).apply {
            addView(root, FrameLayout.LayoutParams(if (wide) MATCH_PARENT else minOf(resources.displayMetrics.widthPixels, dp(560)), WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
        }) }
        setContentView(sv)
        sv.post { sv.scrollTo(0, keepY) }
    }

    private fun cell(h: Int) = GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply {
        width = 0; height = h; setMargins(dp(2), dp(2), dp(2), dp(2))
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(x: Int, s: Int) = (x shr s) and 0xFF
        fun mix(s: Int) = (ch(a, s) + (ch(b, s) - ch(a, s)) * t).toInt()
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }
}

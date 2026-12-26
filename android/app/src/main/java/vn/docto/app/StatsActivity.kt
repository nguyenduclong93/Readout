package vn.docto.app

import android.app.Activity
import android.graphics.Color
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
 * Trang "Thời gian nghe": trọng tâm là số phút nghe mỗi ngày. Số to đậm, đơn vị nhỏ nhạt, nhãn chữ hoa nhỏ;
 * ngày và phút ở hai vị trí riêng. Lịch tháng 5 mức đậm nhạt, chạm ngày xem chi tiết. Fold mở: 2 cột.
 */
class StatsActivity : Activity() {
    private var year = 0
    private var month = 0 // 0..11
    private var selected: String? = null
    private var scroller: ScrollView? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private val narrow get() = resources.configuration.screenWidthDp <= 370
    private val wide get() = resources.configuration.screenWidthDp >= 600

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Ui.BG
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        val now = Calendar.getInstance()
        year = now.get(Calendar.YEAR); month = now.get(Calendar.MONTH)
        selected = key(now)
        render()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig); render()
    }

    private fun key(c: Calendar) = String.format(Locale.US, "%04d-%02d-%02d",
        c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))

    private fun num(n: Long) = String.format(Locale.US, "%,d", n).replace(',', '.')

    private fun tv(s: CharSequence, sp: Float, color: Int = Ui.INK, w: Int = 400) = TextView(this).apply {
        text = s; textSize = sp; setTextColor(color); typeface = Ui.font(this@StatsActivity, w)
        includeFontPadding = false
    }

    private fun kicker(s: String, color: Int) = tv(s.uppercase(), 11f, color, 600).apply { letterSpacing = 0.12f }

    private fun round(fill: Int, r: Int) = GradientDrawable().apply { setColor(fill); cornerRadius = dp(r).toFloat() }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(18), dp(16), dp(16))
        background = round(Color.WHITE, 24)
        elevation = dp(1).toFloat()
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) }
    }

    private fun render() {
        val days = Stats.days(this)
        val today = Calendar.getInstance()
        val todayKey = key(today)
        val prefix = String.format(Locale.US, "%04d-%02d-", year, month + 1)
        val inMonth = days.filterKeys { it.startsWith(prefix) }.values.filter { it.ms > 0 }
        val monthMs = inMonth.sumOf { it.ms }
        val avg = if (inMonth.isEmpty()) 0 else monthMs / inMonth.size
        val longest = inMonth.maxOfOrNull { it.longest } ?: 0
        val isThisMonth = year == today.get(Calendar.YEAR) && month == today.get(Calendar.MONTH)
        val daysSoFar = if (isThisMonth) today.get(Calendar.DAY_OF_MONTH)
            else Calendar.getInstance().apply { set(year, month, 1) }.getActualMaximum(Calendar.DAY_OF_MONTH)

        // ---- Thẻ chính ----
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(18))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF123456.toInt(), 0xFF0F2A44.toInt(), 0xFF0B2036.toInt())).apply { cornerRadius = dp(24).toFloat() }
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) }
            addView(kicker(if (isThisMonth) "Hôm nay" else "Tháng ${month + 1}, $year", Ui.HERO_MUTE))
            val main = if (isThisMonth) days[todayKey]?.ms ?: 0 else monthMs
            addView(tv(Ui.dur(this@StatsActivity, main, if (narrow) 48 else 56, 18, Color.WHITE, Ui.HERO_MUTE), 18f).apply {
                setPadding(0, dp(10), 0, dp(18))
            })
            addView(View(this@StatsActivity).apply { setBackgroundColor(0x1FFFFFFF) }, LinearLayout.LayoutParams(MATCH_PARENT, dp(1)))
            val split = LinearLayout(this@StatsActivity).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(14), 0, 0) }
            fun col(label: String, value: CharSequence, first: Boolean) = LinearLayout(this@StatsActivity).apply {
                orientation = LinearLayout.VERTICAL
                if (!first) { setPadding(dp(16), 0, 0, 0) }
                addView(tv(label, 12f, Ui.HERO_MUTE, 500).apply { setPadding(0, 0, 0, dp(6)) })
                addView(tv(value, 20f))
            }
            if (isThisMonth) {
                split.addView(col("Tháng này", Ui.dur(this@StatsActivity, monthMs, 20, 13, Ui.MINT, 0xCC7FE0CC.toInt()), true),
                    LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                split.addView(View(this@StatsActivity).apply { setBackgroundColor(0x1FFFFFFF) }, LinearLayout.LayoutParams(dp(1), MATCH_PARENT))
                val st = Stats.streak(this@StatsActivity)
                split.addView(col("Chuỗi nghe", Ui.numUnit(this@StatsActivity, "$st", "ngày liền", 20, 13, Ui.MINT, 0xCC7FE0CC.toInt()), false),
                    LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            } else {
                split.addView(col("Số ngày có nghe", Ui.numUnit(this@StatsActivity, "${inMonth.size}", "ngày", 20, 13, Ui.MINT, 0xCC7FE0CC.toInt()), true),
                    LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            }
            addView(split)
        }

        // ---- 3 ô phụ ----
        val nSp = if (narrow) 17 else 22; val uSp = if (narrow) 11 else 12
        val tiles = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) }
            listOf(
                "Mỗi ngày nghe" to Ui.dur(this@StatsActivity, avg, nSp, uSp, Ui.INK, Ui.MUTE),
                "Phiên dài nhất" to Ui.dur(this@StatsActivity, longest, nSp, uSp, Ui.INK, Ui.MUTE),
                "Ngày có nghe" to Ui.numUnit(this@StatsActivity, "${inMonth.size}", "/ $daysSoFar", nSp, uSp, Ui.INK, Ui.MUTE),
            ).forEachIndexed { i, (l, v) ->
                addView(LinearLayout(this@StatsActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    val p = if (narrow) dp(9) else dp(14)
                    setPadding(p, dp(13), p, dp(12))
                    background = round(Color.WHITE, 18); elevation = dp(1).toFloat()
                    addView(tv(l, if (narrow) 10.5f else 11.5f, Ui.MUTE, 500).apply { maxLines = 1; setPadding(0, 0, 0, dp(6)) })
                    addView(tv(v, 16f).apply { maxLines = 1 })
                    layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { if (i < 2) marginEnd = dp(if (narrow) 6 else 8) }
                })
            }
        }

        // ---- Chi tiết ngày đã chọn ----
        fun detail(): View? {
            val k = selected ?: return null
            val d = days[k]
            val (y, mo, dd) = k.split("-")
            val c = Calendar.getInstance().apply { set(y.toInt(), mo.toInt() - 1, dd.toInt()) }
            val thu = arrayOf("Chủ nhật", "Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy")[c.get(Calendar.DAY_OF_WEEK) - 1]
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(tv("$thu, ${dd.toInt()} tháng ${mo.toInt()}", 13f, Ui.MUTE, 600))
                if (d == null || d.ms <= 0) {
                    addView(tv("Chưa nghe", 22f, Ui.INK, 700).apply { setPadding(0, dp(6), 0, 0) })
                } else {
                    addView(tv(Ui.dur(this@StatsActivity, d.ms, 30, 14, Ui.INK, Ui.MUTE), 14f).apply { setPadding(0, dp(6), 0, dp(12)) })
                    val mini = LinearLayout(this@StatsActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        background = round(0xFFF7F9FA.toInt(), 14)
                    }
                    listOf(
                        "Phiên" to Ui.numUnit(this@StatsActivity, "${d.sessions}", "", 15, 11, Ui.INK, Ui.MUTE),
                        "Dài nhất" to Ui.dur(this@StatsActivity, d.longest, 15, 11, Ui.INK, Ui.MUTE),
                        "Số từ" to Ui.numUnit(this@StatsActivity, num(d.words), "", 15, 11, Ui.INK, Ui.MUTE),
                    ).forEach { (l, v) ->
                        mini.addView(LinearLayout(this@StatsActivity).apply {
                            orientation = LinearLayout.VERTICAL
                            addView(tv(l, 11f, Ui.MUTE, 500).apply { setPadding(0, 0, 0, dp(4)) })
                            addView(tv(v, 15f))
                        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                    }
                    addView(mini)
                }
            }
        }

        // ---- Lịch ----
        val calCard = card().apply {
            val head = LinearLayout(this@StatsActivity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(2), 0, dp(2), dp(12))
            }
            fun nav(s: String, d: Int, show: Boolean) = tv(s, 18f, Ui.INK, 600).apply {
                gravity = Gravity.CENTER; background = round(Ui.BG, 17)
                visibility = if (show) View.VISIBLE else View.INVISIBLE
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
                setOnClickListener {
                    month += d
                    if (month < 0) { month = 11; year-- }; if (month > 11) { month = 0; year++ }
                    selected = null; render()
                }
            }
            head.addView(nav("‹", -1, true))
            head.addView(tv("Tháng ${month + 1}, $year", 16f, Ui.INK, 700).apply {
                gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
            })
            head.addView(nav("›", 1, !isThisMonth))
            addView(head)

            val grid = GridLayout(this@StatsActivity).apply { columnCount = 7 }
            listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEach {
                grid.addView(tv(it, 11f, if (it == "CN") 0xFFC2410C.toInt() else 0xFF8A97A5.toInt(), 600).apply {
                    gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(4))
                }, cell(WRAP_CONTENT))
            }
            val first = Calendar.getInstance().apply { set(year, month, 1) }
            val lead = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7
            val cellH = dp(if (narrow) 46 else 50)
            repeat(lead) { grid.addView(View(this@StatsActivity), cell(cellH)) }
            for (d in 1..first.getActualMaximum(Calendar.DAY_OF_MONTH)) {
                val c = Calendar.getInstance().apply { set(year, month, d) }
                val k = key(c)
                val ms = days[k]?.ms ?: 0
                val future = c.after(today) && k != todayKey
                val lv = Ui.level(ms)
                val sel = k == selected
                val fg = if (sel || lv >= 3) Color.WHITE else Ui.INK
                val box = FrameLayout(this@StatsActivity).apply {
                    background = GradientDrawable().apply {
                        setColor(if (sel) Ui.INK else if (future) 0xFFF7F9FA.toInt() else Ui.HEAT[lv])
                        cornerRadius = dp(12).toFloat()
                        if (k == todayKey && !sel) setStroke(dp(2), Ui.INK)
                    }
                    addView(tv("$d", 10f, fg, 600).apply { alpha = if (future) 0.3f else 0.6f },
                        FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.START).apply { setMargins(dp(7), dp(5), 0, 0) })
                    // Số phút kèm ký hiệu ′ nhỏ hơn, để không lẫn với số ngày
                    if (ms > 0) addView(tv(Ui.numUnit(this@StatsActivity, "${ms / 60000}", "′", 15, 12, fg, fg), 15f),
                        FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, dp(7), dp(5)) })
                    if (!future) setOnClickListener { selected = k; render() }
                }
                grid.addView(box, cell(cellH))
            }
            addView(grid)

            // Chú thích mức đậm nhạt
            val leg = LinearLayout(this@StatsActivity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END or Gravity.CENTER_VERTICAL
                setPadding(0, dp(12), 0, 0)
                addView(tv("Ít", 11f, 0xFF8A97A5.toInt(), 500).apply { setPadding(0, 0, dp(4), 0) })
                Ui.HEAT.forEach { h ->
                    addView(View(this@StatsActivity).apply { background = round(h, 4) },
                        LinearLayout.LayoutParams(dp(12), dp(12)).apply { marginEnd = dp(4) })
                }
                addView(tv("Nhiều phút", 11f, 0xFF8A97A5.toInt(), 500))
            }
            addView(leg)
            if (!wide) detail()?.let { v ->
                addView(View(this@StatsActivity).apply { setBackgroundColor(0xFFEEF2F5.toInt()) },
                    LinearLayout.LayoutParams(MATCH_PARENT, dp(1)).apply { topMargin = dp(14); bottomMargin = dp(14) })
                addView(v)
            }
        }

        // ---- Bố cục ----
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(if (wide) 20 else 16), dp(20), dp(if (wide) 20 else 16), dp(32))
        }
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(20))
            addView(tv("‹", 22f, Ui.INK, 600).apply {
                gravity = Gravity.CENTER; background = round(Color.WHITE, 20); elevation = dp(1).toFloat()
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(12) }
                setOnClickListener { finish() }
            })
            addView(tv("Thời gian nghe", 22f, Ui.INK, 700))
        })
        if (wide) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            left.addView(hero); left.addView(tiles)
            detail()?.let { v -> left.addView(card().apply { addView(v) }) }
            row.addView(left, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(14) })
            row.addView(calCard, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1.15f))
            root.addView(row)
        } else {
            root.addView(hero); root.addView(tiles); root.addView(calCard)
        }
        val keepY = scroller?.scrollY ?: 0
        val sv = ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            addView(FrameLayout(this@StatsActivity).apply {
                addView(root, FrameLayout.LayoutParams(if (wide) MATCH_PARENT else minOf(resources.displayMetrics.widthPixels, dp(560)),
                    WRAP_CONTENT, Gravity.CENTER_HORIZONTAL))
            })
        }
        scroller = sv
        setContentView(sv)
        sv.post { sv.scrollTo(0, keepY) }
    }

    private fun cell(h: Int) = GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply {
        width = 0; height = h; setMargins(dp(2), dp(2), dp(2), dp(3))
    }
}

package vn.docto.app

import org.junit.Assert.assertTrue
import org.junit.Test
import vn.docto.app.vieneu.VietnameseG2P
import java.io.File

/**
 * So bộ chuyển chữ sang âm vị trong app với gói chính chủ của VieNeu (sea-g2p, chạy bằng Python
 * lúc soạn test, kết quả lưu ở g2p_expected.txt). Lệch nhiều thì giọng đọc sai chữ.
 */
class VieNeuG2PTest {
    private fun res(name: String) = File(javaClass.classLoader!!.getResource(name).toURI())

    @Test
    fun khopVoiSeaG2p() {
        val g = VietnameseG2P { File("src/main/assets/vieneu/vi_g2p.tsv").inputStream() }
        val cases = res("g2p_cases.txt").readLines().filter { it.isNotBlank() }
        val want = res("g2p_expected.txt").readLines().filter { it.isNotBlank() }
        var same = 0
        var total = 0
        for ((i, c) in cases.withIndex()) {
            val a = g.textToPhonemes(c).split(' ')
            val b = want[i].split(' ')
            val n = maxOf(a.size, b.size)
            total += n
            val hit = lcs(a.map { it.trimEnd('.', ',', '?', '!') }, b.map { it.trimEnd('.', ',', '?', '!') })
            same += hit
            if (hit < n) println("LỆCH: $c\n  app: ${a.joinToString(" ")}\n  gốc: ${want[i]}")
        }
        val pct = same * 100 / maxOf(1, total)
        println("Khớp $pct% ($same/$total từ)")
        assertTrue("Khớp quá ít: $pct%", pct >= 85)
    }

    /** Số từ trùng theo thứ tự (dãy con chung dài nhất), để một từ lệch không kéo lệch cả câu. */
    private fun lcs(a: List<String>, b: List<String>): Int {
        val d = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in 1..a.size) for (j in 1..b.size)
            d[i][j] = if (a[i - 1] == b[j - 1]) d[i - 1][j - 1] + 1 else maxOf(d[i - 1][j], d[i][j - 1])
        return d[a.size][b.size]
    }
}

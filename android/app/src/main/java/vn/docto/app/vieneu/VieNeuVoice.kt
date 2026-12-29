package vn.docto.app.vieneu

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.io.File
import java.io.FilterInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Giọng VieNeu-TTS v3 Turbo (Phạm Nguyễn Ngọc Bảo, Apache-2.0) chạy offline bằng audio.cpp.
 * Tệp giọng Q4_K (~130 MB) do workflow vieneu-model.yml nén từ bản gốc và đăng ở Releases của repo này.
 * 25 người đọc lấy từ turbo_voices.bin (của NovelR, MIT).
 */
object VieNeuVoice {
    private const val TAG_REL = "vieneu-v3-turbo-q4k-1"
    private const val FILE = "vieneu-v3-turbo-q4_k.gguf"
    private const val URL_MODEL = "https://github.com/nguyenduclong93/Readout/releases/download/$TAG_REL/$FILE"
    const val SHA256 = "3431791f7aba30a3b3a55fb90de28e4c1b720082f5ce27f66bf194d862c16d85"
    const val SIZE_MB = 130
    private const val SR = 48000

    data class Voice(val id: String, val name: String, val note: String)

    /** Thứ tự hiển thị: giọng Bắc trước, Ngọc Linh đầu tiên (Logan chọn). */
    val VOICES = listOf(
        Voice("ngoc_linh", "Ngọc Linh", "Nữ Bắc"), Voice("ngoc_huyen", "Ngọc Huyền", "Nữ Bắc"),
        Voice("mai_anh", "Mai Anh", "Nữ Bắc"), Voice("truc_ly", "Trúc Ly", "Nữ Bắc"),
        Voice("quynh_anh", "Quỳnh Anh", "Nữ Bắc"), Voice("doan_trang", "Đoan Trang", "Nữ Bắc"),
        Voice("hai_dang", "Hải Đăng", "Nam Bắc"), Voice("thien_minh", "Thiện Minh", "Nam Bắc"),
        Voice("minh_duc", "Minh Đức", "Nam Bắc"), Voice("thanh_binh", "Thanh Bình", "Nam Bắc"),
        Voice("quoc_tuan", "Quốc Tuấn", "Nam Bắc"), Voice("pham_tuyen", "Phạm Tuyên", "Nam Bắc"),
        Voice("xuan_vinh", "Xuân Vĩnh", "Nam Bắc"), Voice("thien_tam_duc", "Thiền Tâm Đức", "Nam Bắc"),
        Voice("adam_bua", "Adam Bựa", "Nam Bắc"),
        Voice("ngoc_tran", "Ngọc Trân", "Nữ Trung"), Voice("quang_son", "Quang Sơn", "Nam Trung"),
        Voice("thuy_dung", "Thùy Dung", "Nữ Nam"), Voice("my_duyen", "Mỹ Duyên", "Nữ Nam"),
        Voice("kim_thanh", "Kim Thanh", "Nữ Nam"), Voice("thuc_doan", "Thục Đoan", "Nữ Nam"),
        Voice("duc_tri", "Đức Trí", "Nam Nam"), Voice("minh_triet", "Minh Triết", "Nam Nam"),
        Voice("thai_son", "Thái Sơn", "Nam Nam"), Voice("adam", "Adam", "Nam Nam"),
    )

    fun supported() = VieNeuBridge.available()
    private fun file(c: Context) = File(File(c.filesDir, "voices"), FILE)
    fun installed(c: Context) = File(file(c).path + ".ok").exists()

    // ---------- Tải ----------

    /** 0..100 đang tải, -1 lỗi, null không tải. */
    @Volatile var progress: Int? = null

    fun download(c: Context, onChange: () -> Unit) {
        if (progress?.let { it in 0..99 } == true) return
        progress = 0; onChange()
        Thread {
            val f = file(c)
            val tmp = File(f.path + ".part")
            try {
                f.parentFile?.mkdirs()
                val con = URL(URL_MODEL).openConnection() as HttpURLConnection
                con.instanceFollowRedirects = true
                con.connectTimeout = 15000; con.readTimeout = 60000
                val total = con.contentLengthLong.takeIf { it > 0 } ?: (SIZE_MB * 1_000_000L)
                val md = MessageDigest.getInstance("SHA-256")
                var read = 0L
                var last = 0
                val inp = object : FilterInputStream(con.inputStream) {
                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        val n = super.read(b, off, len)
                        if (n > 0) {
                            md.update(b, off, n); read += n
                            val pct = (read * 100 / total).toInt().coerceIn(0, 99)
                            if (pct != last) { last = pct; progress = pct; onChange() }
                        }
                        return n
                    }
                }
                inp.use { i -> tmp.outputStream().use { o -> i.copyTo(o, 1 shl 16) } }
                con.disconnect()
                val got = md.digest().joinToString("") { "%02x".format(it) }
                if (got != SHA256) throw RuntimeException("tệp tải về không khớp mã kiểm tra")
                if (!tmp.renameTo(f)) throw RuntimeException("không lưu được tệp")
                File(f.path + ".ok").writeText("1")
                progress = null
            } catch (e: Exception) {
                tmp.delete(); progress = -1
            }
            onChange()
        }.start()
    }

    fun delete(c: Context) {
        stop(); bridge.close()
        file(c).delete(); File(file(c).path + ".ok").delete()
    }

    // ---------- Đọc ----------

    private val bridge = VieNeuBridge()
    private var g2p: VietnameseG2P? = null
    private var voices: Map<String, Pair<String, String>>? = null   // id -> (speaker csv, ref codes csv)
    @Volatile private var gen = 0
    @Volatile private var track: AudioTrack? = null

    /** true từ lúc bấm đọc tới khi phát ra tiếng đầu tiên (nạp giọng + soạn câu đầu). */
    @Volatile var warming = false; private set
    /** Gọi khi [warming] đổi, để màn cài đặt hiện "Đang nạp giọng…". */
    var onStatus: (() -> Unit)? = null
    private fun setWarming(v: Boolean) { if (warming != v) { warming = v; onStatus?.invoke() } }

    /** Nạp sẵn giọng ở nền (khi mở màn cài đặt) để chạm nghe thử là có tiếng nhanh. */
    fun preload(c: Context) {
        if (!installed(c) || bridge.isLoaded || !supported()) return
        Thread { runCatching { prepare(c.applicationContext) } }.start()
    }

    @Synchronized
    private fun prepare(c: Context) {
        if (g2p == null) g2p = VietnameseG2P { c.assets.open("vieneu/vi_g2p.tsv") }
        if (voices == null) voices = readVoices(c)
        if (!bridge.isLoaded) {
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
            if (!bridge.load(file(c).absolutePath, threads)) throw RuntimeException("không mở được giọng VieNeu")
        }
    }

    private fun readVoices(c: Context): Map<String, Pair<String, String>> {
        val buf = ByteBuffer.wrap(c.assets.open("vieneu/turbo_voices.bin").use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN)
        val out = HashMap<String, Pair<String, String>>()
        repeat(buf.int) {
            val id = ByteArray(buf.int).also { buf.get(it) }.toString(Charsets.UTF_8)
            val spk = FloatArray(192) { buf.float }.joinToString(",") { String.format(Locale.US, "%.6f", it) }
            val n = buf.int * 16
            val ref = StringBuilder(n * 5)
            for (i in 0 until n) { if (i > 0) ref.append(' '); ref.append(buf.short.toInt()) }
            out[id] = spk to ref.toString()
        }
        return out
    }

    /** Cắt thành câu/vế ngắn (≤ ~150 ký tự): mô hình đọc từng câu, câu ngắn thì bắt đầu phát sớm. */
    internal fun clauses(parts: List<String>): List<String> {
        val out = ArrayList<String>()
        for (p in parts) {
            val sents = p.replace('\n', ' ').split(Regex("(?<=[.!?…])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
            for (s in sents) {
                if (s.length <= 150) { out += s; continue }
                val sb = StringBuilder()
                for (piece in s.split(Regex("(?<=[,;:])\\s+"))) {
                    if (sb.isNotEmpty() && sb.length + piece.length > 130) { out += sb.toString(); sb.clear() }
                    if (sb.isNotEmpty()) sb.append(' ')
                    sb.append(piece)
                    while (sb.length > 170) {   // vế quá dài không có dấu phẩy: cắt theo từ
                        val cut = sb.lastIndexOf(" ", 130).takeIf { it > 40 } ?: 130
                        out += sb.substring(0, cut).trim(); sb.delete(0, cut)
                    }
                }
                if (sb.isNotBlank()) out += sb.toString().trim()
            }
        }
        return out
    }

    /** Âm thanh một vế: đọc, bỏ khoảng lặng hai đầu, đổi tốc độ, thêm nghỉ cuối. */
    private fun render(text: String, voiceId: String, speed: Float): ShortArray {
        var ph = g2p!!.textToPhonemes(text).trim()
        if (ph.isEmpty()) return ShortArray(0)
        if (ph.last() in ",;:") ph = ph.dropLast(1) + "."
        val v = voices!![voiceId] ?: voices!!["ngoc_linh"] ?: voices!!.values.first()
        var wav = bridge.synth(ph, v.first, v.second)
        if (wav.isEmpty()) throw RuntimeException("VieNeu không đọc được câu này")
        var a = 0; var b = wav.size - 1
        while (a < b && abs(wav[a]) < 0.0016f) a++
        while (b > a && abs(wav[b]) < 0.0016f) b--
        a = (a - SR * 60 / 1000).coerceAtLeast(0); b = (b + SR * 100 / 1000).coerceAtMost(wav.size - 1)
        wav = Wsola.stretch(wav.copyOfRange(a, b + 1), SR, speed.coerceIn(0.7f, 2f))
        val pause = SR * 220 / 1000
        val fade = minOf(SR * 15 / 1000, wav.size / 2)
        return ShortArray(wav.size + pause) { i ->
            if (i >= wav.size) 0 else {
                var x = wav[i]
                if (i < fade) x *= i / fade.toFloat()
                if (i > wav.size - fade) x *= (wav.size - i) / fade.toFloat()
                (x.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            }
        }
    }

    /** Đọc: một luồng soạn trước câu kế tiếp trong lúc luồng kia phát. Lỗi thì trả phần chưa đọc. */
    fun speak(c: Context, voiceId: String, speed: Float, parts: List<String>,
              onDone: () -> Unit, onFail: (List<String>, String) -> Unit) {
        stop()
        val my = ++gen
        val list = clauses(parts)
        if (list.isEmpty()) { onDone(); return }
        val q = ArrayBlockingQueue<Pair<Int, ShortArray>>(2)
        setWarming(true)
        var failAt = -1   // ghi trước khi đưa vào hàng đợi nên luồng phát đọc thấy đúng
        var err = ""
        Thread {
            try { prepare(c.applicationContext) } catch (e: Throwable) { failAt = 0; err = e.message ?: "lỗi"; q.offer(-1 to ShortArray(0)); return@Thread }
            for ((i, s) in list.withIndex()) {
                if (my != gen) return@Thread
                val pcm = try { render(s, voiceId, speed) } catch (e: Throwable) {
                    failAt = i; err = e.message ?: "lỗi"; q.offer(-1 to ShortArray(0)); return@Thread
                }
                while (my == gen && !q.offer(i to pcm, 200, TimeUnit.MILLISECONDS)) { /* chờ chỗ trống */ }
            }
            q.offer(Int.MAX_VALUE to ShortArray(0))
        }.start()
        Thread {
            val min = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val at = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(SR).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(min * 4, SR)).setTransferMode(AudioTrack.MODE_STREAM).build()
            track = at
            try {
                at.play()
                while (my == gen) {
                    val (i, pcm) = q.poll(300, TimeUnit.MILLISECONDS) ?: continue
                    if (my == gen) setWarming(false)
                    if (i == Int.MAX_VALUE) { Thread.sleep(300); if (my == gen) onDone(); break }
                    if (i < 0) { if (my == gen) onFail(list.subList(maxOf(0, failAt), list.size).toList(), err); break }
                    var off = 0
                    while (off < pcm.size && my == gen) {
                        val n = at.write(pcm, off, minOf(4800, pcm.size - off))
                        if (n <= 0) break
                        off += n
                    }
                }
            } finally {
                if (track === at) track = null
                runCatching { at.stop(); at.release() }
            }
        }.start()
    }

    fun stop() {
        gen++
        setWarming(false)
        track?.let { runCatching { it.pause(); it.flush() } }
    }
}

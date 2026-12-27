package vn.docto.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Giọng mã nguồn mở tải về máy, đọc không cần mạng, miễn phí (thư viện sherpa-onnx, Apache-2.0).
 * Tải bộ giọng một lần từ trang phát hành của sherpa-onnx trên GitHub, giải nén vào bộ nhớ app.
 */
object LocalVoice {
    private const val BASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/"

    data class Pack(
        val id: String, val name: String, val desc: String, val dir: String,
        val sizeMb: Int, val speakers: Int, val supertonic: Boolean, val onnx: String = "",
    )

    // Chỉ còn Supertonic: từ sherpa-onnx 2.0 giọng Piper (VAIS1000, 25 giờ) không còn bộ chuyển chữ
    // thành âm (espeak bị bỏ) nên đọc tiếng Việt báo lỗi; đã thử trên máy chủ 27/12.
    val PACKS = listOf(
        Pack("st3", "Supertonic 3", "10 người đọc, tự nhiên", "sherpa-onnx-supertonic-3-tts-int8-2026-05-11", 129, 10, true),
    )
    /** Tên người đọc của Supertonic theo thứ tự sid (tệp giọng xếp theo tên: F1..F5 rồi M1..M5). */
    val SPEAKERS = listOf("Nữ 1", "Nữ 2", "Nữ 3", "Nữ 4", "Nữ 5", "Nam 1", "Nam 2", "Nam 3", "Nam 4", "Nam 5")
    private val OLD_DIRS = listOf("vits-piper-vi_VN-vais1000-medium", "vits-piper-vi_VN-25hours_single-low")

    /** Xoá bộ giọng Piper cũ đã tải (không dùng được nữa) để trả lại dung lượng. */
    fun cleanup(c: Context) {
        Thread { OLD_DIRS.forEach { File(root(c), it).deleteRecursively() } }.start()
    }

    fun pack(id: String?): Pack? = PACKS.firstOrNull { it.id == id }
    private fun root(c: Context) = File(c.filesDir, "voices")
    fun dirOf(c: Context, p: Pack) = File(root(c), p.dir)
    fun installed(c: Context, p: Pack) = File(dirOf(c, p), ".ok").exists()

    // ---------- Tải bộ giọng ----------

    /** Tiến độ tải theo id bộ giọng: 0..100, -1 là lỗi. */
    val progress = HashMap<String, Int>()

    fun download(c: Context, p: Pack, onChange: () -> Unit) {
        if (progress[p.id]?.let { it in 0..99 } == true) return
        progress[p.id] = 0; onChange()
        Thread {
            val tmp = File(root(c), "tmp-${p.id}")
            try {
                tmp.deleteRecursively(); tmp.mkdirs()
                var con = URL(BASE + p.dir + ".tar.bz2").openConnection() as HttpURLConnection
                con.instanceFollowRedirects = true
                con.connectTimeout = 15000; con.readTimeout = 60000
                val total = con.contentLengthLong.takeIf { it > 0 } ?: (p.sizeMb * 1_000_000L)
                var read = 0L
                var last = 0
                val counting = object : FilterInputStream(con.inputStream) {
                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        val n = super.read(b, off, len)
                        if (n > 0) {
                            read += n
                            val pct = (read * 100 / total).toInt().coerceIn(0, 99)
                            if (pct != last) { last = pct; progress[p.id] = pct; onChange() }
                        }
                        return n
                    }
                }
                untar(BZip2CompressorInputStream(counting.buffered(1 shl 16)), tmp)
                con.disconnect()
                val got = File(tmp, p.dir)
                if (!got.isDirectory) throw RuntimeException("thiếu thư mục giọng")
                val dst = dirOf(c, p)
                dst.deleteRecursively()
                if (!got.renameTo(dst)) throw RuntimeException("không chuyển được thư mục")
                File(dst, ".ok").writeText("1")
                tmp.deleteRecursively()
                progress.remove(p.id)
            } catch (e: Exception) {
                tmp.deleteRecursively()
                progress[p.id] = -1
            }
            onChange()
        }.start()
    }

    private fun untar(input: InputStream, into: File) {
        val base = into.canonicalPath + File.separator
        TarArchiveInputStream(input).use { tar ->
            while (true) {
                val e = tar.nextEntry ?: break
                val f = File(into, e.name)
                if (!f.canonicalPath.startsWith(base)) continue   // chặn đường dẫn thoát ra ngoài
                if (e.isDirectory) { f.mkdirs(); continue }
                f.parentFile?.mkdirs()
                f.outputStream().use { out -> tar.copyTo(out, 1 shl 16) }
            }
        }
    }

    fun delete(c: Context, p: Pack) {
        if (loadedId == p.id) release()
        dirOf(c, p).deleteRecursively()
    }

    // ---------- Đọc ----------

    private val exec = Executors.newSingleThreadExecutor()
    @Volatile private var gen = 0
    @Volatile private var track: AudioTrack? = null
    private var tts: OfflineTts? = null
    private var loadedId: String? = null

    private fun release() { tts?.release(); tts = null; loadedId = null }

    private fun load(c: Context, p: Pack): OfflineTts {
        tts?.let { if (loadedId == p.id) return it }
        release()
        val d = dirOf(c, p).absolutePath
        val model = if (p.supertonic) OfflineTtsModelConfig(
            supertonic = OfflineTtsSupertonicModelConfig(
                durationPredictor = "$d/duration_predictor.int8.onnx",
                textEncoder = "$d/text_encoder.int8.onnx",
                vectorEstimator = "$d/vector_estimator.int8.onnx",
                vocoder = "$d/vocoder.int8.onnx",
                ttsJson = "$d/tts.json",
                unicodeIndexer = "$d/unicode_indexer.bin",
                voiceStyle = "$d/voice.bin",
            ),
            numThreads = 4,
        ) else OfflineTtsModelConfig(
            vits = OfflineTtsVitsModelConfig(
                model = "$d/${p.onnx}",
                tokens = "$d/tokens.txt",
                dataDir = "$d/espeak-ng-data",
            ),
            numThreads = 4,
        )
        val t = OfflineTts(null, OfflineTtsConfig(model = model))
        tts = t; loadedId = p.id
        return t
    }

    /** Đọc các đoạn bằng bộ giọng đã tải. Lỗi thì trả phần chưa đọc cho giọng Google. */
    fun speak(c: Context, p: Pack, sid: Int, speed: Float, parts: List<String>,
              onDone: () -> Unit, onFail: (List<String>, String) -> Unit) {
        stop()
        val my = ++gen
        // Đoạn đầu ngắn để bắt đầu phát sớm, các đoạn sau dài hơn
        val all = GeminiVoice.chunks(parts, 240)
        val list = if (all.isNotEmpty() && all[0].length > 100) GeminiVoice.chunks(listOf(all[0]), 100) + all.drop(1) else all
        if (list.isEmpty()) { onDone(); return }
        exec.execute {
            val t: OfflineTts
            try { t = load(c.applicationContext, p) } catch (e: Throwable) {
                if (my == gen) onFail(list, "không mở được bộ giọng: ${e.message}"); return@execute
            }
            if (my != gen) return@execute
            val rate = t.sampleRate()
            val at = newTrack(rate)
            track = at
            try {
                at.play()
                for ((i, s) in list.withIndex()) {
                    if (my != gen) return@execute
                    val cfg = GenerationConfig(
                        sid = sid.coerceIn(0, maxOf(0, p.speakers - 1)),
                        speed = speed,
                        numSteps = 6,
                        extra = if (p.supertonic) mapOf("lang" to "vi") else emptyMap(),
                    )
                    try {
                        t.generateWithConfigAndCallback(s, cfg) { samples ->
                            if (my != gen) return@generateWithConfigAndCallback 0
                            val pcm = ShortArray(samples.size) { k -> (samples[k].coerceIn(-1f, 1f) * 32767f).toInt().toShort() }
                            at.write(pcm, 0, pcm.size)
                            if (my == gen) 1 else 0
                        }
                    } catch (e: Throwable) {
                        if (my == gen) onFail(list.subList(i, list.size).toList(), e.message ?: "lỗi"); return@execute
                    }
                    if (my != gen) return@execute
                    at.write(ShortArray(rate / 5), 0, rate / 5)
                }
                Thread.sleep(400)
                if (my == gen) onDone()
            } finally {
                if (track === at) track = null
                runCatching { at.stop(); at.release() }
            }
        }
    }

    fun stop() {
        gen++
        track?.let { runCatching { it.pause(); it.flush() } }
    }

    private fun newTrack(rate: Int): AudioTrack {
        val min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        return AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(min * 4, rate * 2))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }
}

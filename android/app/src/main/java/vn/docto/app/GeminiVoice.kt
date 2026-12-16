package vn.docto.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * Giọng Gemini (vd Algieba): gửi từng đoạn ngắn lên Gemini API, nhận âm thanh PCM 24 kHz rồi phát.
 * Tải trước đoạn kế tiếp trong lúc đang phát để không ngắt quãng. Lỗi mạng/khoá thì trả phần còn lại
 * cho giọng Google trong máy đọc tiếp.
 */
object GeminiVoice {
    const val MODEL = "gemini-3.8-flash-lite-tts"
    private const val URL_API = "https://generativelanguage.googleapis.com/v1beta/interactions"
    private const val RATE = 24000

    private val pool = Executors.newFixedThreadPool(3)
    @Volatile private var gen = 0
    @Volatile private var track: AudioTrack? = null

    /** Tách thành đoạn ≤ max ký tự, ưu tiên cắt ở cuối câu. */
    fun chunks(parts: List<String>, max: Int = 320): List<String> {
        val out = ArrayList<String>()
        for (p in parts) {
            var rest = p.trim()
            while (rest.length > max) {
                val win = rest.substring(0, max)
                var cut = maxOf(win.lastIndexOf(". "), win.lastIndexOf("! "), win.lastIndexOf("? "), win.lastIndexOf('\n'))
                if (cut < max / 3) cut = win.lastIndexOf(", ")
                if (cut < max / 3) cut = win.lastIndexOf(' ')
                if (cut <= 0) cut = max - 1
                out.add(rest.substring(0, cut + 1).trim())
                rest = rest.substring(cut + 1).trim()
            }
            if (rest.isNotEmpty()) out.add(rest)
        }
        return out
    }

    /** Gọi API cho một đoạn, trả về PCM 16-bit mono 24 kHz. Ném lỗi nếu thất bại. */
    fun synth(text: String, key: String, voice: String): ByteArray {
        val body = JSONObject()
            .put("model", MODEL)
            .put("input", JSONArray().put(JSONObject().put("type", "user_input").put("content",
                JSONArray().put(JSONObject().put("type", "text").put("text", text)))))
            .put("response_format", JSONObject().put("type", "audio").put("mime_type", "audio/l16"))
            .put("generation_config", JSONObject().put("speech_config", JSONArray().put(JSONObject().put("voice", voice))))
        val con = URL(URL_API).openConnection() as HttpURLConnection
        con.requestMethod = "POST"
        con.connectTimeout = 10000; con.readTimeout = 30000
        con.doOutput = true
        con.setRequestProperty("Content-Type", "application/json")
        con.setRequestProperty("x-goog-api-key", key)
        con.outputStream.use { it.write(body.toString().toByteArray()) }
        val code = con.responseCode
        val txt = (if (code in 200..299) con.inputStream else con.errorStream)?.bufferedReader()?.readText() ?: ""
        con.disconnect()
        if (code !in 200..299) throw RuntimeException("Gemini $code: ${txt.take(200)}")
        val b64 = findAudio(JSONObject(txt)) ?: throw RuntimeException("Gemini: không có âm thanh")
        var pcm = Base64.decode(b64, Base64.DEFAULT)
        // Phòng khi máy chủ trả WAV: bỏ phần đầu RIFF 44 byte.
        if (pcm.size > 44 && pcm[0] == 'R'.code.toByte() && pcm[1] == 'I'.code.toByte()) pcm = pcm.copyOfRange(44, pcm.size)
        return pcm
    }

    /** Tìm chuỗi base64 âm thanh trong phản hồi (steps[].content[].data, hoặc dạng inlineData cũ). */
    private fun findAudio(o: Any?): String? {
        when (o) {
            is JSONObject -> {
                val d = o.optString("data", "")
                if (d.length > 200) return d
                for (k in o.keys()) findAudio(o.opt(k))?.let { return it }
            }
            is JSONArray -> for (i in 0 until o.length()) findAudio(o.opt(i))?.let { return it }
        }
        return null
    }

    /**
     * Đọc các đoạn. [onDone] gọi khi đọc xong; [onFail] nhận phần chưa đọc được khi lỗi.
     * Gọi lại speak() hoặc stop() sẽ huỷ lượt đang đọc.
     */
    fun speak(parts: List<String>, key: String, voice: String, speed: Float,
              onDone: () -> Unit, onFail: (List<String>, String) -> Unit) {
        stop()
        val my = ++gen
        val list = chunks(parts)
        if (list.isEmpty()) { onDone(); return }
        pool.execute {
            val t = newTrack(speed)
            track = t
            try {
                var next: Future<ByteArray> = pool.submit<ByteArray> { synth(list[0], key, voice) }
                for (i in list.indices) {
                    val pcm = try { next.get() } catch (e: Exception) {
                        if (my == gen) onFail(list.subList(i, list.size).toList(), e.cause?.message ?: e.message ?: "lỗi")
                        return@execute
                    }
                    if (i + 1 < list.size) { val s = list[i + 1]; next = pool.submit<ByteArray> { synth(s, key, voice) } }
                    if (my != gen) return@execute
                    if (t.playState != AudioTrack.PLAYSTATE_PLAYING) t.play()
                    var off = 0
                    while (off < pcm.size && my == gen) {
                        val n = t.write(pcm, off, minOf(8192, pcm.size - off))
                        if (n <= 0) break
                        off += n
                    }
                    if (my != gen) return@execute
                    // Ngắt ngắn giữa các đoạn cho dễ nghe.
                    t.write(ByteArray(RATE / 5 * 2), 0, RATE / 5 * 2)
                }
                // Chờ phát hết phần còn trong bộ đệm.
                Thread.sleep(400)
                if (my == gen) onDone()
            } finally {
                if (track === t) track = null
                runCatching { t.stop(); t.release() }
            }
        }
    }

    fun stop() {
        gen++
        track?.let { runCatching { it.pause(); it.flush() } }
    }

    private fun newTrack(speed: Float): AudioTrack {
        val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(min * 4, RATE))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        runCatching { t.playbackParams = PlaybackParams().setSpeed(speed).setPitch(1f) }
        return t
    }
}

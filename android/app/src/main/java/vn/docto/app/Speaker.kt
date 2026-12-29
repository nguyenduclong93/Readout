package vn.docto.app

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Một bộ đọc dùng chung cho cả app: giọng tiếng Việt, ưu tiên bộ đọc của Google. */
object Speaker {
    private const val GOOGLE_TTS = "com.google.android.tts"
    private const val PREFS = "doc"
    private val VI = Locale("vi", "VN")

    private var app: Context? = null
    private var tts: TextToSpeech? = null
    var ready = false; private set
    private var pending: List<String>? = null
    private var lastId = ""
    @Volatile private var usingGemini = false
    var viOk = false; private set

    /** Gọi khi bắt đầu đọc (true) và khi đọc xong hoặc dừng (false). */
    var onState: ((Boolean) -> Unit)? = null
    /** Riêng cho màn cài đặt: nút Nghe thử thành Dừng khi đang đọc. */
    var onUi: ((Boolean) -> Unit)? = null
    var speaking = false; private set

    fun rate(ctx: Context): Float = ctx.getSharedPreferences(PREFS, 0).getFloat("rate", 1.25f)
    fun setRate(ctx: Context, r: Float) {
        ctx.getSharedPreferences(PREFS, 0).edit().putFloat("rate", r).apply()
        tts?.setSpeechRate(r)
    }

    fun init(ctx: Context) {
        if (tts != null) return
        val app = ctx.applicationContext
        this.app = app
        val hasGoogle = try { app.packageManager.getPackageInfo(GOOGLE_TTS, 0); true } catch (e: Exception) { false }
        val listener = TextToSpeech.OnInitListener { status ->
            val t = tts ?: return@OnInitListener
            if (status != TextToSpeech.SUCCESS) return@OnInitListener
            val r = t.setLanguage(VI)
            viOk = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            t.setSpeechRate(rate(app))
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { if (id == lastId && !usingGemini) setSpeaking(false) }
                @Deprecated("old") override fun onError(id: String?) { if (id == lastId && !usingGemini) setSpeaking(false) }
                override fun onStop(id: String?, interrupted: Boolean) { if (!usingGemini) setSpeaking(false) }
            })
            ready = true
            pending?.let { pending = null; speak(it) }
        }
        tts = if (hasGoogle) TextToSpeech(app, listener, GOOGLE_TTS) else TextToSpeech(app, listener)
    }

    @Synchronized private fun setSpeaking(v: Boolean) {
        if (speaking == v) return
        speaking = v
        app?.let { if (v) Stats.begin(it, lastParts) else Stats.end(it) }
        onState?.invoke(v)
        onUi?.invoke(v)
    }

    // ---- Chọn giọng: "google" (trong máy, mặc định) hoặc "gemini" (cần mạng + khoá) ----
    fun voice(ctx: Context): String = ctx.getSharedPreferences(PREFS, 0).getString("voice", "google") ?: "google"
    fun geminiKey(ctx: Context): String = ctx.getSharedPreferences(PREFS, 0).getString("gkey", "") ?: ""
    fun geminiVoice(ctx: Context): String = ctx.getSharedPreferences(PREFS, 0).getString("gvoice", "Algieba") ?: "Algieba"
    fun localPack(ctx: Context): String = ctx.getSharedPreferences(PREFS, 0).getString("pack", "vieneu")?.takeIf { it == "vieneu" || LocalVoice.pack(it) != null } ?: "vieneu"
    fun vieneuVoice(ctx: Context): String = ctx.getSharedPreferences(PREFS, 0).getString("vvoice", "ngoc_linh") ?: "ngoc_linh"
    fun localSid(ctx: Context): Int = ctx.getSharedPreferences(PREFS, 0).getInt("sid", 0)
    fun lastError(ctx: Context): String = ctx.getSharedPreferences(PREFS, 0).getString("gerr", "") ?: ""

    /** Đọc lần lượt các đoạn; đoạn mới thay cho đoạn đang đọc. */
    private var lastParts: List<String> = emptyList()

    fun speak(parts: List<String>) {
        lastParts = parts
        if (speaking) app?.let { Stats.begin(it, parts) }
        GeminiVoice.stop(); LocalVoice.stop(); vn.docto.app.vieneu.VieNeuVoice.stop()
        val a = app
        if (a != null && voice(a) == "local" && localPack(a) == "vieneu" && vn.docto.app.vieneu.VieNeuVoice.installed(a)) {
            usingGemini = true
            tts?.stop()
            setSpeaking(true)
            vn.docto.app.vieneu.VieNeuVoice.speak(a, vieneuVoice(a), rate(a), parts,
                onDone = { setSpeaking(false) },
                onFail = { rest, err ->
                    a.getSharedPreferences(PREFS, 0).edit().putString("gerr", err).apply()
                    speakLocal(rest)
                })
            return
        }
        val lp = a?.let { LocalVoice.pack(localPack(it)) }
        if (a != null && voice(a) == "local" && lp != null && LocalVoice.installed(a, lp)) {
            usingGemini = true
            tts?.stop()
            setSpeaking(true)
            LocalVoice.speak(a, lp, localSid(a), rate(a), parts,
                onDone = { setSpeaking(false) },
                onFail = { rest, err ->
                    a.getSharedPreferences(PREFS, 0).edit().putString("gerr", err).apply()
                    speakLocal(rest)
                })
            return
        }
        if (a != null && voice(a) == "gemini" && geminiKey(a).isNotBlank()) {
            usingGemini = true
            tts?.stop()
            setSpeaking(true)
            GeminiVoice.speak(parts, geminiKey(a), geminiVoice(a), rate(a),
                onDone = { setSpeaking(false) },
                onFail = { rest, err ->
                    a.getSharedPreferences(PREFS, 0).edit().putString("gerr", err).apply()
                    speakLocal(rest)
                })
            return
        }
        speakLocal(parts)
    }

    /** Đọc bằng giọng trong máy (Google tiếng Việt). */
    private fun speakLocal(parts: List<String>) {
        usingGemini = false
        val t = tts
        if (t == null || !ready) { pending = parts; return }
        val list = parts.map { it.trim() }.filter { it.isNotEmpty() }
        if (list.isEmpty()) { setSpeaking(false); return }
        t.stop()
        val max = TextToSpeech.getMaxSpeechInputLength() - 10
        var n = 0
        for ((i, p) in list.withIndex()) {
            for (chunk in p.chunked(max)) {
                val id = "u${System.nanoTime()}_$n"
                t.speak(chunk, if (n == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, Bundle(), id)
                lastId = id
                n++
            }
            if (i < list.size - 1) t.playSilentUtterance(250, TextToSpeech.QUEUE_ADD, "s${System.nanoTime()}")
        }
        setSpeaking(true)
    }

    fun stop() {
        vn.docto.app.vieneu.VieNeuVoice.stop()
        GeminiVoice.stop()
        LocalVoice.stop()
        tts?.stop()
        setSpeaking(false)
    }
}

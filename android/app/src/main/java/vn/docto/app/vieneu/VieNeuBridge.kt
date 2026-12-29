package vn.docto.app.vieneu

/**
 * Cầu nối JNI sang audio.cpp chạy VieNeu-TTS v3 Turbo (tệp GGUF Q4_K).
 * Theo NovelR (MIT). Thư viện chỉ có trên arm64; máy khác thì [available] = false.
 */
class VieNeuBridge {
    companion object {
        @Volatile private var loaded: Boolean? = null
        /** Lý do không nạp được thư viện (hiện cho người dùng để báo lại). */
        @Volatile var error: String = ""

        fun available(): Boolean {
            loaded?.let { return it }
            synchronized(this) {
                loaded?.let { return it }
                val ok = try {
                    runCatching { System.loadLibrary("c++_shared") }
                    System.loadLibrary("audiocpp")
                    System.loadLibrary("vieneu_jni")
                    true
                } catch (t: Throwable) { error = t.message ?: t.toString(); false }
                loaded = ok
                return ok
            }
        }
    }

    @Volatile private var handle = 0L
    val isLoaded get() = handle != 0L

    @Synchronized
    fun load(modelPath: String, threads: Int): Boolean {
        if (!available()) return false
        if (handle != 0L) return true
        handle = nativeInit(modelPath, threads)
        return handle != 0L
    }

    /** Âm thanh mono 48 kHz dạng float; rỗng nếu lỗi. */
    fun synth(phonemes: String, spkCsv: String, refCsv: String): FloatArray {
        val h = handle
        if (h == 0L || phonemes.isBlank()) return FloatArray(0)
        return nativeSynthesize(h, phonemes, spkCsv, refCsv, 0.75f, 25, 0.95f, 1.2f) ?: FloatArray(0)
    }

    @Synchronized
    fun close() {
        val h = handle
        if (h != 0L) { handle = 0L; runCatching { nativeRelease(h) } }
    }

    private external fun nativeInit(modelPath: String, threads: Int): Long
    private external fun nativeSynthesize(
        handle: Long, phonemes: String, speakerEmbCsv: String, refCodesCsv: String,
        temperature: Float, topK: Int, topP: Float, repetitionPenalty: Float,
    ): FloatArray?
    private external fun nativeRelease(handle: Long)
}

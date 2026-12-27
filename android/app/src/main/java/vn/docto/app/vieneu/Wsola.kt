package vn.docto.app.vieneu

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Đổi tốc độ đọc mà không đổi cao độ giọng (WSOLA). Chép từ NovelR (MIT, licenses/NovelR-MIT.txt).
 * tempo > 1 là nhanh hơn.
 */
object Wsola {
    fun stretch(input: FloatArray, sampleRate: Int, tempo: Float): FloatArray {
        if (kotlin.math.abs(tempo - 1f) < 0.02f) return input
        val windowSize = (0.024f * sampleRate).toInt()
        val halfWin = windowSize / 2
        val searchRange = (0.006f * sampleRate).toInt()
        if (input.size < windowSize * 2) return input

        val targetOutSamples = (input.size / tempo).roundToInt().coerceAtLeast(windowSize)
        val out = FloatArray(targetOutSamples + windowSize)
        val hann = FloatArray(windowSize) { i -> (0.5 * (1.0 - cos(2.0 * PI * i / (windowSize - 1)))).toFloat() }

        var prevChosenInPos = 0
        var outPos = 0
        var frameIdx = 0
        for (i in 0 until windowSize) out[i] = input[i] * hann[i]
        for (i in 0 until halfWin) out[i] = input[i]

        val naturalNext = FloatArray(halfWin)
        while (outPos + halfWin < targetOutSamples) {
            frameIdx++
            val targetInPos = (frameIdx * halfWin * tempo).roundToInt()
            if (targetInPos + windowSize >= input.size) break
            val prevNaturalStart = prevChosenInPos + halfWin
            val bestPos = if (prevNaturalStart + halfWin <= input.size) {
                var normA = 0f
                for (i in 0 until halfWin) {
                    val v = input[prevNaturalStart + i]
                    naturalNext[i] = v
                    if ((i and 3) == 0) normA += v * v
                }
                val minC = (targetInPos - searchRange).coerceAtLeast(0)
                val maxC = (targetInPos + searchRange).coerceAtMost(input.size - windowSize)
                if (normA < 1e-6f || minC >= maxC) {
                    targetInPos.coerceIn(0, input.size - windowSize)
                } else {
                    var chosen = targetInPos.coerceIn(minC, maxC)
                    var best = Float.NEGATIVE_INFINITY
                    var cand = minC
                    while (cand <= maxC) {
                        var dot = 0f
                        var normB = 0f
                        var i = 0
                        while (i < halfWin) {
                            val b = input[cand + i]
                            dot += naturalNext[i] * b
                            normB += b * b
                            i += 4
                        }
                        val ncc = dot / (sqrt((normA * normB).toDouble()).toFloat() + 1e-6f)
                        if (ncc > best) { best = ncc; chosen = cand }
                        cand += 4
                    }
                    chosen
                }
            } else targetInPos.coerceIn(0, input.size - windowSize)

            prevChosenInPos = bestPos
            outPos += halfWin
            if (outPos + windowSize > out.size) break
            for (i in 0 until windowSize) out[outPos + i] += input[bestPos + i] * hann[i]
        }
        val validLen = (outPos + halfWin).coerceIn(1, minOf(targetOutSamples, out.size))
        return out.copyOf(validLen)
    }
}

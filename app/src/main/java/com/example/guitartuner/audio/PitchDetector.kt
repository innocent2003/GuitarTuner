package com.example.guitartuner.audio

/**
 * YIN pitch detection (de Cheveigné & Kawahara, 2002).
 * Returns the fundamental frequency in Hz, or -1 if no clear pitch is found.
 */
class PitchDetector(
    private val sampleRate: Int,
    private val bufferSize: Int,
    private val threshold: Float = 0.15f,
) {
    private val half = bufferSize / 2
    private val yin = FloatArray(half)

    fun detect(buffer: FloatArray): Float {
        // 1. Difference function
        for (tau in 0 until half) yin[tau] = 0f
        for (tau in 1 until half) {
            var sum = 0f
            for (i in 0 until half) {
                val d = buffer[i] - buffer[i + tau]
                sum += d * d
            }
            yin[tau] = sum
        }

        // 2. Cumulative mean normalized difference
        yin[0] = 1f
        var running = 0f
        for (tau in 1 until half) {
            running += yin[tau]
            yin[tau] = if (running == 0f) 1f else yin[tau] * tau / running
        }

        // 3. Absolute threshold
        var tauEstimate = -1
        var tau = 2
        while (tau < half) {
            if (yin[tau] < threshold) {
                while (tau + 1 < half && yin[tau + 1] < yin[tau]) tau++
                tauEstimate = tau
                break
            }
            tau++
        }
        if (tauEstimate == -1) return -1f

        // 4. Parabolic interpolation
        val betterTau = if (tauEstimate in 1 until half - 1) {
            val s0 = yin[tauEstimate - 1]
            val s1 = yin[tauEstimate]
            val s2 = yin[tauEstimate + 1]
            val denom = 2f * (2f * s1 - s2 - s0)
            if (denom != 0f) tauEstimate + (s2 - s0) / denom else tauEstimate.toFloat()
        } else {
            tauEstimate.toFloat()
        }
        return sampleRate / betterTau
    }
}

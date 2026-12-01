package com.example.guitartuner.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Synthesized reference tones, no audio files needed:
 * - [playPluck]: a plucked-string note (2.5 s),
 * - [playSineLoop]: a continuous pure tone until [stop],
 * - [playChord]: a strummed chord.
 */
class TonePlayer {

    companion object {
        const val SAMPLE_RATE = 44100
        const val DURATION_MS = 2500L
        private const val STRUM_DELAY_MS = 35
    }

    private var track: AudioTrack? = null
    private val pluckCache = HashMap<Long, DoubleArray>()

    /** End time of a one-shot sound (a static AudioTrack stays "playing" after its last sample). */
    private var playingUntil = 0L
    private var looping = false

    val isPlaying: Boolean
        get() = track != null && (looping || SystemClock.elapsedRealtime() < playingUntil)

    fun playPluck(freq: Double) {
        playStatic(toPcm(pluck(freq)), loop = false)
    }

    fun playChord(freqs: List<Double>) {
        if (freqs.isEmpty()) return
        val delay = SAMPLE_RATE * STRUM_DELAY_MS / 1000
        val total = (SAMPLE_RATE * DURATION_MS / 1000).toInt() + delay * freqs.size
        val mix = DoubleArray(total)
        freqs.forEachIndexed { i, f ->
            val note = pluck(f)
            val start = i * delay
            for (n in note.indices) if (start + n < total) mix[start + n] += note[n]
        }
        playStatic(toPcm(mix), loop = false)
    }

    /** Pure sine at [freq], looping seamlessly (buffer holds a whole number of cycles). */
    fun playSineLoop(freq: Double) {
        val cycles = maxOf(1, freq.roundToInt())          // ~1 second of audio
        val n = (cycles * SAMPLE_RATE / freq).roundToInt()
        val pcm = ShortArray(n) { i ->
            (sin(2 * PI * cycles * i / n) * 0.6 * Short.MAX_VALUE).toInt().toShort()
        }
        playStatic(pcm, loop = true)
    }

    fun stop() {
        track?.let {
            try { it.stop() } catch (_: IllegalStateException) {}
            it.release()
        }
        track = null
    }

    private fun playStatic(pcm: ShortArray, loop: Boolean) {
        stop()
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        t.write(pcm, 0, pcm.size)
        if (loop) t.setLoopPoints(0, pcm.size, -1)
        t.play()
        track = t
        looping = loop
        playingUntil = SystemClock.elapsedRealtime() + pcm.size * 1000L / SAMPLE_RATE
    }

    /**
     * Plucked-string-like tone: harmonics at exact multiples of [freq], higher ones decaying
     * faster, so the perceived pitch is exactly the target frequency. Normalized to peak 1.
     */
    private fun pluck(freq: Double): DoubleArray = pluckCache.getOrPut((freq * 100).roundToInt().toLong()) {
        val total = (SAMPLE_RATE * DURATION_MS / 1000).toInt()
        val harmonics = (1..10).filter { it * freq < SAMPLE_RATE / 2.5 }
        val out = DoubleArray(total)
        var peak = 1e-9
        for (n in 0 until total) {
            val t = n.toDouble() / SAMPLE_RATE
            var v = 0.0
            for (k in harmonics) {
                val amp = 1.0 / k.toDouble().pow(1.3)
                val decay = 1.2 + 0.9 * k
                v += amp * exp(-decay * t) * sin(2 * PI * k * freq * t)
            }
            out[n] = v
            if (abs(v) > peak) peak = abs(v)
        }
        val attack = SAMPLE_RATE / 200 // 5 ms
        val fadeStart = total - SAMPLE_RATE / 5
        for (n in 0 until total) {
            var v = out[n] / peak
            if (n < attack) v *= n.toDouble() / attack
            if (n > fadeStart) v *= 1.0 - (n - fadeStart).toDouble() / (total - fadeStart)
            out[n] = v
        }
        out
    }

    private fun toPcm(samples: DoubleArray): ShortArray {
        var peak = 1e-9
        for (v in samples) if (abs(v) > peak) peak = abs(v)
        return ShortArray(samples.size) { (samples[it] / peak * 0.8 * Short.MAX_VALUE).toInt().toShort() }
    }
}

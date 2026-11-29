package com.example.guitartuner

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Plays a plucked-string reference note for tuning by ear.
 */
class TonePlayer {

    companion object {
        private const val SAMPLE_RATE = 44100
        const val DURATION_MS = 2500L
    }

    private var track: AudioTrack? = null
    private val cache = HashMap<Int, ShortArray>()

    fun play(string: GuitarString) {
        stop()
        val pcm = cache.getOrPut(string.midi) { synthesize(string.frequency) }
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
        t.play()
        track = t
    }

    fun stop() {
        track?.let {
            try { it.stop() } catch (_: IllegalStateException) {}
            it.release()
        }
        track = null
    }

    /**
     * Plucked-string-like tone: harmonics at exact multiples of [freq], higher ones decaying faster,
     * so the perceived pitch is exactly the target frequency.
     */
    private fun synthesize(freq: Double): ShortArray {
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
        return ShortArray(total) { n ->
            var v = out[n] / peak * 0.8
            if (n < attack) v *= n.toDouble() / attack
            if (n > fadeStart) v *= 1.0 - (n - fadeStart).toDouble() / (total - fadeStart)
            (v * Short.MAX_VALUE).toInt().toShort()
        }
    }
}

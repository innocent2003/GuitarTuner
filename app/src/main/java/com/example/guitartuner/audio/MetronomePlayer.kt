package com.example.guitartuner.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Sample-accurate metronome: a background thread streams PCM in which the clicks are placed
 * at exact sample positions, so the tempo never drifts.
 * [onBeat] is called (on the audio thread) with the beat index in the bar, 0 = accent.
 */
class MetronomePlayer(private val onBeat: (Int) -> Unit) {

    companion object {
        private const val SAMPLE_RATE = 44100
        private const val CHUNK = 512
    }

    @Volatile var bpm: Int = 100
    @Volatile var beatsPerBar: Int = 4

    @Volatile private var running = false
    private var thread: Thread? = null

    private val accentClick = click(1760.0)
    private val normalClick = click(1100.0)

    val isRunning: Boolean get() = running

    fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "metronome").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun stop() {
        running = false
        thread?.join(500)
        thread = null
    }

    private fun loop() {
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minBuf, CHUNK * 4))
            .build()

        val buf = ShortArray(CHUNK)
        var samplesToNextBeat = 0L
        var beat = 0
        var current: ShortArray? = null
        var clickPos = 0
        try {
            track.play()
            while (running) {
                for (i in 0 until CHUNK) {
                    if (samplesToNextBeat <= 0) {
                        val b = beat
                        current = if (b == 0) accentClick else normalClick
                        clickPos = 0
                        onBeat(b)
                        beat = (beat + 1) % beatsPerBar.coerceAtLeast(1)
                        samplesToNextBeat += SAMPLE_RATE * 60L / bpm.coerceIn(20, 300)
                    }
                    val c = current
                    buf[i] = if (c != null && clickPos < c.size) c[clickPos++] else 0
                    samplesToNextBeat--
                }
                track.write(buf, 0, CHUNK)
            }
        } finally {
            try { track.stop() } catch (_: IllegalStateException) {}
            track.release()
        }
    }

    /** Short percussive click: decaying sine burst, ~30 ms. */
    private fun click(freq: Double): ShortArray {
        val n = SAMPLE_RATE * 30 / 1000
        return ShortArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            (sin(2 * PI * freq * t) * exp(-t * 150) * 0.9 * Short.MAX_VALUE).toInt().toShort()
        }
    }
}

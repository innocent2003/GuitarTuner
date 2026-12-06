package com.example.guitartuner.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Sample-accurate metronome: a background thread streams PCM in which the clicks are placed
 * at exact sample positions, so the tempo never drifts. Clicks longer than one beat are cut
 * at the next beat.
 * Each beat of the bar has a level ([levels]: 0 = silent, 1 = normal, 2 = accent). A normal
 * last beat plays its own lower "end of bar" click, so the bar can be followed by ear.
 * [onBeat] is called (on the audio thread) with the beat index in the bar.
 */
class MetronomePlayer(private val onBeat: (Int) -> Unit) {

    companion object {
        private const val SAMPLE_RATE = 44100
        private const val CHUNK = 512
    }

    @Volatile var bpm: Int = 100
    /** One entry per beat of the bar: 0 = silent, 1 = normal click, 2 = accent click. */
    @Volatile var levels: IntArray = intArrayOf(2, 1, 1, 1)

    /** Muted: beats keep coming (for the display) but nothing is heard. */
    @Volatile var muted = false

    @Volatile private var running = false
    private var thread: Thread? = null

    /** First beat of the bar / other beats. Synthesized until [setSounds] provides samples. */
    @Volatile private var accentClick = click(1760.0)
    @Volatile private var normalClick = click(1100.0)
    @Volatile private var endClick = lower(normalClick)

    /**
     * Use these click sounds (mono PCM at 44.1 kHz). Nulls keep the current sound. Without
     * [end], the end-of-bar click is the normal click played lower.
     */
    fun setSounds(accent: ShortArray?, normal: ShortArray?, end: ShortArray? = null) {
        accent?.takeIf { it.isNotEmpty() }?.let { accentClick = it }
        normal?.takeIf { it.isNotEmpty() }?.let { normalClick = it }
        endClick = end?.takeIf { it.isNotEmpty() } ?: lower(normalClick)
    }

    /** [pcm] played slower, so lower in pitch (a fifth down by default). */
    fun lower(pcm: ShortArray, ratio: Double = 2.0 / 3.0): ShortArray {
        val n = (pcm.size / ratio).toInt()
        return ShortArray(n) { i ->
            val pos = i * ratio
            val j = pos.toInt()
            val f = pos - j
            val a = pcm[j.coerceAtMost(pcm.size - 1)]
            val b = pcm[(j + 1).coerceAtMost(pcm.size - 1)]
            (a + (b - a) * f).toInt().toShort()
        }
    }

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
                        val lv = levels
                        if (beat >= lv.size) beat = 0
                        val b = beat
                        current = when {
                            muted -> null
                            lv[b] >= 2 -> accentClick
                            lv[b] == 1 && b == lv.size - 1 && lv.size > 1 -> endClick
                            lv[b] == 1 -> normalClick
                            else -> null
                        }
                        clickPos = 0
                        onBeat(b)
                        beat = (beat + 1) % lv.size.coerceAtLeast(1)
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

    /** Short percussive click: decaying sine burst. */
    fun click(freq: Double, ms: Int = 30, decay: Double = 150.0): ShortArray {
        val n = SAMPLE_RATE * ms / 1000
        return ShortArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            (sin(2 * PI * freq * t) * exp(-t * decay) * 0.9 * Short.MAX_VALUE).toInt().toShort()
        }
    }
}

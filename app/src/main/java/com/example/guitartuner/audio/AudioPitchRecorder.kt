package com.example.guitartuner.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.math.sqrt

/**
 * Reads the microphone on a background thread and reports detected pitch (Hz, or -1 for none).
 * The caller must hold RECORD_AUDIO before calling [start].
 */
class AudioPitchRecorder(private val onPitch: (Float) -> Unit) {

    companion object {
        private const val SAMPLE_RATE = 44100
        private const val FRAME = 4096
        private const val SILENCE_RMS = 0.01f
    }

    @Volatile private var running = false
    private var thread: Thread? = null

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return false
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf, FRAME * 2) * 2,
            )
        } catch (e: Exception) {
            return false
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return false
        }

        running = true
        thread = Thread({
            val detector = PitchDetector(SAMPLE_RATE, FRAME)
            val shorts = ShortArray(FRAME)
            val floats = FloatArray(FRAME)
            try {
                record.startRecording()
                while (running) {
                    var read = 0
                    while (read < FRAME && running) {
                        val n = record.read(shorts, read, FRAME - read)
                        if (n <= 0) break
                        read += n
                    }
                    if (read < FRAME) continue
                    var sumSq = 0f
                    for (i in 0 until FRAME) {
                        val v = shorts[i] / 32768f
                        floats[i] = v
                        sumSq += v * v
                    }
                    val rms = sqrt(sumSq / FRAME)
                    onPitch(if (rms < SILENCE_RMS) -1f else detector.detect(floats))
                }
            } finally {
                try { record.stop() } catch (_: IllegalStateException) {}
                record.release()
            }
        }, "pitch-recorder").apply { start() }
        return true
    }

    fun stop() {
        running = false
        thread?.join(500)
        thread = null
    }
}

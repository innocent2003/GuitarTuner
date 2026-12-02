package com.example.guitartuner.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.annotation.RawRes
import java.nio.ByteOrder
import kotlin.math.floor

/** Decodes a compressed audio resource (e.g. res/raw/*.ogg) to 16-bit mono PCM. */
object SampleDecoder {

    private const val TIMEOUT_US = 10_000L

    /**
     * @param pitchRatio > 1 plays the sample higher (and shorter), < 1 lower; 1 = unchanged.
     * @return PCM at [outRate] Hz, mono.
     */
    fun decode(context: Context, @RawRes resId: Int, outRate: Int = TonePlayer.SAMPLE_RATE, pitchRatio: Double = 1.0): ShortArray {
        val extractor = MediaExtractor()
        context.resources.openRawResourceFd(resId).use { afd ->
            extractor.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
        }
        try {
            val track = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            }
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)

            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
            val interleaved = ShortArrayBuilder()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            try {
                while (!outputDone) {
                    if (!inputDone) {
                        val i = codec.dequeueInputBuffer(TIMEOUT_US)
                        if (i >= 0) {
                            val buf = codec.getInputBuffer(i)!!
                            val n = extractor.readSampleData(buf, 0)
                            if (n < 0) {
                                codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val o = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                    if (o >= 0) {
                        if (info.size > 0) {
                            val buf = codec.getOutputBuffer(o)!!
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            interleaved.append(buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer())
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        rate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                }
            } finally {
                codec.stop()
                codec.release()
            }
            val mono = downmix(interleaved.toArray(), channels)
            return resample(mono, rate.toDouble() * pitchRatio / outRate)
        } finally {
            extractor.release()
        }
    }

    private fun downmix(pcm: ShortArray, channels: Int): ShortArray {
        if (channels <= 1) return pcm
        val frames = pcm.size / channels
        return ShortArray(frames) { f ->
            var sum = 0
            for (c in 0 until channels) sum += pcm[f * channels + c]
            (sum / channels).toShort()
        }
    }

    /** Linear-interpolation resampling: reads the source [step] samples per output sample. */
    private fun resample(src: ShortArray, step: Double): ShortArray {
        if (src.isEmpty() || kotlin.math.abs(step - 1.0) < 1e-9) return src
        val outLen = floor((src.size - 1) / step).toInt().coerceAtLeast(0)
        return ShortArray(outLen) { i ->
            val pos = i * step
            val j = pos.toInt()
            val frac = pos - j
            (src[j] * (1 - frac) + src[minOf(j + 1, src.size - 1)] * frac).toInt().toShort()
        }
    }

    private class ShortArrayBuilder {
        private var data = ShortArray(1 shl 16)
        private var size = 0

        fun append(buf: java.nio.ShortBuffer) {
            val n = buf.remaining()
            if (size + n > data.size) data = data.copyOf(maxOf(data.size * 2, size + n))
            buf.get(data, size, n)
            size += n
        }

        fun toArray(): ShortArray = data.copyOf(size)
    }
}

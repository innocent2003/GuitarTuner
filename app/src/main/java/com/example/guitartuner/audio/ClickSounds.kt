package com.example.guitartuner.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Synthesized metronome sounds (mono PCM, 44.1 kHz). Each kit has an accent and a normal
 * sound; [endBeep] marks the last beat of the bar. "Stick" ([RECORDED]) uses the recorded
 * clicks in res/raw instead.
 */
object ClickSounds {

    private const val RATE = 44100

    /** Names shown in the sound picker. */
    val NAMES = listOf("Classic", "Hi hat", "Beep", "Rim Shot", "Snare", "Stick")

    /** Index of the kit that plays the recorded samples (sound_up / sound_down). */
    const val RECORDED = 5

    /** (accent, normal) for a synthesized kit (any index but [RECORDED]). */
    fun kit(index: Int): Pair<ShortArray, ShortArray> = when (index) {
        1 -> hiHat(0.95, 70.0) to hiHat(0.6, 45.0)
        2 -> beep(1320.0, 0.8) to beep(880.0, 0.65)
        3 -> rimShot(0.95) to rimShot(0.6)
        4 -> snare(0.95) to snare(0.6)
        else -> classicAccent() to classicBeat()
    }

    /**
     * Classic accent: a bright "ping", a 5.48 kHz tone with a 2.06 kHz partial that rings
     * on with a slow decay (it is cut at the next beat).
     */
    private fun classicAccent(): ShortArray = render(450) { t, _ ->
        val attack = (t / 0.0015).coerceAtMost(1.0)
        val release = ((0.45 - t) / 0.03).coerceIn(0.0, 1.0)
        val tone = sin(2 * PI * 5480 * t) + 0.18 * sin(2 * PI * 2055 * t)
        tone / 1.18 * exp(-t * 2.5) * attack * release * 0.8
    }

    /**
     * Classic beat: a short woody knock. Partials measured from the reference: strong at
     * 1.13 and 3.83 kHz, weaker below; loud for ~16 ms, then a quick tail.
     */
    private fun classicBeat(): ShortArray {
        val partials = arrayOf(
            1133.0 to 1.0, 3833.0 to 1.0, 450.0 to 0.45, 4266.0 to 0.4,
            1866.0 to 0.37, 283.0 to 0.32, 2683.0 to 0.27, 683.0 to 0.27,
        )
        val norm = partials.sumOf { it.second }
        return render(90) { t, _ ->
            val env = if (t < 0.016) exp(-t * 20) else 0.38 * exp(-(t - 0.016) * 35)
            val attack = (t / 0.0008).coerceAtMost(1.0)
            partials.sumOf { (f, a) -> a * sin(2 * PI * f * t) } / norm * 1.87 * env * attack * 0.8
        }
    }

    /** End-of-bar sound: a short beep. */
    fun endBeep(): ShortArray = beep(587.0, 0.75, 130)

    private inline fun render(ms: Int, sample: (t: Double, i: Int) -> Double): ShortArray {
        val n = RATE * ms / 1000
        return ShortArray(n) { i ->
            val v = sample(i.toDouble() / RATE, i).coerceIn(-1.0, 1.0)
            (v * Short.MAX_VALUE).toInt().toShort()
        }
    }

    /** Sine with a 2 ms fade-in and an exponential tail. */
    private fun beep(freq: Double, gain: Double, ms: Int = 90): ShortArray = render(ms) { t, _ ->
        val attack = (t / 0.002).coerceAtMost(1.0)
        val release = ((ms / 1000.0 - t) / 0.01).coerceIn(0.0, 1.0)
        sin(2 * PI * freq * t) * attack * release * gain
    }

    /** High-passed white noise, short decay. */
    private fun hiHat(gain: Double, decay: Double): ShortArray {
        val rnd = Random(7)
        var prev = 0.0
        return render(90) { t, _ ->
            val x = rnd.nextDouble(-1.0, 1.0)
            val hp = x - prev // crude high-pass
            prev = x
            hp * 0.6 * exp(-t * decay) * gain
        }
    }

    /** Woody click: two high partials, very fast decay, plus a tiny noise tick. */
    private fun rimShot(gain: Double): ShortArray {
        val rnd = Random(11)
        return render(60) { t, _ ->
            val tone = 0.6 * sin(2 * PI * 1750 * t) + 0.4 * sin(2 * PI * 520 * t)
            val tick = if (t < 0.004) rnd.nextDouble(-1.0, 1.0) * 0.8 else 0.0
            (tone * exp(-t * 90) + tick) * gain
        }
    }

    /** Noise burst over a low drum body. */
    private fun snare(gain: Double): ShortArray {
        val rnd = Random(3)
        return render(160) { t, _ ->
            val body = sin(2 * PI * 190 * t) * exp(-t * 35) * 0.6
            val noise = rnd.nextDouble(-1.0, 1.0) * exp(-t * 22) * 0.55
            (body + noise) * gain
        }
    }
}

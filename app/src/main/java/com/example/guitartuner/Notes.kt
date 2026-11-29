package com.example.guitartuner

import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

data class GuitarString(val label: String, val midi: Int) {
    val frequency: Double get() = Notes.midiToFreq(midi)
}

object Notes {
    private val NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    const val A4 = 440.0

    /** Standard tuning, low to high: E2 A2 D3 G3 B3 E4. */
    val STANDARD = listOf(
        GuitarString("E", 40),
        GuitarString("A", 45),
        GuitarString("D", 50),
        GuitarString("G", 55),
        GuitarString("B", 59),
        GuitarString("e", 64),
    )

    fun midiToFreq(midi: Int): Double = A4 * 2.0.pow((midi - 69) / 12.0)

    fun freqToMidiExact(freq: Double): Double = 69 + 12 * ln(freq / A4) / ln(2.0)

    fun nearestMidi(freq: Double): Int = freqToMidiExact(freq).roundToInt()

    fun name(midi: Int): String = NAMES[((midi % 12) + 12) % 12]

    fun octave(midi: Int): Int = midi / 12 - 1

    /** Cents of [freq] relative to [target] Hz. */
    fun cents(freq: Double, target: Double): Double = 1200 * ln(freq / target) / ln(2.0)

    /** String whose pitch is closest to [freq]. */
    fun nearestString(freq: Double): GuitarString =
        STANDARD.minBy { kotlin.math.abs(cents(freq, it.frequency)) }
}

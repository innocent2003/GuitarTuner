package com.example.guitartuner.music

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

data class GuitarString(val midi: Int) {
    val frequency: Double get() = Notes.midiToFreq(midi)
    val label: String get() = Notes.label(midi)
}

/** Strings ordered low (6th string) to high (1st string). */
data class Tuning(val name: String, val strings: List<GuitarString>)

object Notes {
    private val NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    const val DEFAULT_A4 = 440.0

    /** Reference pitch (calibration). Updated from settings. */
    @Volatile var a4: Double = DEFAULT_A4

    private fun tuning(name: String, vararg midi: Int) = Tuning(name, midi.map { GuitarString(it) })

    val TUNINGS = listOf(
        tuning("Standard Tuning", 40, 45, 50, 55, 59, 64),
        tuning("Drop D", 38, 45, 50, 55, 59, 64),
        tuning("Half Step Down", 39, 44, 49, 54, 58, 63),
        tuning("Full Step Down", 38, 43, 48, 53, 57, 62),
        tuning("Drop C", 36, 43, 48, 53, 57, 62),
        tuning("Open G", 38, 43, 50, 55, 59, 62),
        tuning("Open D", 38, 45, 50, 54, 57, 62),
        tuning("DADGAD", 38, 45, 50, 55, 57, 62),
    )

    /** Standard tuning, low to high: E2 A2 D3 G3 B3 E4. */
    val STANDARD: List<GuitarString> = TUNINGS.first().strings

    fun midiToFreq(midi: Int): Double = a4 * 2.0.pow((midi - 69) / 12.0)

    fun freqToMidiExact(freq: Double): Double = 69 + 12 * ln(freq / a4) / ln(2.0)

    fun nearestMidi(freq: Double): Int = freqToMidiExact(freq).roundToInt()

    fun name(midi: Int): String = NAMES[Math.floorMod(midi, 12)]

    fun octave(midi: Int): Int = Math.floorDiv(midi, 12) - 1

    fun label(midi: Int): String = name(midi) + octave(midi)

    /** Cents of [freq] relative to [target] Hz. */
    fun cents(freq: Double, target: Double): Double = 1200 * ln(freq / target) / ln(2.0)

    /** String in [strings] whose pitch is closest to [freq]. */
    fun nearestString(freq: Double, strings: List<GuitarString> = STANDARD): GuitarString =
        strings.minBy { abs(cents(freq, it.frequency)) }
}

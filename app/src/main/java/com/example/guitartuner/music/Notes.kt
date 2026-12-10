package com.example.guitartuner.music

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

data class GuitarString(val midi: Int) {
    val frequency: Double get() = Notes.midiToFreq(midi)
    val label: String get() = Notes.label(midi)
    val display: String get() = Notes.display(midi)
}

/**
 * A tuning of one instrument. [strings] are in the order of the data (for guitars: low to high).
 * Loaded from assets/tunings.json by [TuningRepository]; [Notes.TUNINGS] is a built-in fallback.
 */
data class Tuning(
    val name: String,
    val strings: List<GuitarString>,
    val id: Int = 0,
    val instrument: String = "Guitar",
    val instrumentType: String = "6-string",
    val category: String = "",
    val subCategory: String? = null,
    /** Prefix of the recorded samples in res/raw, e.g. "guitar" -> guitar_e2.ogg. */
    val soundPrefix: String = "guitar",
    val isPremium: Boolean = false,
) {
    /** e.g. "Guitar 6-string", "Violin". */
    val instrumentLabel: String get() = listOf(instrument, instrumentType).filter { it.isNotBlank() }.joinToString(" ")

    /** Highest-pitched note (strings are not always ordered by pitch, e.g. 12-string pairs). */
    val highest: GuitarString get() = strings.maxBy { it.midi }
}

object Notes {
    private val NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    const val DEFAULT_A4 = 440.0

    /** Reference pitch (calibration). Updated from settings. */
    @Volatile var a4: Double = DEFAULT_A4

    /** Extra offset in cents applied to every target pitch (settings: "Cents"). */
    @Volatile var centsOffset: Double = 0.0

    /** Temperament: cents to add per pitch class (C..B); all zero = equal temperament. */
    @Volatile var temperament: DoubleArray = DoubleArray(12)

    /** How note names are written on screen. */
    enum class Naming { ENGLISH, GERMAN, SOLFEGE }

    @Volatile var naming: Naming = Naming.ENGLISH

    /** Black keys as sharps (C♯) or flats (D♭). */
    @Volatile var useFlats: Boolean = false

    private var nextBuiltInId = -1

    private fun tuning(name: String, vararg midi: Int) =
        Tuning(name, midi.map { GuitarString(it) }, id = nextBuiltInId--, category = name)

    /** Built-in guitar tunings, used if assets/tunings.json cannot be read. */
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

    /** Target frequency of [midi]: A4 calibration, temperament and cents offset applied. */
    fun midiToFreq(midi: Int): Double {
        val cents = temperament[Math.floorMod(midi, 12)] + centsOffset
        return a4 * 2.0.pow((midi - 69) / 12.0 + cents / 1200.0)
    }

    /** Fractional MIDI number of [freq] (calibration and cents offset applied, not the temperament). */
    fun freqToMidiExact(freq: Double): Double = 69 + 12 * ln(freq / a4) / ln(2.0) - centsOffset / 100.0

    fun nearestMidi(freq: Double): Int = freqToMidiExact(freq).roundToInt()

    fun name(midi: Int): String = NAMES[Math.floorMod(midi, 12)]

    fun octave(midi: Int): Int = Math.floorDiv(midi, 12) - 1

    fun label(midi: Int): String = name(midi) + octave(midi)

    /** Note name for display (no octave) in the chosen [naming] and sharps / flats: "C♯", "Re♭", "H". */
    fun displayName(midi: Int): String {
        val pc = Math.floorMod(midi, 12)
        val sharp = NAMES[pc].length > 1
        // Black key: name it from the note below (sharp) or above (flat).
        val letterPc = if (!sharp) pc else if (useFlats) (pc + 1) % 12 else pc - 1
        val sign = if (!sharp) "" else if (useFlats) "♭" else "♯"
        val letter = NAMES[letterPc]
        return when (naming) {
            Naming.ENGLISH -> letter + sign
            Naming.SOLFEGE -> SOLFEGE.getValue(letter) + sign
            // German: B natural is H, B flat is B.
            Naming.GERMAN -> when {
                letter == "B" && sign == "♭" -> "B"
                letter == "B" -> "H$sign"
                else -> letter + sign
            }
        }
    }

    /** Label for display with octave: "C♯6", "D♭6", "H3", "Mi2". */
    fun display(midi: Int): String = displayName(midi) + octave(midi)

    private val SOLFEGE = mapOf("C" to "Do", "D" to "Re", "E" to "Mi", "F" to "Fa", "G" to "Sol", "A" to "La", "B" to "Si")

    private val NOTE_REGEX = Regex("""^([A-Ga-g])([#♯b♭]?)(-?\d+)$""")
    private val BASE = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)

    /** Parses scientific pitch notation ("E2", "C#3", "Bb1") to a MIDI number, or null. */
    fun parse(note: String): Int? {
        val m = NOTE_REGEX.matchEntire(note.trim()) ?: return null
        val (letter, accidental, octave) = m.destructured
        val shift = when (accidental) {
            "#", "♯" -> 1
            "b", "♭" -> -1
            else -> 0
        }
        return (octave.toInt() + 1) * 12 + BASE.getValue(letter.uppercase()[0]) + shift
    }

    /** Cents of [freq] relative to [target] Hz. */
    fun cents(freq: Double, target: Double): Double = 1200 * ln(freq / target) / ln(2.0)

    /** String in [strings] whose pitch is closest to [freq]. */
    fun nearestString(freq: Double, strings: List<GuitarString> = STANDARD): GuitarString =
        strings.minBy { abs(cents(freq, it.frequency)) }
}

package com.example.guitartuner.music

/** Chord quality with its intervals (semitones above the root). */
enum class ChordType(val suffix: String, val intervals: Set<Int>) {
    MAJOR("", setOf(0, 4, 7)),
    MINOR("m", setOf(0, 3, 7)),
    DOM7("7", setOf(0, 4, 7, 10)),
    MAJ7("maj7", setOf(0, 4, 7, 11)),
    MIN7("m7", setOf(0, 3, 7, 10)),
    SUS2("sus2", setOf(0, 2, 7)),
    SUS4("sus4", setOf(0, 5, 7)),
}

/**
 * One way to play a chord on a 6-string guitar in standard tuning.
 * [frets] is low E to high E; -1 = muted, 0 = open.
 */
data class ChordVoicing(val frets: List<Int>) {
    val lowestFret: Int get() = frets.filter { it > 0 }.minOrNull() ?: 0
    val highestFret: Int get() = frets.maxOrNull() ?: 0

    /** MIDI notes that sound, low to high. */
    fun midiNotes(): List<Int> = frets.mapIndexedNotNull { i, f ->
        if (f < 0) null else Notes.STANDARD[i].midi + f
    }
}

data class Chord(val root: Int, val type: ChordType, val voicings: List<ChordVoicing>) {
    val name: String get() = ChordLibrary.ROOT_NAMES[root] + type.suffix
}

object ChordLibrary {
    val ROOT_NAMES = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")

    /** Movable shape with the root on the low E string (fret r). Offsets relative to r; null = muted. */
    private val E_SHAPES: Map<ChordType, List<Int?>> = mapOf(
        ChordType.MAJOR to listOf(0, 2, 2, 1, 0, 0),
        ChordType.MINOR to listOf(0, 2, 2, 0, 0, 0),
        ChordType.DOM7 to listOf(0, 2, 0, 1, 0, 0),
        ChordType.MAJ7 to listOf(0, null, 1, 1, 0, null),
        ChordType.MIN7 to listOf(0, 2, 0, 0, 0, 0),
        ChordType.SUS4 to listOf(0, 2, 2, 2, 0, 0),
    )

    /** Movable shape with the root on the A string (fret r). */
    private val A_SHAPES: Map<ChordType, List<Int?>> = mapOf(
        ChordType.MAJOR to listOf(null, 0, 2, 2, 2, 0),
        ChordType.MINOR to listOf(null, 0, 2, 2, 1, 0),
        ChordType.DOM7 to listOf(null, 0, 2, 0, 2, 0),
        ChordType.MAJ7 to listOf(null, 0, 2, 1, 2, 0),
        ChordType.MIN7 to listOf(null, 0, 2, 0, 1, 0),
        ChordType.SUS2 to listOf(null, 0, 2, 2, 0, 0),
        ChordType.SUS4 to listOf(null, 0, 2, 2, 3, 0),
    )

    /** Common open-position chords that are not covered by the E/A shapes at fret 0. */
    private val OPEN: Map<Pair<Int, ChordType>, List<Int>> = mapOf(
        (0 to ChordType.MAJOR) to listOf(-1, 3, 2, 0, 1, 0),
        (0 to ChordType.DOM7) to listOf(-1, 3, 2, 3, 1, 0),
        (0 to ChordType.MAJ7) to listOf(-1, 3, 2, 0, 0, 0),
        (2 to ChordType.MAJOR) to listOf(-1, -1, 0, 2, 3, 2),
        (2 to ChordType.MINOR) to listOf(-1, -1, 0, 2, 3, 1),
        (2 to ChordType.DOM7) to listOf(-1, -1, 0, 2, 1, 2),
        (2 to ChordType.MAJ7) to listOf(-1, -1, 0, 2, 2, 2),
        (2 to ChordType.MIN7) to listOf(-1, -1, 0, 2, 1, 1),
        (2 to ChordType.SUS2) to listOf(-1, -1, 0, 2, 3, 0),
        (2 to ChordType.SUS4) to listOf(-1, -1, 0, 2, 3, 3),
        (5 to ChordType.MAJ7) to listOf(-1, -1, 3, 2, 1, 0),
        (7 to ChordType.MAJOR) to listOf(3, 2, 0, 0, 0, 3),
        (7 to ChordType.DOM7) to listOf(3, 2, 0, 0, 0, 1),
        (4 to ChordType.SUS2) to listOf(0, 2, 4, 4, 0, 0),
    )

    private fun fromShape(shape: List<Int?>, rootFret: Int) =
        ChordVoicing(shape.map { if (it == null) -1 else it + rootFret })

    private fun build(root: Int, type: ChordType): Chord {
        val voicings = mutableListOf<ChordVoicing>()
        OPEN[root to type]?.let { voicings += ChordVoicing(it) }
        // Root fret on the low E string (E = 4) and on the A string (A = 9).
        val eFret = Math.floorMod(root - 4, 12)
        val aFret = Math.floorMod(root - 9, 12)
        val shapes = listOfNotNull(
            E_SHAPES[type]?.let { it to eFret },
            A_SHAPES[type]?.let { it to aFret },
        ).sortedBy { it.second }
        for ((shape, fret) in shapes) voicings += fromShape(shape, fret)
        return Chord(root, type, voicings.distinct())
    }

    val ALL: List<Chord> by lazy {
        (0 until 12).flatMap { root -> ChordType.entries.map { build(root, it) } }
    }

    fun get(root: Int, type: ChordType): Chord = ALL.first { it.root == root && it.type == type }
}

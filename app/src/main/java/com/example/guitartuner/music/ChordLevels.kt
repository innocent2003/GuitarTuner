package com.example.guitartuner.music

/** A chord taught in "Learn chords": name, what it is (for checks) and how to hold it. */
data class LearnChord(val name: String, val root: Int, val quality: ChordQuality?, val fingering: Fingering) {
    /** Pitch classes that must sound ([quality] null = power chord: root + fifth). */
    val pitchClasses: Set<Int>
        get() = quality?.pitchClasses(root) ?: setOf(root, Math.floorMod(root + 7, 12))
}

/**
 * A lesson. Lessons come in groups of two plus a test of both; a group opens when the test
 * before it reaches one star.
 */
data class ChordLevel(
    val id: String,
    /** "01", "02"… or null for a test. */
    val number: String?,
    val title: String,
    val subtitle: String,
    val chords: List<LearnChord>,
    val group: Int,
) {
    val isTest: Boolean get() = number == null
}

object ChordLevels {

    /** Best-score thresholds for 1..5 stars. */
    val STAR_SCORES = listOf(5, 10, 15, 20, 30)

    fun stars(score: Int): Int = STAR_SCORES.count { score >= it }

    private fun c(name: String, root: Int, q: ChordQuality?, frets: String, fingers: String) =
        LearnChord(name, root, q, Fingering.parse(frets, fingers))

    private val C = c("C", 0, ChordQuality.MAJOR, "x32010", "032010")
    private val A = c("A", 9, ChordQuality.MAJOR, "x02220", "001230")
    private val G = c("G", 7, ChordQuality.MAJOR, "320003", "210003")
    private val E = c("E", 4, ChordQuality.MAJOR, "022100", "023100")
    private val D = c("D", 2, ChordQuality.MAJOR, "xx0232", "000132")
    private val AM = c("Am", 9, ChordQuality.MINOR, "x02210", "002310")
    private val DM = c("Dm", 2, ChordQuality.MINOR, "xx0231", "000231")
    private val EM = c("Em", 4, ChordQuality.MINOR, "022000", "023000")
    private val E5 = c("E5", 4, null, "022xxx", "012000")
    private val A5 = c("A5", 9, null, "x022xx", "001200")
    private val B5 = c("B5", 11, null, "x244xx", "013400")
    private val G5 = c("G5", 7, null, "355xxx", "134000")
    private val C5 = c("C5", 0, null, "x355xx", "013400")
    private val D5 = c("D5", 2, null, "xx023x", "000130")
    private val A7 = c("A7", 9, ChordQuality.DOM7, "x02020", "002030")
    private val D7 = c("D7", 2, ChordQuality.DOM7, "xx0212", "000213")
    private val E7 = c("E7", 4, ChordQuality.DOM7, "020100", "020100")
    private val G7 = c("G7", 7, ChordQuality.DOM7, "320001", "320001")
    private val C7 = c("C7", 0, ChordQuality.DOM7, "x32310", "032410")
    private val B7 = c("B7", 11, ChordQuality.DOM7, "x21202", "021304")

    val GUITAR: List<ChordLevel> = listOf(
        ChordLevel("g01", "01", "C, A, G, E, D", "Open major chords", listOf(C, A, G, E, D), 0),
        ChordLevel("g02", "02", "Am, Dm, Em", "Open minor chords", listOf(AM, DM, EM), 0),
        ChordLevel("g12", null, "Levels 1-2", "All chords so far", listOf(C, A, G, E, D, AM, DM, EM), 0),
        ChordLevel("g03", "03", "E5, A5, B5", "Power chords I", listOf(E5, A5, B5), 1),
        ChordLevel("g04", "04", "G5, C5, D5", "Power chords II", listOf(G5, C5, D5), 1),
        ChordLevel("g34", null, "Levels 3-4", "All chords so far", listOf(E5, A5, B5, G5, C5, D5), 1),
        ChordLevel("g05", "05", "A7, D7, E7", "Seventh chords I", listOf(A7, D7, E7), 2),
        ChordLevel("g06", "06", "G7, C7, B7", "Seventh chords II", listOf(G7, C7, B7), 2),
        ChordLevel("g56", null, "Levels 5-6", "All chords so far", listOf(A7, D7, E7, G7, C7, B7), 2),
    )
}

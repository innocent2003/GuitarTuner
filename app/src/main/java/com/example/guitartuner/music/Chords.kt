package com.example.guitartuner.music

/** Fretted instruments with chord diagrams. [tuning] lists the strings as drawn, left to right. */
enum class Instrument(
    val tuning: List<Int>,
    /** res/raw sample prefix, e.g. guitar_e2.ogg. */
    val soundPrefix: String,
    /** Strings may be left unplayed (guitar), or every string sounds (ukulele). */
    val canMute: Boolean,
    /** The lowest sounding note must be the root (not for the re-entrant ukulele). */
    val rootInBass: Boolean,
) {
    GUITAR(listOf(40, 45, 50, 55, 59, 64), "guitar", canMute = true, rootInBass = true),
    UKULELE(listOf(67, 60, 64, 69), "ukulele", canMute = false, rootInBass = false);

    val stringLabels: List<String> get() = tuning.map { Notes.label(it) }
}

/** Chord quality: name shown in the type row, chord-name suffix and intervals above the root. */
enum class ChordQuality(val label: String, val suffix: String, val intervals: List<Int>) {
    MAJOR("major", "", listOf(0, 4, 7)),
    MINOR("minor", "m", listOf(0, 3, 7)),
    DIM("dim", "dim", listOf(0, 3, 6)),
    DIM7("dim7", "dim7", listOf(0, 3, 6, 9)),
    AUG("aug", "aug", listOf(0, 4, 8)),
    SUS2("sus2", "sus2", listOf(0, 2, 7)),
    SUS4("sus4", "sus4", listOf(0, 5, 7)),
    DOM7("7", "7", listOf(0, 4, 7, 10)),
    MAJ7("maj7", "maj7", listOf(0, 4, 7, 11)),
    MIN7("m7", "m7", listOf(0, 3, 7, 10)),
    HALF_DIM("m7b5", "m7♭5", listOf(0, 3, 6, 10)),
    SIX("6", "6", listOf(0, 4, 7, 9)),
    MIN6("m6", "m6", listOf(0, 3, 7, 9)),
    ADD9("add9", "add9", listOf(0, 4, 7, 2)),
    NINE("9", "9", listOf(0, 4, 7, 10, 2));

    fun pitchClasses(root: Int): Set<Int> = intervals.map { Math.floorMod(root + it, 12) }.toSet()
}

/**
 * How to play a chord: [frets] per string (-1 = not played, 0 = open), [fingers] per string
 * (0 = none, 1 = index .. 4 = little finger) and an optional [barre] (index finger across
 * strings [Barre.from]..[Barre.to]).
 */
data class Fingering(val frets: List<Int>, val fingers: List<Int>, val barre: Barre? = null) {

    data class Barre(val fret: Int, val from: Int, val to: Int)

    /** First fret drawn on the diagram: 1, or the lowest fretted fret when the shape is higher up. */
    val baseFret: Int
        get() {
            val fretted = frets.filter { it > 0 }
            return if (fretted.isEmpty() || fretted.max() <= 4) 1 else fretted.min()
        }

    fun midiNotes(instrument: Instrument): List<Int> =
        frets.mapIndexedNotNull { i, f -> if (f < 0) null else instrument.tuning[i] + f }

    companion object {
        /** From strings like "x32010" (frets) and "032010" (fingers); one character per string. */
        fun parse(frets: String, fingers: String): Fingering {
            val f = frets.map { if (it == 'x') -1 else it.digitToInt() }
            val g = fingers.map { if (it == 'x' || it == '-') 0 else it.digitToInt() }
            return Fingering(f, g, ChordVoicer.findBarre(f, g))
        }
    }
}

/**
 * Finds playable fingerings for any chord on any [Instrument]: every combination of frets in a
 * four-fret window that contains all chord tones, can be held with four fingers (index-finger
 * barre allowed) and, on the guitar, has the root in the bass. The best few, at different
 * positions on the neck, are returned (easiest first).
 */
object ChordVoicer {

    private val cache = HashMap<Triple<Instrument, Int, ChordQuality>, List<Fingering>>()

    fun voicings(instrument: Instrument, root: Int, quality: ChordQuality, max: Int = 4): List<Fingering> =
        synchronized(cache) {
            cache.getOrPut(Triple(instrument, Math.floorMod(root, 12), quality)) {
                compute(instrument, Math.floorMod(root, 12), quality, max)
            }
        }

    private class Candidate(val frets: IntArray, val fingers: IntArray, val barre: Fingering.Barre?, val score: Double)

    private fun compute(inst: Instrument, root: Int, q: ChordQuality, max: Int): List<Fingering> {
        val pcs = q.pitchClasses(root)
        val fifth = Math.floorMod(root + 7, 12)
        // With 4+ tones the fifth may be left out (it adds little), never the others.
        val required = if (pcs.size >= 4 && fifth in pcs) pcs - fifth else pcs
        val n = inst.tuning.size
        val found = HashMap<String, Candidate>()

        for (base in 0..11) {
            val window = if (base == 0) 0..4 else base..base + 3
            val options = Array(n) { s ->
                val o = ArrayList<Int>()
                if (inst.canMute) o += -1
                for (f in window) if (Math.floorMod(inst.tuning[s] + f, 12) in pcs) o += f
                o
            }
            val frets = IntArray(n)
            fun rec(s: Int) {
                if (s == n) {
                    evaluate(inst, frets, root, required, base)?.let { c ->
                        val key = c.frets.joinToString(",")
                        if ((found[key]?.score ?: Double.NEGATIVE_INFINITY) < c.score) found[key] = c
                    }
                    return
                }
                for (f in options[s]) { frets[s] = f; rec(s + 1) }
            }
            rec(0)
        }

        // Best first, then keep shapes that sit at clearly different places on the neck.
        val chosen = ArrayList<Candidate>()
        STANDARD[Triple(inst, root, q)]?.let { shape ->
            val f = shape.map { if (it == 'x') -1 else it.digitToInt() }.toIntArray()
            val base = f.filter { it > 0 }.minOrNull()?.takeIf { f.max() > 4 } ?: 0
            evaluate(inst, f, root, required, base)?.let { chosen += it }
        }
        for (c in found.values.sortedByDescending { it.score }) {
            val pos = position(c.frets)
            if (chosen.none { kotlin.math.abs(position(it.frets) - pos) < 2 }) chosen += c
            if (chosen.size == max) break
        }
        return chosen.map { Fingering(it.frets.toList(), it.fingers.toList(), it.barre) }
    }

    /**
     * The usual first shape where the search prefers an unusual open voicing (the classic
     * barre chords on the guitar). Frets as in "x24442".
     */
    private val STANDARD: Map<Triple<Instrument, Int, ChordQuality>, String> = mapOf(
        Triple(Instrument.GUITAR, 11, ChordQuality.MAJOR) to "x24442",
        Triple(Instrument.GUITAR, 11, ChordQuality.MINOR) to "x24432",
        Triple(Instrument.GUITAR, 1, ChordQuality.MAJOR) to "x46664",
        Triple(Instrument.GUITAR, 1, ChordQuality.MINOR) to "x46654",
        Triple(Instrument.GUITAR, 3, ChordQuality.MAJOR) to "x68886",
        Triple(Instrument.GUITAR, 3, ChordQuality.MINOR) to "x68876",
        Triple(Instrument.GUITAR, 6, ChordQuality.MAJOR) to "244322",
        Triple(Instrument.GUITAR, 8, ChordQuality.MAJOR) to "466544",
        Triple(Instrument.GUITAR, 8, ChordQuality.MINOR) to "466444",
        Triple(Instrument.GUITAR, 10, ChordQuality.MAJOR) to "x13331",
        Triple(Instrument.GUITAR, 10, ChordQuality.MINOR) to "x13321",
    )

    private fun position(frets: IntArray): Int = frets.filter { it > 0 }.minOrNull() ?: 0

    private fun evaluate(inst: Instrument, frets: IntArray, root: Int, required: Set<Int>, base: Int): Candidate? {
        val n = frets.size
        val played = frets.indices.filter { frets[it] >= 0 }
        if (played.size < minOf(n, 4)) return null
        // Unplayed strings only at the bass side (at most 2) or a single one at the treble side.
        val firstPlayed = played.first()
        val lastPlayed = played.last()
        if (played.size != lastPlayed - firstPlayed + 1) return null
        if (firstPlayed > 2 || n - 1 - lastPlayed > 1) return null
        val pcs = played.map { Math.floorMod(inst.tuning[it] + frets[it], 12) }.toSet()
        if (!pcs.containsAll(required)) return null
        if (inst.rootInBass) {
            val bass = played.minBy { inst.tuning[it] + frets[it] }
            if (Math.floorMod(inst.tuning[bass] + frets[bass], 12) != root) return null
        }
        val fretted = played.filter { frets[it] > 0 }
        if (base > 0 && fretted.size != played.size) return null // no open strings high up
        if (fretted.isNotEmpty() && fretted.maxOf { frets[it] } - fretted.minOf { frets[it] } > 3) return null
        if (base > 0 && fretted.none { frets[it] == base }) return null // each shape once, at its own base

        val fingers = IntArray(n)
        val barre = (assignFingers(frets, fingers) ?: return null).barre

        val opens = played.count { frets[it] == 0 }
        val used = fingers.toSet().count { it > 0 }
        var score = played.size * 4.0 - used * 1.5 - base * 0.9 + opens * 0.5
        val span = if (fretted.isEmpty()) 0 else fretted.maxOf { frets[it] } - fretted.minOf { frets[it] }
        // Open position is easiest, unless the hand has to stretch over four frets.
        if (base == 0 && span <= 2) score += 4
        score -= span * 0.5
        // The 4th fret in open position is an awkward reach.
        if (base == 0) score -= 3.0 * fretted.count { frets[it] == 4 }
        if (barre != null) score -= 2
        // Root on the lowest string sounds fullest on the guitar.
        if (inst.rootInBass && firstPlayed == 0) score += 1
        return Candidate(frets.copyOf(), fingers, barre, score)
    }

    /** Result of finger assignment: playable, with or without an index-finger barre. */
    private class Hand(val barre: Fingering.Barre?)

    /**
     * Fills [fingers] for [frets] (lowest frets get the lowest fingers). More than four fretted
     * notes need the index finger as a barre across the lowest fret. Null = not playable.
     */
    private fun assignFingers(frets: IntArray, fingers: IntArray): Hand? {
        val fretted = frets.indices.filter { frets[it] > 0 }
        if (fretted.isEmpty()) return Hand(null)
        var barre: Fingering.Barre? = null
        var rest = fretted
        if (fretted.size > 4) {
            val low = fretted.minOf { frets[it] }
            val atLow = fretted.filter { frets[it] == low }
            val from = atLow.first()
            val to = fretted.last()
            // Every string under the barre must be fretted at or above it.
            if (atLow.size < 2 || !(from..to).all { frets[it] >= low }) return null
            barre = Fingering.Barre(low, from, to)
            atLow.forEach { fingers[it] = 1 }
            rest = fretted - atLow.toSet()
        }
        val firstFinger = if (barre != null) 2 else 1
        val order = rest.sortedWith(compareBy({ frets[it] }, { it }))
        if (order.size > 5 - firstFinger) return null
        order.forEachIndexed { i, s -> fingers[s] = firstFinger + i }
        return Hand(barre)
    }

    /** Barre implied by a hand-written fingering: one finger on 2+ strings at the same fret. */
    internal fun findBarre(frets: List<Int>, fingers: List<Int>): Fingering.Barre? {
        for (finger in 1..4) {
            val strings = fingers.indices.filter { fingers[it] == finger && frets[it] > 0 }
            if (strings.size >= 2 && strings.map { frets[it] }.distinct().size == 1) {
                return Fingering.Barre(frets[strings.first()], strings.first(), strings.last())
            }
        }
        return null
    }
}

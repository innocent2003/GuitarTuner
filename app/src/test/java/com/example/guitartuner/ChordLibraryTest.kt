package com.example.guitartuner

import com.example.guitartuner.music.ChordLibrary
import com.example.guitartuner.music.ChordType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChordLibraryTest {

    @Test
    fun everyChordHasVoicings() {
        assertEquals(12 * ChordType.entries.size, ChordLibrary.ALL.size)
        ChordLibrary.ALL.forEach { assertTrue(it.name, it.voicings.isNotEmpty()) }
    }

    @Test
    fun voicingsPlayOnlyChordTonesAndAllOfThem() {
        for (chord in ChordLibrary.ALL) {
            val expected = chord.type.intervals.map { (chord.root + it) % 12 }.toSet()
            for (v in chord.voicings) {
                val notes = v.midiNotes()
                val pcs = notes.map { it % 12 }.toSet()
                val shape = v.frets.joinToString(",")
                assertTrue("${chord.name} [$shape] has non-chord tones", expected.containsAll(pcs))
                // The fifth may be omitted; root and the rest must be present.
                val required = expected - ((chord.root + 7) % 12)
                assertTrue("${chord.name} [$shape] misses tones", pcs.containsAll(required))
                assertEquals("${chord.name} [$shape] bass is not the root", chord.root, notes.first() % 12)
                assertTrue("${chord.name} [$shape] too few strings", notes.size >= 4)
                assertTrue("${chord.name} [$shape] too high", v.highestFret <= 15)
            }
        }
    }
}

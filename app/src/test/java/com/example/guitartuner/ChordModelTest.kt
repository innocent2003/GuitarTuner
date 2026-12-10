package com.example.guitartuner

import com.example.guitartuner.music.ChordLevels
import com.example.guitartuner.music.ChordQuality
import com.example.guitartuner.music.ChordVoicer
import com.example.guitartuner.music.Instrument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChordModelTest {

    private fun shape(frets: List<Int>) = frets.joinToString("") { if (it < 0) "x" else it.toString() }

    @Test fun everyChordHasVoicingsWithTheRightNotes() {
        for (inst in Instrument.entries) for (q in ChordQuality.entries) for (root in 0..11) {
            val voicings = ChordVoicer.voicings(inst, root, q)
            assertTrue("$inst $root $q", voicings.isNotEmpty())
            val pcs = q.pitchClasses(root)
            for (v in voicings) {
                val notes = v.midiNotes(inst)
                val sounding = notes.map { Math.floorMod(it, 12) }.toSet()
                assertTrue("$inst $root $q ${v.frets}: wrong note", pcs.containsAll(sounding))
                assertTrue("$inst $root $q ${v.frets}: missing tone", sounding.size >= pcs.size - 1)
                if (inst.rootInBass) assertEquals("$inst $root $q bass", root, Math.floorMod(notes.min(), 12))
                assertTrue("fingers", v.fingers.all { it in 0..4 })
                v.frets.indices.forEach { assertEquals("finger on fretted strings only", v.frets[it] > 0, v.fingers[it] > 0) }
            }
        }
    }

    @Test fun commonShapesComeFirst() {
        val g = Instrument.GUITAR
        assertEquals("x32010", shape(ChordVoicer.voicings(g, 0, ChordQuality.MAJOR)[0].frets))
        assertEquals("320003", shape(ChordVoicer.voicings(g, 7, ChordQuality.MAJOR)[0].frets))
        assertEquals("133211", shape(ChordVoicer.voicings(g, 5, ChordQuality.MAJOR)[0].frets))
        assertEquals("x24432", shape(ChordVoicer.voicings(g, 11, ChordQuality.MINOR)[0].frets))
        assertEquals("xx0231", shape(ChordVoicer.voicings(g, 2, ChordQuality.MINOR)[0].frets))
        val u = Instrument.UKULELE
        assertEquals("0003", shape(ChordVoicer.voicings(u, 0, ChordQuality.MAJOR)[0].frets))
        assertEquals("0232", shape(ChordVoicer.voicings(u, 7, ChordQuality.MAJOR)[0].frets))
        assertEquals("2010", shape(ChordVoicer.voicings(u, 5, ChordQuality.MAJOR)[0].frets))
        assertEquals("2000", shape(ChordVoicer.voicings(u, 9, ChordQuality.MINOR)[0].frets))
    }

    @Test fun lessonChordsSoundRight() {
        for (level in ChordLevels.GUITAR) for (c in level.chords) {
            val notes = c.fingering.midiNotes(Instrument.GUITAR)
            val sounding = notes.map { Math.floorMod(it, 12) }.toSet()
            // Four-note chords may leave out the fifth (e.g. C7 x32310).
            val fifth = Math.floorMod(c.root + 7, 12)
            val required = if (c.pitchClasses.size >= 4) c.pitchClasses - fifth else c.pitchClasses
            assertTrue(c.name, c.pitchClasses.containsAll(sounding) && sounding.containsAll(required))
            assertEquals("${c.name} bass", c.root, Math.floorMod(notes.min(), 12))
        }
        assertEquals(0, ChordLevels.stars(4))
        assertEquals(1, ChordLevels.stars(5))
        assertEquals(5, ChordLevels.stars(31))
    }
}

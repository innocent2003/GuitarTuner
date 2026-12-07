package com.example.guitartuner

import com.example.guitartuner.music.Notes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class NotesNamingTest {
    @After fun reset() {
        Notes.naming = Notes.Naming.ENGLISH; Notes.useFlats = false
        Notes.centsOffset = 0.0; Notes.temperament = DoubleArray(12); Notes.a4 = 440.0
    }

    @Test fun names() {
        assertEquals("C♯4", Notes.display(61))
        Notes.useFlats = true
        assertEquals("D♭4", Notes.display(61))
        assertEquals("B♭3", Notes.display(58))
        Notes.naming = Notes.Naming.GERMAN
        assertEquals("B3", Notes.display(58))
        assertEquals("H3", Notes.display(59))
        Notes.naming = Notes.Naming.SOLFEGE
        assertEquals("Re♭4", Notes.display(61))
        assertEquals("Mi2", Notes.display(40))
        Notes.useFlats = false
        Notes.naming = Notes.Naming.GERMAN
        assertEquals("A♯3", Notes.display(58))
        assertEquals("H3", Notes.display(59))
    }

    @Test fun offsetsAndTemperament() {
        assertEquals(440.0, Notes.midiToFreq(69), 1e-9)
        Notes.centsOffset = 10.0
        assertEquals(10.0, Notes.cents(Notes.midiToFreq(69), 440.0), 1e-9)
        assertEquals(69, Notes.nearestMidi(Notes.midiToFreq(69)))
        Notes.centsOffset = 0.0
        Notes.temperament = DoubleArray(12).also { it[0] = 15.64 }
        assertEquals(15.64, Notes.cents(Notes.midiToFreq(60), 440.0 * Math.pow(2.0, -9 / 12.0)), 1e-9)
        assertEquals(60, Notes.nearestMidi(Notes.midiToFreq(60)))
    }
}

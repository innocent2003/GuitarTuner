package com.example.guitartuner

import com.example.guitartuner.audio.PitchDetector
import com.example.guitartuner.music.Notes

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
class PitchDetectorTest {
    fun tone(f: Double, n: Int = 4096, sr: Int = 44100) = FloatArray(n) { i ->
        val t = i.toDouble() / sr
        (0.5 * sin(2*PI*f*t) + 0.3*sin(4*PI*f*t) + 0.15*sin(6*PI*f*t)).toFloat()
    }
    @Test fun detectsGuitarStrings() {
        val d = PitchDetector(44100, 4096)
        for (s in Notes.STANDARD) {
            val f = s.frequency
            val got = d.detect(tone(f)).toDouble()
            val c = Notes.cents(got, f)
            assertTrue(abs(c) < 3)
            assertEquals(s, Notes.nearestString(got))
        }
        val off = d.detect(tone(112.0)).toDouble()
        assertEquals(31.2, Notes.cents(off, 110.0), 2.0)
    }
    @Test fun notes() {
        assertEquals("A", Notes.name(69)); assertEquals(4, Notes.octave(69))
        assertEquals(82.41, Notes.STANDARD[0].frequency, 0.01)
        assertEquals(57, Notes.nearestMidi(220.0))
    }
}

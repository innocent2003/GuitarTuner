package com.example.guitartuner

import com.example.guitartuner.music.Notes
import com.example.guitartuner.music.TuningRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TuningRepositoryTest {

    private val json = File("src/main/assets/tunings.json").takeIf { it.exists() }
        ?: File("app/src/main/assets/tunings.json")

    @Test
    fun parsesNoteNames() {
        assertEquals(40, Notes.parse("E2"))
        assertEquals(46, Notes.parse("A#2"))
        assertEquals(46, Notes.parse("Bb2"))
        assertEquals(21, Notes.parse("A0"))
        assertNull(Notes.parse("H2"))
    }

    @Test
    fun parsesEveryTuningInTheAsset() {
        val tunings = TuningRepository.parse(json.readText())
        assertEquals(258, tunings.size)

        val standard = tunings.first()
        assertEquals("Standard Tuning", standard.name)
        assertEquals("Guitar 6-string", standard.instrumentLabel)
        assertEquals(listOf("E2", "A2", "D3", "G3", "B3", "E4"), standard.strings.map { it.label })
        assertEquals("guitar", standard.soundPrefix)

        val dropD = tunings.first { it.name == "Drop D (basic)" }
        assertEquals(listOf(38, 45, 50, 55, 59, 64), dropD.strings.map { it.midi })
        assertEquals("Single-Dropped", dropD.subCategory)

        tunings.forEach { t ->
            assertTrue(t.name, t.strings.isNotEmpty() && t.strings.size <= 12)
            assertTrue(t.name, t.instrumentLabel.isNotBlank())
        }
    }
}

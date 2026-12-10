package com.example.guitartuner

import com.example.guitartuner.audio.ClickSounds
import org.junit.Test
import org.junit.Assert.assertTrue

class ClickSoundsTest {
    @Test fun kitsAreNonEmptyAndNotClipped() {
        for (i in 1 until ClickSounds.NAMES.size) {
            val (a, n) = ClickSounds.kit(i)
            assertTrue(a.isNotEmpty() && n.isNotEmpty())
            assertTrue("kit $i accent too quiet", a.maxOf { kotlin.math.abs(it.toInt()) } > 3000)
        }
        assertTrue(ClickSounds.endBeep().size > 1000)
    }
}

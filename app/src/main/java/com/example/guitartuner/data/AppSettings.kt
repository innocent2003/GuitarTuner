package com.example.guitartuner.data

import android.content.Context
import androidx.core.content.edit
import com.example.guitartuner.music.Notes

/** User preferences, stored in SharedPreferences. */
class AppSettings(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Reference pitch A4 in Hz (calibration), 430..450. */
    var a4: Float
        get() = prefs.getFloat(KEY_A4, Notes.DEFAULT_A4.toFloat())
        set(value) {
            prefs.edit { putFloat(KEY_A4, value) }
            Notes.a4 = value.toDouble()
        }

    /** Within ± this many cents a string counts as "in tune". */
    var tolerance: Int
        get() = prefs.getInt(KEY_TOLERANCE, 5)
        set(value) = prefs.edit { putInt(KEY_TOLERANCE, value) }

    var keepScreenOn: Boolean
        get() = prefs.getBoolean(KEY_SCREEN_ON, true)
        set(value) = prefs.edit { putBoolean(KEY_SCREEN_ON, value) }

    /** Id of the selected tuning (from tunings.json); missing = the first tuning. */
    var tuningId: Int
        get() = prefs.getInt(KEY_TUNING, Int.MIN_VALUE)
        set(value) = prefs.edit { putInt(KEY_TUNING, value) }

    var metronomeBpm: Int
        get() = prefs.getInt(KEY_BPM, 100)
        set(value) = prefs.edit { putInt(KEY_BPM, value) }

    var metronomeBeats: Int
        get() = prefs.getInt(KEY_BEATS, 4)
        set(value) = prefs.edit { putInt(KEY_BEATS, value) }

    /** Metronome beat levels (0 silent, 1 normal, 2 accent), e.g. "2,1,1,1"; empty = default. */
    var metronomeLevels: IntArray
        get() = prefs.getString(KEY_LEVELS, null)?.split(',')?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.isNotEmpty() }?.toIntArray()
            ?: IntArray(metronomeBeats) { if (it == 0) 2 else 1 }
        set(value) = prefs.edit { putString(KEY_LEVELS, value.joinToString(",")) }

    /** Note value of the time signature (4 = quarter, 8 = eighth). */
    var metronomeNoteValue: Int
        get() = prefs.getInt(KEY_NOTE_VALUE, 4)
        set(value) = prefs.edit { putInt(KEY_NOTE_VALUE, value) }

    /** Index into the metronome sound list (0 = Classic). */
    var metronomeSound: Int
        get() = prefs.getInt(KEY_SOUND, 0)
        set(value) = prefs.edit { putInt(KEY_SOUND, value) }

    var metronomeMuted: Boolean
        get() = prefs.getBoolean(KEY_MUTED, false)
        set(value) = prefs.edit { putBoolean(KEY_MUTED, value) }

    /** Instrument shown in the chord library ("GUITAR" / "UKULELE"). */
    var chordInstrument: String
        get() = prefs.getString(KEY_CHORD_INSTRUMENT, null) ?: "GUITAR"
        set(value) = prefs.edit { putString(KEY_CHORD_INSTRUMENT, value) }

    /** Best "Learn chords" score of the level with this id (0 = never played). */
    fun bestScore(levelId: String): Int = prefs.getInt("chord_best_$levelId", 0)

    fun setBestScore(levelId: String, score: Int) = prefs.edit { putInt("chord_best_$levelId", score) }

    /** Apply stored values to global state (call once at startup). */
    fun apply() {
        Notes.a4 = a4.toDouble()
    }

    companion object {
        private const val KEY_A4 = "a4"
        private const val KEY_TOLERANCE = "tolerance"
        private const val KEY_SCREEN_ON = "keep_screen_on"
        private const val KEY_TUNING = "tuning_id"
        private const val KEY_BPM = "metronome_bpm"
        private const val KEY_BEATS = "metronome_beats"
        private const val KEY_LEVELS = "metronome_levels"
        private const val KEY_NOTE_VALUE = "metronome_note_value"
        private const val KEY_SOUND = "metronome_sound"
        private const val KEY_MUTED = "metronome_muted"
        private const val KEY_CHORD_INSTRUMENT = "chord_instrument"

        val A4_RANGE = 430f..450f
        val TOLERANCES = listOf(2, 3, 5, 10)
    }
}

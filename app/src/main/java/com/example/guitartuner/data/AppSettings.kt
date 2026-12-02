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

        val A4_RANGE = 430f..450f
        val TOLERANCES = listOf(2, 3, 5, 10)
    }
}

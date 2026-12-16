package com.example.guitartuner.data

import android.content.Context
import androidx.core.content.edit
import com.example.guitartuner.music.Notes
import com.example.guitartuner.music.Temperaments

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

    /** Offset in cents added to every target pitch, -50..50. */
    var centsOffset: Float
        get() = prefs.getFloat(KEY_CENTS, 0f)
        set(value) {
            prefs.edit { putFloat(KEY_CENTS, value) }
            Notes.centsOffset = value.toDouble()
        }

    /** Id of the temperament (assets/temperaments.json); "1" = equal tempered. */
    var temperamentId: String
        get() = prefs.getString(KEY_TEMPERAMENT, null) ?: Temperaments.EQUAL.id
        set(value) = prefs.edit { putString(KEY_TEMPERAMENT, value) }

    /** Transpose the tuning by this many semitones, -2..2 (e.g. -1 = half step down). */
    var transpose: Int
        get() = prefs.getInt(KEY_TRANSPOSE, 0)
        set(value) = prefs.edit { putInt(KEY_TRANSPOSE, value) }

    // ---- Tuner options ----

    /** Draw the instrument headstock (off: just the string buttons). */
    var showHeadstock: Boolean
        get() = prefs.getBoolean(KEY_HEADSTOCK, true)
        set(value) = prefs.edit { putBoolean(KEY_HEADSTOCK, value) }

    /** Warn when a string is tuned far too high (it may snap). */
    var breakWarning: Boolean
        get() = prefs.getBoolean(KEY_BREAK_WARNING, true)
        set(value) = prefs.edit { putBoolean(KEY_BREAK_WARNING, value) }

    /** Show text hints on the tuner ("play a string", "tune up"...). */
    var textHints: Boolean
        get() = prefs.getBoolean(KEY_TEXT_HINTS, true)
        set(value) = prefs.edit { putBoolean(KEY_TEXT_HINTS, value) }

    /** Needle response: 0 = slow (steady, default), 1 = medium, 2 = fast. */
    var response: Int
        get() = prefs.getInt(KEY_RESPONSE, 0)
        set(value) = prefs.edit { putInt(KEY_RESPONSE, value) }

    /** Meter range option, index into [METER_RANGES]. */
    var meterRange: Int
        get() = prefs.getInt(KEY_METER_RANGE, 0)
        set(value) = prefs.edit { putInt(KEY_METER_RANGE, value) }

    /** Reference tone of the tuner's string buttons: true = recorded instrument, false = synthesized. */
    var realStringSound: Boolean
        get() = prefs.getBoolean(KEY_STRING_SOUND, true)
        set(value) = prefs.edit { putBoolean(KEY_STRING_SOUND, value) }

    // ---- App options ----

    var noteNaming: Notes.Naming
        get() = runCatching { Notes.Naming.valueOf(prefs.getString(KEY_NAMING, null)!!) }.getOrDefault(Notes.Naming.ENGLISH)
        set(value) {
            prefs.edit { putString(KEY_NAMING, value.name) }
            Notes.naming = value
        }

    /** Write black keys as flats (D♭) instead of sharps (C♯). */
    var useFlats: Boolean
        get() = prefs.getBoolean(KEY_FLATS, false)
        set(value) {
            prefs.edit { putBoolean(KEY_FLATS, value) }
            Notes.useFlats = value
        }

    var fullscreenOnStart: Boolean
        get() = prefs.getBoolean(KEY_FULLSCREEN_START, false)
        set(value) = prefs.edit { putBoolean(KEY_FULLSCREEN_START, value) }

    /** Only accept pitches in the instrument's range (filters noise and overtones). */
    var frequencyFilter: Boolean
        get() = prefs.getBoolean(KEY_FREQ_FILTER, true)
        set(value) = prefs.edit { putBoolean(KEY_FREQ_FILTER, value) }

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

    /**
     * The first-launch instrument picker has been shown on this install. Kept as a marker
     * file in noBackupFilesDir, not in the preferences: Android's Auto Backup restores the
     * preferences after a reinstall, and the picker must show again on every new install
     * (and after "Clear data").
     */
    var onboardingDone: Boolean
        get() = onboardingMarker.exists()
        set(value) {
            if (value) runCatching { onboardingMarker.createNewFile() } else onboardingMarker.delete()
        }

    private val onboardingMarker = java.io.File(context.applicationContext.noBackupFilesDir, "onboarding_done")

    /** Apply stored values to global state (call once at startup). */
    fun apply(context: Context) {
        Notes.a4 = a4.toDouble()
        Notes.centsOffset = centsOffset.toDouble()
        Notes.naming = noteNaming
        Notes.useFlats = useFlats
        applyTemperament(context)
    }

    fun applyTemperament(context: Context) {
        Notes.temperament = Temperaments.byId(context, temperamentId).shifts
    }

    /** True if pitch settings differ from the defaults (A4 440, 0 cents, equal, no transpose). */
    val hasCustomPitch: Boolean
        get() = a4 != Notes.DEFAULT_A4.toFloat() || centsOffset != 0f ||
            temperamentId != Temperaments.EQUAL.id || transpose != 0

    fun resetPitch(context: Context) {
        a4 = Notes.DEFAULT_A4.toFloat()
        centsOffset = 0f
        temperamentId = Temperaments.EQUAL.id
        transpose = 0
        applyTemperament(context)
    }

    companion object {
        private const val KEY_A4 = "a4"
        private const val KEY_TOLERANCE = "tolerance"
        private const val KEY_SCREEN_ON = "keep_screen_on"
        private const val KEY_TUNING = "tuning_id"
        private const val KEY_BPM = "metronome_bpm"
        private const val KEY_BEATS = "metronome_beats"
        private const val KEY_CENTS = "cents_offset"
        private const val KEY_TEMPERAMENT = "temperament"
        private const val KEY_TRANSPOSE = "transpose"
        private const val KEY_HEADSTOCK = "show_headstock"
        private const val KEY_BREAK_WARNING = "break_warning"
        private const val KEY_TEXT_HINTS = "text_hints"
        private const val KEY_RESPONSE = "response"
        private const val KEY_METER_RANGE = "meter_range"
        private const val KEY_STRING_SOUND = "real_string_sound"
        private const val KEY_NAMING = "note_naming"
        private const val KEY_FLATS = "use_flats"
        private const val KEY_FULLSCREEN_START = "fullscreen_on_start"
        private const val KEY_FREQ_FILTER = "frequency_filter"
        private const val KEY_LEVELS = "metronome_levels"
        private const val KEY_NOTE_VALUE = "metronome_note_value"
        private const val KEY_SOUND = "metronome_sound"
        private const val KEY_MUTED = "metronome_muted"
        private const val KEY_CHORD_INSTRUMENT = "chord_instrument"

        val A4_RANGE = 410f..470f
        val CENTS_RANGE = -50f..50f

        /** Meter half-range in cents: (tuner, chromatic). */
        val METER_RANGES = listOf(50 to 50, 25 to 25, 10 to 10)

        /** Smoothing weight of each new pitch reading, per [response]. */
        val RESPONSE_WEIGHTS = listOf(0.3, 0.5, 0.8)
        val TOLERANCES = listOf(2, 3, 5, 10)
    }
}

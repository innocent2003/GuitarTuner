package com.example.guitartuner.audio

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.guitartuner.music.Notes
import java.util.concurrent.Executors

/**
 * Recorded instrument samples in res/raw, named `<instrument>_<note><octave>.ogg` with `h`
 * for a sharp, e.g. `guitar_e2.ogg`, `guitar_ah2.ogg` (A#2), `ukulele_g4.ogg`.
 * Metronome clicks: `sound_up.ogg` (first beat of the bar) and `sound_down.ogg`.
 *
 * Samples are decoded once and cached. They are re-pitched to follow the A4 calibration.
 */
class SampleBank(context: Context) {

    private val app = context.applicationContext
    private val cache = HashMap<String, ShortArray>()
    private val missing = HashSet<String>()
    private val loader = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /** Resource name for [midi] on [instrument], e.g. (guitar, 46) -> "guitar_ah2". */
    fun resourceName(instrument: String, midi: Int): String {
        val name = Notes.name(midi) // "A#"
        val note = name[0].lowercaseChar() + if (name.length > 1) "h" else ""
        return "${instrument}_$note${Notes.octave(midi)}"
    }

    /** The sample for [midi], or null if this instrument has no recording of that note. */
    fun note(instrument: String, midi: Int): ShortArray? {
        // Recordings are at A4 = 440 Hz; shift them when the tuner is calibrated differently.
        val ratio = Notes.a4 / Notes.DEFAULT_A4
        return get(resourceName(instrument, midi), ratio)
    }

    fun guitar(midi: Int): ShortArray? = note(INSTRUMENT_GUITAR, midi)

    fun metronomeAccent(): ShortArray? = get("sound_up", 1.0)

    fun metronomeBeat(): ShortArray? = get("sound_down", 1.0)

    /** Decode these notes in the background so the first tap plays instantly. */
    fun preload(instrument: String, midis: List<Int>) {
        loader.execute { midis.forEach { note(instrument, it) } }
    }

    /** Decodes [midis] for [instrument] in the background, then runs [onReady] on the main thread. */
    fun load(instrument: String, midis: List<Int>, onReady: () -> Unit) {
        loader.execute {
            midis.forEach { note(instrument, it) }
            main.post { onReady() }
        }
    }

    fun preloadMetronome(onReady: () -> Unit) {
        loader.execute {
            metronomeAccent()
            metronomeBeat()
            onReady()
        }
    }

    @SuppressLint("DiscouragedApi") // names are built from note names at runtime
    private fun get(name: String, ratio: Double): ShortArray? {
        val key = "$name@$ratio"
        synchronized(this) {
            cache[key]?.let { return it }
            if (name in missing) return null
        }
        val id = app.resources.getIdentifier(name, "raw", app.packageName)
        if (id == 0) {
            synchronized(this) { missing += name }
            return null
        }
        val pcm = try {
            SampleDecoder.decode(app, id, pitchRatio = ratio)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot decode $name", e)
            synchronized(this) { missing += name }
            return null
        }
        synchronized(this) {
            // Calibration changed: drop samples decoded for the old A4.
            cache.keys.removeAll { it.startsWith("$name@") }
            cache[key] = pcm
        }
        return pcm
    }

    companion object {
        private const val TAG = "SampleBank"
        const val INSTRUMENT_GUITAR = "guitar"
    }
}

/** Plays [instrument]'s recording of [midi] (e.g. "ukulele"), or a synthesized pluck. Returns ms. */
fun TonePlayer.playInstrumentNote(bank: SampleBank, instrument: String, midi: Int): Long =
    bank.note(instrument, midi)?.let { playPcm(it) } ?: playPluck(Notes.midiToFreq(midi))

/** Plays the guitar recording of [midi], or a synthesized pluck if there is none. Returns ms. */
fun TonePlayer.playGuitarNote(bank: SampleBank, midi: Int): Long =
    playInstrumentNote(bank, SampleBank.INSTRUMENT_GUITAR, midi)

/** Strums [midis] with guitar recordings (synthesized if any note is missing). Returns ms. */
fun TonePlayer.playGuitarChord(bank: SampleBank, midis: List<Int>): Long =
    playInstrumentChord(bank, SampleBank.INSTRUMENT_GUITAR, midis)

/** Strums [midis] (low string first) with [instrument]'s recordings, or synthesized. Returns ms. */
fun TonePlayer.playInstrumentChord(bank: SampleBank, instrument: String, midis: List<Int>): Long {
    val samples = midis.map { bank.note(instrument, it) }
    return if (samples.all { it != null }) {
        playChordPcm(samples.filterNotNull())
    } else {
        playChord(midis.map { Notes.midiToFreq(it) })
    }
}

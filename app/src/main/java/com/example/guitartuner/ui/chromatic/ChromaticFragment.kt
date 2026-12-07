package com.example.guitartuner.ui.chromatic

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import com.example.guitartuner.R
import com.example.guitartuner.audio.TonePlayer
import com.example.guitartuner.audio.playGuitarNote
import com.example.guitartuner.data.AppSettings
import com.example.guitartuner.music.Notes
import com.example.guitartuner.ui.MicFragment
import com.example.guitartuner.ui.settings.formatHz
import com.example.guitartuner.ui.settings.showCalibrationDialog
import com.example.guitartuner.ui.widget.TunerMeterView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale
import kotlin.math.abs

/**
 * Chromatic tuner: the big note follows whatever is being played (nearest note, C0..B8) and the
 * meter shows how far the pitch is from it. The arrows pick a note for the play button; the
 * bottom pill shows and changes the A4 calibration.
 */
class ChromaticFragment : MicFragment(R.layout.fragment_chromatic) {

    private enum class SoundType { SINE, GUITAR }

    private lateinit var meter: TunerMeterView
    private lateinit var noteText: TextView
    private lateinit var freqText: TextView
    private lateinit var prevNote: TextView
    private lateinit var nextNote: TextView
    private lateinit var playButton: ImageButton
    private lateinit var calibrationPill: MaterialButton
    private lateinit var soundTypeText: TextView

    private val tonePlayer = TonePlayer()
    private var soundType = SoundType.SINE
    private var targetMidi = 69 // A4
    private var smoothedHz = -1.0

    /** Weight of each new reading in the smoothed pitch (setting "Response"). */
    private var smoothing = 0.3
    private var silentFrames = 0

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        meter = view.findViewById(R.id.meter)
        noteText = view.findViewById(R.id.note_text)
        freqText = view.findViewById(R.id.freq_text)
        prevNote = view.findViewById(R.id.prev_note)
        nextNote = view.findViewById(R.id.next_note)
        playButton = view.findViewById(R.id.play_button)
        calibrationPill = view.findViewById(R.id.calibration_pill)
        soundTypeText = view.findViewById(R.id.sound_type_text)

        targetMidi = savedInstanceState?.getInt(KEY_TARGET, 69) ?: 69
        meter.detailed = true
        meter.tolerance = settings.tolerance.toFloat()

        view.findViewById<View>(R.id.prev_button).setOnClickListener { setTarget(wrap(targetMidi - 1)) }
        view.findViewById<View>(R.id.next_button).setOnClickListener { setTarget(wrap(targetMidi + 1)) }
        prevNote.setOnClickListener { setTarget(wrap(targetMidi - 1)) }
        nextNote.setOnClickListener { setTarget(wrap(targetMidi + 1)) }
        playButton.setOnClickListener { togglePlay() }
        // Tap: tuning fork (A4 reference tone) on/off. Long press: A4 calibration.
        calibrationPill.setOnClickListener { toggleFork() }
        calibrationPill.setOnLongClickListener {
            showCalibrationDialog(settings) {
                updateCalibrationLabel()
                setTarget(targetMidi) // frequencies follow the new A4
                if (forkPlaying) startFork()
            }
            true
        }
        view.findViewById<View>(R.id.sound_card).setOnClickListener { chooseSoundType() }

        updateSoundTypeLabel()
        setTarget(targetMidi)
        updateCalibrationLabel()
    }

    /** "A4" at standard pitch, otherwise e.g. "A4 = 442 Hz". */
    private fun updateCalibrationLabel() {
        val a4 = settings.a4
        calibrationPill.text = if (a4 == 440f) "A4" else getString(R.string.a4_value, formatHz(a4))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_TARGET, targetMidi)
    }

    override fun onResume() {
        super.onResume()
        // Options may have changed in the settings meanwhile.
        meter.range = AppSettings.METER_RANGES[settings.meterRange.coerceIn(AppSettings.METER_RANGES.indices)].second.toFloat()
        meter.tolerance = settings.tolerance.toFloat()
        smoothing = AppSettings.RESPONSE_WEIGHTS[settings.response.coerceIn(AppSettings.RESPONSE_WEIGHTS.indices)]
        setTarget(targetMidi) // note names / pitch settings
        updateCalibrationLabel()
    }

    override fun onPause() {
        super.onPause()
        stopTone()
    }

    override fun onMicDenied() {
        calibrationPill.text = getString(R.string.mic_permission_denied)
    }

    private fun setTarget(midi: Int) {
        targetMidi = midi.coerceIn(MIN_MIDI, MAX_MIDI)
        noteText.text = Notes.display(targetMidi)
        freqText.text = String.format(Locale.getDefault(), "%.1f Hz", Notes.midiToFreq(targetMidi))
        prevNote.text = Notes.display(wrap(targetMidi - 1))
        nextNote.text = Notes.display(wrap(targetMidi + 1))
        meter.centerLabel = Notes.display(targetMidi)
        if (tonePlayer.isPlaying && !forkPlaying) startTone() // follow the new note
    }

    /** The note range is a loop: after B8 comes C0, before C0 comes B8. */
    private fun wrap(midi: Int): Int = MIN_MIDI + Math.floorMod(midi - MIN_MIDI, MAX_MIDI - MIN_MIDI + 1)

    private fun togglePlay() {
        // ▶ stops whatever is sounding (its own note or the A4 fork), otherwise plays the note.
        if (tonePlayer.isPlaying) stopTone() else startTone()
    }

    /** True while the tuning-fork pill plays A4; the pill is then shown filled white. */
    private var forkPlaying = false

    private fun toggleFork() {
        if (forkPlaying) stopTone() else startFork()
    }

    private fun startFork() {
        playButton.setImageResource(R.drawable.ic_stop) // ▶ shows that a sound is playing
        meter.setCents(null)
        tonePlayer.playSineLoop(Notes.a4)
        setForkPlaying(true)
    }

    private fun setForkPlaying(on: Boolean) {
        forkPlaying = on
        if (!::calibrationPill.isInitialized) return
        val fg = if (on) 0xFF0E0F12.toInt() else Color.WHITE
        calibrationPill.backgroundTintList = ColorStateList.valueOf(if (on) Color.WHITE else Color.TRANSPARENT)
        calibrationPill.setTextColor(fg)
        calibrationPill.iconTint = ColorStateList.valueOf(fg)
    }

    private fun startTone() {
        setForkPlaying(false)
        val f = Notes.midiToFreq(targetMidi)
        playButton.setImageResource(R.drawable.ic_stop)
        meter.setCents(null)
        if (soundType == SoundType.SINE) {
            tonePlayer.playSineLoop(f)
        } else {
            // A recorded note ends by itself; restore the play icon afterwards.
            val durationMs = tonePlayer.playGuitarNote(samples, targetMidi)
            playButton.postDelayed({ if (!tonePlayer.isPlaying) playButton.setImageResource(R.drawable.ic_play) },
                durationMs + 100)
        }
    }

    private fun stopTone() {
        tonePlayer.stop()
        setForkPlaying(false)
        if (::playButton.isInitialized) playButton.setImageResource(R.drawable.ic_play)
    }

    private fun chooseSoundType() {
        val items = arrayOf(getString(R.string.sound_sine), getString(R.string.sound_guitar))
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.generated_sound)
            .setSingleChoiceItems(items, soundType.ordinal) { d, which ->
                soundType = SoundType.entries[which]
                updateSoundTypeLabel()
                if (tonePlayer.isPlaying && !forkPlaying) startTone()
                d.dismiss()
            }
            .show()
    }

    private fun updateSoundTypeLabel() {
        soundTypeText.text = getString(
            R.string.generated_sound_value,
            getString(if (soundType == SoundType.SINE) R.string.sound_sine else R.string.sound_guitar),
        )
    }

    override fun onPitch(hz: Float) {
        // While our own tone is playing the microphone would just hear it.
        if (tonePlayer.isPlaying) return
        if (hz < 25f || hz > 4500f) {
            if (++silentFrames == 8) {
                smoothedHz = -1.0
                meter.setCents(null) // keep the last note shown
            }
            return
        }
        silentFrames = 0
        smoothedHz = if (smoothedHz < 0 || abs(Notes.cents(hz.toDouble(), smoothedHz)) > 50) {
            hz.toDouble()
        } else {
            smoothedHz * (1 - smoothing) + hz * smoothing
        }
        // Follow the played note, as a chromatic tuner does.
        val heard = Notes.nearestMidi(smoothedHz).coerceIn(MIN_MIDI, MAX_MIDI)
        if (heard != targetMidi) setTarget(heard)
        val cents = Notes.cents(smoothedHz, Notes.midiToFreq(targetMidi)).toFloat()
        meter.setCents(cents)
    }

    companion object {
        private const val KEY_TARGET = "target_midi"
        private const val MIN_MIDI = 12  // C0
        private const val MAX_MIDI = 119 // B8
    }
}

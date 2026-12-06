package com.example.guitartuner.ui.chromatic

import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import com.example.guitartuner.R
import com.example.guitartuner.audio.TonePlayer
import com.example.guitartuner.audio.playGuitarNote
import com.example.guitartuner.music.Notes
import com.example.guitartuner.ui.MicFragment
import com.example.guitartuner.ui.widget.TunerMeterView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale
import kotlin.math.abs

/**
 * Chromatic tuner: pick any target note (C0..B8) with the arrows, the meter shows how far the
 * played pitch is from it. The play button sounds the target note; the bottom pill jumps the
 * target to the note currently being heard.
 */
class ChromaticFragment : MicFragment(R.layout.fragment_chromatic) {

    private enum class SoundType { SINE, GUITAR }

    private lateinit var meter: TunerMeterView
    private lateinit var noteText: TextView
    private lateinit var freqText: TextView
    private lateinit var prevNote: TextView
    private lateinit var nextNote: TextView
    private lateinit var playButton: ImageButton
    private lateinit var detectedPill: MaterialButton
    private lateinit var soundTypeText: TextView

    private val tonePlayer = TonePlayer()
    private var soundType = SoundType.SINE
    private var targetMidi = 69 // A4
    private var detectedMidi = -1
    private var smoothedHz = -1.0
    private var silentFrames = 0

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        meter = view.findViewById(R.id.meter)
        noteText = view.findViewById(R.id.note_text)
        freqText = view.findViewById(R.id.freq_text)
        prevNote = view.findViewById(R.id.prev_note)
        nextNote = view.findViewById(R.id.next_note)
        playButton = view.findViewById(R.id.play_button)
        detectedPill = view.findViewById(R.id.detected_pill)
        soundTypeText = view.findViewById(R.id.sound_type_text)

        targetMidi = savedInstanceState?.getInt(KEY_TARGET, 69) ?: 69
        meter.detailed = true
        meter.tolerance = settings.tolerance.toFloat()

        view.findViewById<View>(R.id.prev_button).setOnClickListener { setTarget(targetMidi - 1) }
        view.findViewById<View>(R.id.next_button).setOnClickListener { setTarget(targetMidi + 1) }
        prevNote.setOnClickListener { setTarget(targetMidi - 1) }
        nextNote.setOnClickListener { setTarget(targetMidi + 1) }
        playButton.setOnClickListener { togglePlay() }
        detectedPill.setOnClickListener { if (detectedMidi >= 0) setTarget(detectedMidi) }
        view.findViewById<View>(R.id.sound_card).setOnClickListener { chooseSoundType() }

        updateSoundTypeLabel()
        setTarget(targetMidi)
        showDetected(-1)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_TARGET, targetMidi)
    }

    override fun onPause() {
        super.onPause()
        stopTone()
    }

    override fun onMicDenied() {
        detectedPill.text = getString(R.string.mic_permission_denied)
    }

    private fun setTarget(midi: Int) {
        targetMidi = midi.coerceIn(MIN_MIDI, MAX_MIDI)
        noteText.text = Notes.display(targetMidi)
        freqText.text = String.format(Locale.getDefault(), "%.1f Hz", Notes.midiToFreq(targetMidi))
        prevNote.text = if (targetMidi > MIN_MIDI) Notes.display(targetMidi - 1) else ""
        nextNote.text = if (targetMidi < MAX_MIDI) Notes.display(targetMidi + 1) else ""
        meter.centerLabel = Notes.display(targetMidi)
        if (tonePlayer.isPlaying) startTone() // follow the new note
    }

    private fun togglePlay() {
        if (tonePlayer.isPlaying) stopTone() else startTone()
    }

    private fun startTone() {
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
        if (::playButton.isInitialized) playButton.setImageResource(R.drawable.ic_play)
    }

    private fun chooseSoundType() {
        val items = arrayOf(getString(R.string.sound_sine), getString(R.string.sound_guitar))
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.generated_sound)
            .setSingleChoiceItems(items, soundType.ordinal) { d, which ->
                soundType = SoundType.entries[which]
                updateSoundTypeLabel()
                if (tonePlayer.isPlaying) startTone()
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
                meter.setCents(null)
                showDetected(-1)
            }
            return
        }
        silentFrames = 0
        smoothedHz = if (smoothedHz < 0 || abs(Notes.cents(hz.toDouble(), smoothedHz)) > 50) {
            hz.toDouble()
        } else {
            smoothedHz * 0.7 + hz * 0.3
        }
        val cents = Notes.cents(smoothedHz, Notes.midiToFreq(targetMidi)).toFloat()
        meter.setCents(cents)
        showDetected(Notes.nearestMidi(smoothedHz))
    }

    private fun showDetected(midi: Int) {
        detectedMidi = midi
        detectedPill.text = if (midi >= 0) Notes.display(midi) else "–"
        detectedPill.isEnabled = midi >= 0
    }

    companion object {
        private const val KEY_TARGET = "target_midi"
        private const val MIN_MIDI = 12  // C0
        private const val MAX_MIDI = 119 // B8
    }
}

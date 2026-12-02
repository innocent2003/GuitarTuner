package com.example.guitartuner.ui.tuner

import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.guitartuner.R
import com.example.guitartuner.audio.TonePlayer
import com.example.guitartuner.music.Notes
import com.example.guitartuner.music.Tuning
import com.example.guitartuner.ui.MicFragment
import com.example.guitartuner.ui.widget.HeadstockView
import com.example.guitartuner.ui.widget.TunerMeterView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.Locale
import kotlin.math.abs

/** Guitar tuner: auto-detects the string (or tune one selected string), headstock buttons play reference notes. */
class TunerFragment : MicFragment(R.layout.fragment_tuner) {

    private lateinit var meter: TunerMeterView
    private lateinit var headstock: HeadstockView
    private lateinit var noteText: TextView
    private lateinit var freqText: TextView
    private lateinit var statusText: TextView
    private lateinit var tuningName: TextView
    private lateinit var autoSwitch: MaterialSwitch

    private val tonePlayer = TonePlayer()
    private var tuning: Tuning = Notes.TUNINGS.first()

    /** Manually selected string index (0 = lowest); -1 = auto detect. */
    private var selectedIndex = -1
    private var smoothedHz = -1.0
    private var silentFrames = 0

    /** Ignore the microphone until this time, so we don't "hear" our own reference tone. */
    private var muteMicUntil = 0L

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        meter = view.findViewById(R.id.meter)
        headstock = view.findViewById(R.id.headstock)
        noteText = view.findViewById(R.id.note_text)
        freqText = view.findViewById(R.id.freq_text)
        statusText = view.findViewById(R.id.status_text)
        tuningName = view.findViewById(R.id.tuning_name)
        autoSwitch = view.findViewById(R.id.auto_switch)

        meter.barCount = 19
        meter.tolerance = settings.tolerance.toFloat()
        headstock.onStringClick = { index -> onStringTapped(index) }

        autoSwitch.isChecked = true
        autoSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked) selectedIndex = -1 else if (selectedIndex < 0) selectedIndex = 0
            showIdle()
        }
        view.findViewById<View>(R.id.tuning_card).setOnClickListener { showTuningPicker() }

        applyTuning(Notes.TUNINGS.getOrElse(settings.tuningIndex) { Notes.TUNINGS.first() })
    }

    override fun onPause() {
        super.onPause()
        tonePlayer.stop()
    }

    override fun onMicDenied() {
        statusText.setText(R.string.mic_permission_denied)
    }

    private fun applyTuning(t: Tuning) {
        tuning = t
        settings.tuningIndex = Notes.TUNINGS.indexOf(t)
        tuningName.text = t.name
        headstock.labels = t.strings.map { it.label }
        smoothedHz = -1.0
        showIdle()
    }

    private fun showTuningPicker() {
        val names = Notes.TUNINGS.map { tn ->
            "${tn.name}  (${tn.strings.joinToString(" ") { Notes.name(it.midi) }})"
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.choose_tuning)
            .setSingleChoiceItems(names.toTypedArray(), Notes.TUNINGS.indexOf(tuning)) { dialog, which ->
                applyTuning(Notes.TUNINGS[which])
                dialog.dismiss()
            }
            .show()
    }

    /** Tapping a string selects it (manual mode) and plays its reference tone. */
    private fun onStringTapped(index: Int) {
        selectedIndex = index
        if (autoSwitch.isChecked) autoSwitch.isChecked = false // listener keeps selectedIndex
        val string = tuning.strings[index]
        tonePlayer.playPluck(string.frequency)
        muteMicUntil = SystemClock.elapsedRealtime() + TonePlayer.DURATION_MS
        smoothedHz = -1.0
        meter.setCents(null)
        headstock.highlightState = HeadstockView.State.SELECTED
        headstock.highlighted = index
        noteText.text = string.label
        freqText.text = String.format(Locale.US, "%.2f Hz", string.frequency)
        statusText.text = getString(R.string.playing_reference, string.label)
        statusText.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent))
    }

    override fun onPitch(hz: Float) {
        if (SystemClock.elapsedRealtime() < muteMicUntil) return

        // Ignore silence and values outside the guitar range.
        if (hz < 60f || hz > 1400f) {
            if (++silentFrames == 8) {
                smoothedHz = -1.0
                showIdle()
            }
            return
        }
        silentFrames = 0
        // Smooth, but jump straight to a new note if the pitch moved a lot.
        smoothedHz = if (smoothedHz < 0 || abs(Notes.cents(hz.toDouble(), smoothedHz)) > 50) {
            hz.toDouble()
        } else {
            smoothedHz * 0.7 + hz * 0.3
        }
        val freq = smoothedHz

        val stringIndex = if (selectedIndex >= 0) {
            selectedIndex
        } else {
            tuning.strings.indexOf(Notes.nearestString(freq, tuning.strings))
        }
        val target = tuning.strings[stringIndex]
        val targetHz: Double
        if (selectedIndex < 0 && abs(Notes.cents(freq, target.frequency)) > 100) {
            // Far from every open string: show the nearest chromatic note instead.
            val midi = Notes.nearestMidi(freq)
            targetHz = Notes.midiToFreq(midi)
            noteText.text = Notes.label(midi)
            headstock.highlighted = -1
        } else {
            targetHz = target.frequency
            noteText.text = target.label
            headstock.highlighted = stringIndex
        }

        val cents = Notes.cents(freq, targetHz).toFloat()
        val inTune = abs(cents) <= settings.tolerance
        meter.setCents(cents)
        headstock.highlightState = if (inTune) HeadstockView.State.IN_TUNE else HeadstockView.State.SELECTED
        freqText.text = String.format(Locale.US, "%.1f Hz · %+.0f cent", freq, cents)
        statusText.setText(
            when {
                inTune -> R.string.in_tune
                cents < 0 -> R.string.tune_up
                else -> R.string.tune_down
            }
        )
        statusText.setTextColor(
            ContextCompat.getColor(requireContext(), if (inTune) R.color.in_tune else R.color.white)
        )
    }

    private fun showIdle() {
        meter.setCents(null)
        headstock.highlightState = HeadstockView.State.SELECTED
        headstock.highlighted = selectedIndex
        val selected = tuning.strings.getOrNull(selectedIndex)
        noteText.text = selected?.label ?: "–"
        freqText.text = selected?.let { String.format(Locale.US, "%.2f Hz", it.frequency) } ?: ""
        statusText.setText(R.string.play_a_string)
        statusText.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
    }
}

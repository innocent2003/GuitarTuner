package com.example.guitartuner.ui.tuner

import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.guitartuner.R
import com.example.guitartuner.audio.TonePlayer
import com.example.guitartuner.audio.playInstrumentNote
import com.example.guitartuner.music.Notes
import com.example.guitartuner.music.Tuning
import com.example.guitartuner.music.TuningRepository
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
    private lateinit var tuningSubtitle: TextView
    private lateinit var autoSwitch: MaterialSwitch

    private val tonePlayer = TonePlayer()
    private lateinit var repository: TuningRepository
    private var tuning: Tuning = Notes.TUNINGS.first()

    /** Manually selected string index (0 = lowest); -1 = auto detect. */
    private var selectedIndex = -1
    private var smoothedHz = -1.0
    private var silentFrames = 0

    /** Ignore the microphone until this time, so we don't "hear" our own reference tone. */
    private var muteMicUntil = 0L

    private lateinit var warningText: TextView
    private var tooHighFrames = 0
    private val hideWarning = Runnable { warningText.animate().alpha(0f).withEndAction { warningText.visibility = View.GONE } }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        meter = view.findViewById(R.id.meter)
        headstock = view.findViewById(R.id.headstock)
        noteText = view.findViewById(R.id.note_text)
        freqText = view.findViewById(R.id.freq_text)
        statusText = view.findViewById(R.id.status_text)
        tuningName = view.findViewById(R.id.tuning_name)
        tuningSubtitle = view.findViewById(R.id.tuning_subtitle)
        repository = TuningRepository.get(requireContext())
        autoSwitch = view.findViewById(R.id.auto_switch)

        meter.barCount = 19
        meter.tooHighText = getString(R.string.too_high)
        meter.tooLowText = getString(R.string.too_low)
        warningText = view.findViewById(R.id.warning_text)
        meter.tolerance = settings.tolerance.toFloat()
        headstock.onStringClick = { index -> onStringTapped(index) }

        autoSwitch.isChecked = true
        autoSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked) selectedIndex = -1 else if (selectedIndex < 0) selectedIndex = 0
            showIdle()
        }
        view.findViewById<View>(R.id.tuning_card).setOnClickListener { showTuningPicker() }

        applyTuning(repository.byId(settings.tuningId) ?: repository.default)
    }

    override fun onPause() {
        super.onPause()
        tonePlayer.stop()
    }

    override fun onDestroyView() {
        warningText.removeCallbacks(hideWarning)
        super.onDestroyView()
    }

    /**
     * Over-tightening can snap a string: warn when it stays well above its target pitch.
     * Called for every analyzed frame with the cents relative to the target string.
     */
    private fun checkOverTension(cents: Float) {
        tooHighFrames = if (cents > WARN_CENTS) tooHighFrames + 1 else 0
        if (tooHighFrames == WARN_FRAMES) showWarning()
    }

    private fun showWarning() {
        warningText.removeCallbacks(hideWarning)
        warningText.animate().cancel()
        warningText.alpha = 0f
        warningText.visibility = View.VISIBLE
        warningText.animate().alpha(1f).setDuration(150)
        warningText.postDelayed(hideWarning, WARN_SHOW_MS)
    }

    override fun onMicDenied() {
        statusText.setText(R.string.mic_permission_denied)
    }

    private fun applyTuning(t: Tuning) {
        tuning = t
        settings.tuningId = t.id
        tuningName.text = t.name
        tuningSubtitle.text = t.instrumentLabel
        if (selectedIndex >= t.strings.size) selectedIndex = if (autoSwitch.isChecked) -1 else 0
        headstock.labels = t.strings.map { it.label }
        samples.preload(t.soundPrefix, t.strings.map { it.midi }.distinct())
        smoothedHz = -1.0
        showIdle()
    }

    /** Two steps: choose the instrument, then one of its tunings. */
    private fun showTuningPicker() {
        val instruments = repository.instruments
        val counts = instruments.map { repository.forInstrument(it).size }
        val labels = instruments.mapIndexed { i, name -> "$name  (${counts[i]})" }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.choose_instrument)
            .setSingleChoiceItems(labels.toTypedArray(), instruments.indexOf(tuning.instrumentLabel)) { dialog, which ->
                dialog.dismiss()
                showTuningsOf(instruments[which])
            }
            .show()
    }

    private fun showTuningsOf(instrument: String) {
        val list = repository.forInstrument(instrument)
        val labels = list.map { tn ->
            val group = listOfNotNull(tn.category.takeIf { it.isNotEmpty() && it != tn.name }, tn.subCategory)
                .joinToString(" · ")
            val notes = tn.strings.joinToString(" ") { it.label }
            if (group.isEmpty()) "${tn.name}\n$notes" else "${tn.name}\n$group — $notes"
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(instrument)
            .setSingleChoiceItems(labels.toTypedArray(), list.indexOf(tuning)) { dialog, which ->
                applyTuning(list[which])
                dialog.dismiss()
            }
            .setNegativeButton(R.string.back) { _, _ -> showTuningPicker() }
            .show()
    }

    /** Tapping a string selects it (manual mode) and plays its reference tone. */
    private fun onStringTapped(index: Int) {
        selectedIndex = index
        if (autoSwitch.isChecked) autoSwitch.isChecked = false // listener keeps selectedIndex
        val string = tuning.strings[index]
        val durationMs = tonePlayer.playInstrumentNote(samples, tuning.soundPrefix, string.midi)
        muteMicUntil = SystemClock.elapsedRealtime() + durationMs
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

        // Ignore silence and values far outside the instrument's range.
        val low = (tuning.strings.minOf { it.frequency } * 0.6).coerceAtLeast(25.0)
        val high = tuning.highest.frequency * 3
        if (hz < low || hz > high) {
            tooHighFrames = 0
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
        // Manual mode: compare with the selected string. Auto mode: only a pitch above the
        // highest string is clearly over-tightened (anything lower may just be another string).
        val overCents = if (selectedIndex >= 0) {
            Notes.cents(freq, target.frequency)
        } else {
            Notes.cents(freq, tuning.highest.frequency).takeIf { it < MAX_PLAUSIBLE_CENTS } ?: 0.0
        }
        checkOverTension(overCents.toFloat())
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

    companion object {
        /** Warn when a string is this many cents above its target… */
        private const val WARN_CENTS = 50f

        /** …for this many consecutive frames (about half a second). */
        private const val WARN_FRAMES = 5
        private const val WARN_SHOW_MS = 3500L

        /** Higher than this above the top string is not a string being tightened (e.g. a fretted note). */
        private const val MAX_PLAUSIBLE_CENTS = 400.0
    }
}

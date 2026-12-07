package com.example.guitartuner.ui.tuner

import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.guitartuner.R
import com.example.guitartuner.audio.TonePlayer
import com.example.guitartuner.audio.playInstrumentNote
import com.example.guitartuner.data.AppSettings
import com.example.guitartuner.music.GuitarString
import com.example.guitartuner.music.Notes
import com.example.guitartuner.music.Tuning
import com.example.guitartuner.music.TuningRepository
import com.example.guitartuner.ui.MicFragment
import com.example.guitartuner.ui.widget.HeadstockView
import com.example.guitartuner.ui.widget.TunerMeterView
import com.google.android.material.materialswitch.MaterialSwitch
import kotlin.math.abs

/** Guitar tuner: auto-detects the string (or tune one selected string), headstock buttons play reference notes. */
class TunerFragment : MicFragment(R.layout.fragment_tuner) {

    private lateinit var meter: TunerMeterView
    private lateinit var headstock: HeadstockView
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

    /** Weight of each new reading in the smoothed pitch (setting "Response"). */
    private var smoothing = 0.3
    private var silentFrames = 0

    /** Ignore the microphone until this time, so we don't "hear" our own reference tone. */
    private var muteMicUntil = 0L

    private lateinit var warningText: TextView
    private var tooHighFrames = 0
    private val clearMessage = Runnable {
        showMessage(null)
        showHint(R.string.play_a_string)
    }
    private val hideWarning = Runnable { warningText.animate().alpha(0f).withEndAction { warningText.visibility = View.GONE } }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        meter = view.findViewById(R.id.meter)
        headstock = view.findViewById(R.id.headstock)
        statusText = view.findViewById(R.id.status_text)
        tuningName = view.findViewById(R.id.tuning_name)
        tuningSubtitle = view.findViewById(R.id.tuning_subtitle)
        repository = TuningRepository.get(requireContext())
        autoSwitch = view.findViewById(R.id.auto_switch)

        meter.barCount = 19
        meter.detailed = true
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
        view.findViewById<View>(R.id.tuning_card).setOnClickListener { mainActivity.openScreen(TuningLibraryFragment()) }

        applyTuning(repository.byId(settings.tuningId) ?: repository.default)
    }

    override fun onResume() {
        super.onResume()
        applyOptions()
    }

    /** Tuner options from the settings (they can change while this screen is in the back stack). */
    private fun applyOptions() {
        meter.range = AppSettings.METER_RANGES[settings.meterRange.coerceIn(AppSettings.METER_RANGES.indices)].first.toFloat()
        meter.tolerance = settings.tolerance.toFloat()
        headstock.showHeadstock = settings.showHeadstock
        smoothing = AppSettings.RESPONSE_WEIGHTS[settings.response.coerceIn(AppSettings.RESPONSE_WEIGHTS.indices)]
        showIdle()
    }

    override fun onPause() {
        super.onPause()
        tonePlayer.stop()
    }

    override fun onDestroyView() {
        warningText.removeCallbacks(hideWarning)
        statusText.removeCallbacks(clearMessage)
        super.onDestroyView()
    }

    /**
     * Over-tightening can snap a string: warn when it stays well above its target pitch.
     * Called for every analyzed frame with the cents relative to the target string.
     */
    private fun checkOverTension(cents: Float) {
        if (!settings.breakWarning) return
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
        showMessage(getString(R.string.mic_permission_denied))
    }

    /** A message (microphone denied, reference playing) is shown and takes precedence over hints. */
    private var messageShown = false

    /** One-line message under the meter; null hides it (keeping its space so nothing jumps). */
    private fun showMessage(text: String?) {
        messageShown = text != null
        statusText.text = text.orEmpty()
        statusText.visibility = if (text == null) View.INVISIBLE else View.VISIBLE
    }

    /** Text hint under the meter (setting "Text hints"); hidden when hints are off. */
    private fun showHint(textRes: Int?, colorRes: Int = R.color.text_secondary) {
        if (messageShown) return
        if (textRes == null || !settings.textHints) {
            statusText.visibility = View.INVISIBLE
            return
        }
        statusText.setText(textRes)
        statusText.setTextColor(ContextCompat.getColor(requireContext(), colorRes))
        statusText.visibility = View.VISIBLE
    }

    /** Target note above the meter, its neighbours on the scale; -1 clears them. */
    private fun showTarget(midi: Int) {
        meter.centerLabel = if (midi >= 0) Notes.display(midi) else ""
        meter.leftLabel = if (midi >= 0) Notes.display(midi - 1) else ""
        meter.rightLabel = if (midi >= 0) Notes.display(midi + 1) else ""
    }

    private fun applyTuning(original: Tuning) {
        // Transpose setting: every string moves by the same number of semitones.
        val t = if (settings.transpose == 0) original
            else original.copy(strings = original.strings.map { GuitarString(it.midi + settings.transpose) })
        tuning = t
        settings.tuningId = original.id
        tuningName.text = t.name
        tuningSubtitle.text = t.instrumentLabel
        if (selectedIndex >= t.strings.size) selectedIndex = if (autoSwitch.isChecked) -1 else 0
        headstock.labels = t.strings.map { it.display }
        samples.preload(t.soundPrefix, t.strings.map { it.midi }.distinct())
        smoothedHz = -1.0
        showIdle()
    }

    /** Tapping a string selects it (manual mode) and plays its reference tone. */
    private fun onStringTapped(index: Int) {
        selectedIndex = index
        if (autoSwitch.isChecked) autoSwitch.isChecked = false // listener keeps selectedIndex
        val string = tuning.strings[index]
        val durationMs = if (settings.realStringSound) {
            tonePlayer.playInstrumentNote(samples, tuning.soundPrefix, string.midi)
        } else {
            tonePlayer.playPluck(string.frequency)
        }
        muteMicUntil = SystemClock.elapsedRealtime() + durationMs
        smoothedHz = -1.0
        meter.setCents(null)
        headstock.highlightState = HeadstockView.State.SELECTED
        headstock.highlighted = index
        showTarget(string.midi)
        showMessage(getString(R.string.playing_reference, string.display))
        statusText.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent))
        statusText.postDelayed(clearMessage, durationMs)
    }

    override fun onPitch(hz: Float) {
        if (SystemClock.elapsedRealtime() < muteMicUntil) return

        // Ignore silence and (with the frequency filter) values far outside the instrument's range.
        val filter = settings.frequencyFilter
        val low = if (filter) (tuning.strings.minOf { it.frequency } * 0.6).coerceAtLeast(25.0) else 25.0
        val high = if (filter) tuning.highest.frequency * 3 else 4500.0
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
            smoothedHz * (1 - smoothing) + hz * smoothing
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
            showTarget(midi)
            headstock.highlighted = -1
        } else {
            targetHz = target.frequency
            showTarget(target.midi)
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
        when {
            inTune -> showHint(R.string.in_tune, R.color.in_tune)
            cents < 0 -> showHint(R.string.tune_up, R.color.white)
            else -> showHint(R.string.tune_down, R.color.white)
        }
    }

    private fun showIdle() {
        meter.setCents(null)
        headstock.highlightState = HeadstockView.State.SELECTED
        headstock.highlighted = selectedIndex
        val selected = tuning.strings.getOrNull(selectedIndex)
        showTarget(selected?.midi ?: -1)
        showHint(R.string.play_a_string)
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

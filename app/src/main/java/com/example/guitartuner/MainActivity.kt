package com.example.guitartuner

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.Locale
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var meter: TunerMeterView
    private lateinit var headstock: HeadstockView
    private lateinit var noteText: TextView
    private lateinit var freqText: TextView
    private lateinit var statusText: TextView
    private lateinit var tuningName: TextView
    private lateinit var autoSwitch: MaterialSwitch

    private val recorder = AudioPitchRecorder { hz -> runOnUiThread { onPitch(hz) } }
    private val tonePlayer = TonePlayer()

    private var tuning: Tuning = Notes.TUNINGS.first()

    /** Manually selected string index (0 = lowest); -1 = auto detect. */
    private var selectedIndex = -1
    private var smoothedHz = -1.0
    private var silentFrames = 0

    /** Ignore the microphone until this time, so the app doesn't "hear" its own reference tone. */
    private var muteMicUntil = 0L

    private val requestMic =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startListening() else statusText.setText(R.string.mic_permission_denied)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        meter = findViewById(R.id.meter)
        headstock = findViewById(R.id.headstock)
        noteText = findViewById(R.id.note_text)
        freqText = findViewById(R.id.freq_text)
        statusText = findViewById(R.id.status_text)
        tuningName = findViewById(R.id.tuning_name)
        autoSwitch = findViewById(R.id.auto_switch)

        headstock.onStringClick = { index -> onStringTapped(index) }

        autoSwitch.isChecked = true
        autoSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked) {
                selectedIndex = -1
            } else if (selectedIndex < 0) {
                selectedIndex = 0
            }
            showIdle()
        }

        findViewById<android.view.View>(R.id.tuning_card).setOnClickListener { showTuningPicker() }

        val nav = findViewById<BottomNavigationView>(R.id.bottom_nav)
        nav.selectedItemId = R.id.nav_tuner
        nav.setOnItemSelectedListener { item ->
            if (item.itemId != R.id.nav_tuner) {
                Toast.makeText(this, R.string.coming_soon, Toast.LENGTH_SHORT).show()
            }
            item.itemId == R.id.nav_tuner
        }

        applyTuning(tuning)
    }

    override fun onResume() {
        super.onResume()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startListening()
        } else {
            requestMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    override fun onPause() {
        super.onPause()
        recorder.stop()
        tonePlayer.stop()
    }

    private fun startListening() {
        if (!recorder.start()) statusText.setText(R.string.mic_unavailable)
    }

    private fun applyTuning(t: Tuning) {
        tuning = t
        tuningName.text = t.name
        headstock.labels = t.strings.map { it.label }
        smoothedHz = -1.0
        showIdle()
    }

    private fun showTuningPicker() {
        val names = Notes.TUNINGS.map { tn -> "${tn.name}  (${tn.strings.joinToString(" ") { Notes.name(it.midi) }})" }
        MaterialAlertDialogBuilder(this)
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
        tonePlayer.play(string)
        muteMicUntil = SystemClock.elapsedRealtime() + TonePlayer.DURATION_MS
        smoothedHz = -1.0
        meter.setCents(null)
        headstock.highlightState = HeadstockView.State.SELECTED
        headstock.highlighted = index
        noteText.text = string.label
        freqText.text = String.format(Locale.US, "%.2f Hz", string.frequency)
        statusText.text = getString(R.string.playing_reference, string.label)
        statusText.setTextColor(ContextCompat.getColor(this, R.color.accent))
    }

    private fun onPitch(hz: Float) {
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
            noteText.text = Notes.name(midi) + Notes.octave(midi)
            headstock.highlighted = -1
        } else {
            targetHz = target.frequency
            noteText.text = target.label
            headstock.highlighted = stringIndex
        }

        val cents = Notes.cents(freq, targetHz).toFloat()
        val inTune = abs(cents) <= 5f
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
            ContextCompat.getColor(this, if (inTune) R.color.in_tune else R.color.white)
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
        statusText.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
    }
}

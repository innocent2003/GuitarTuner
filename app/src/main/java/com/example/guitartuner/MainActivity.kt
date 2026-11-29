package com.example.guitartuner

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.Locale
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var gauge: TunerGaugeView
    private lateinit var noteText: TextView
    private lateinit var freqText: TextView
    private lateinit var statusText: TextView
    private lateinit var autoSwitch: MaterialSwitch
    private val stringButtons = mutableListOf<MaterialButton>()

    private val recorder = AudioPitchRecorder { hz -> runOnUiThread { onPitch(hz) } }

    /** Manually selected string; null = auto detect. */
    private var selectedString: GuitarString? = null
    private var smoothedHz = -1.0
    private var silentFrames = 0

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

        gauge = findViewById(R.id.gauge)
        noteText = findViewById(R.id.note_text)
        freqText = findViewById(R.id.freq_text)
        statusText = findViewById(R.id.status_text)
        autoSwitch = findViewById(R.id.auto_switch)

        val ids = listOf(R.id.string_1, R.id.string_2, R.id.string_3, R.id.string_4, R.id.string_5, R.id.string_6)
        ids.forEachIndexed { i, id ->
            val button: MaterialButton = findViewById(id)
            val string = Notes.STANDARD[i]
            button.text = string.label
            button.setOnClickListener {
                selectedString = string
                autoSwitch.isChecked = false
                refreshStringButtons(null)
            }
            stringButtons += button
        }

        autoSwitch.isChecked = true
        autoSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked) selectedString = null
            else if (selectedString == null) selectedString = Notes.STANDARD.first()
            refreshStringButtons(null)
        }
        refreshStringButtons(null)
        showIdle()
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
    }

    private fun startListening() {
        if (recorder.start()) {
            statusText.setText(R.string.play_a_string)
        } else {
            statusText.setText(R.string.mic_unavailable)
        }
    }

    private fun onPitch(hz: Float) {
        // Ignore silence and values outside the guitar range.
        if (hz <= 0f || hz < 60f || hz > 1400f) {
            if (++silentFrames > 8) {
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

        val target = selectedString ?: Notes.nearestString(freq)
        val targetHz: Double
        val noteName: String
        if (selectedString == null && abs(Notes.cents(freq, target.frequency)) > 100) {
            // Far from any open string: show the chromatic note instead.
            val midi = Notes.nearestMidi(freq)
            targetHz = Notes.midiToFreq(midi)
            noteName = Notes.name(midi) + Notes.octave(midi)
            refreshStringButtons(null)
        } else {
            targetHz = target.frequency
            noteName = Notes.name(target.midi) + Notes.octave(target.midi)
            refreshStringButtons(target)
        }

        val cents = Notes.cents(freq, targetHz).toFloat()
        gauge.setCents(cents)
        noteText.text = noteName
        freqText.text = String.format(Locale.US, "%.1f Hz  (%+.0f cents)", freq, cents)
        statusText.setText(
            when {
                abs(cents) <= 5f -> R.string.in_tune
                cents < 0 -> R.string.tune_up
                else -> R.string.tune_down
            }
        )
        statusText.setTextColor(
            if (abs(cents) <= 5f) Color.parseColor("#2ECC71") else Color.parseColor("#DDFFFFFF")
        )
    }

    private fun showIdle() {
        gauge.setCents(null)
        noteText.text = selectedString?.let { Notes.name(it.midi) + Notes.octave(it.midi) } ?: "–"
        freqText.text = selectedString?.let { String.format(Locale.US, "%.2f Hz", it.frequency) } ?: ""
        statusText.setText(R.string.play_a_string)
        statusText.setTextColor(Color.parseColor("#DDFFFFFF"))
        refreshStringButtons(null)
    }

    private fun refreshStringButtons(detected: GuitarString?) {
        val highlight = selectedString ?: detected
        val accent = ContextCompat.getColor(this, R.color.accent)
        stringButtons.forEachIndexed { i, b ->
            val on = Notes.STANDARD[i] == highlight
            b.backgroundTintList = ColorStateList.valueOf(if (on) accent else Color.parseColor("#22FFFFFF"))
            b.setTextColor(if (on) Color.BLACK else Color.WHITE)
        }
    }
}

package com.example.guitartuner.ui.tools

import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.audio.MetronomePlayer
import com.example.guitartuner.ui.MainActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.slider.Slider

/** Metronome: BPM (slider, ±, tap tempo), beats per bar, visual beat indicator. */
class MetronomeFragment : Fragment(R.layout.fragment_metronome) {

    private lateinit var bpmText: TextView
    private lateinit var tempoName: TextView
    private lateinit var slider: Slider
    private lateinit var startButton: MaterialButton
    private lateinit var beatRow: LinearLayout

    private val settings get() = (requireActivity() as MainActivity).settings
    private val player = MetronomePlayer { beat -> view?.post { showBeat(beat) } }
    private val taps = ArrayDeque<Long>()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupSubHeader(view, R.string.tool_metronome)
        bpmText = view.findViewById(R.id.bpm_text)
        tempoName = view.findViewById(R.id.tempo_name)
        slider = view.findViewById(R.id.bpm_slider)
        startButton = view.findViewById(R.id.start_button)
        beatRow = view.findViewById(R.id.beat_row)

        slider.valueFrom = MIN_BPM.toFloat()
        slider.valueTo = MAX_BPM.toFloat()
        slider.stepSize = 1f
        slider.addOnChangeListener { _, value, fromUser -> if (fromUser) setBpm(value.toInt()) }
        view.findViewById<View>(R.id.minus_button).setOnClickListener { setBpm(player.bpm - 1) }
        view.findViewById<View>(R.id.plus_button).setOnClickListener { setBpm(player.bpm + 1) }
        view.findViewById<View>(R.id.tap_button).setOnClickListener { onTap() }
        startButton.setOnClickListener { if (player.isRunning) stop() else start() }

        val beatsGroup = view.findViewById<MaterialButtonToggleGroup>(R.id.beats_group)
        val beatButtons = mapOf(2 to R.id.beats_2, 3 to R.id.beats_3, 4 to R.id.beats_4, 6 to R.id.beats_6)
        beatsGroup.check(beatButtons[settings.metronomeBeats] ?: R.id.beats_4)
        beatsGroup.addOnButtonCheckedListener { _, id, checked ->
            if (checked) setBeats(beatButtons.entries.first { it.value == id }.key)
        }

        setBpm(settings.metronomeBpm)
        setBeats(settings.metronomeBeats)

        // Recorded clicks from res/raw (decoded in the background; synthesized until ready).
        val samples = (requireActivity() as MainActivity).samples
        samples.preloadMetronome { player.setSounds(samples.metronomeAccent(), samples.metronomeBeat()) }
    }

    override fun onPause() {
        super.onPause()
        stop()
    }

    private fun start() {
        player.start()
        startButton.setText(R.string.stop)
        startButton.setIconResource(R.drawable.ic_stop)
    }

    private fun stop() {
        player.stop()
        if (!::startButton.isInitialized) return
        startButton.setText(R.string.start)
        startButton.setIconResource(R.drawable.ic_play)
        showBeat(-1)
    }

    private fun setBpm(value: Int) {
        val bpm = value.coerceIn(MIN_BPM, MAX_BPM)
        player.bpm = bpm
        settings.metronomeBpm = bpm
        bpmText.text = bpm.toString()
        slider.value = bpm.toFloat()
        tempoName.text = tempoName(bpm)
    }

    private fun setBeats(beats: Int) {
        player.beatsPerBar = beats
        settings.metronomeBeats = beats
        beatRow.removeAllViews()
        val size = resources.getDimensionPixelSize(R.dimen.beat_dot)
        repeat(beats) {
            beatRow.addView(View(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginStart = size / 3
                    marginEnd = size / 3
                }
                setBackgroundResource(R.drawable.bg_beat_dot)
            })
        }
        showBeat(-1)
    }

    private fun showBeat(beat: Int) {
        if (!isAdded) return
        for (i in 0 until beatRow.childCount) {
            val dot = beatRow.getChildAt(i)
            val color = when {
                i != beat -> R.color.beat_idle
                i == 0 -> R.color.accent
                else -> R.color.white
            }
            dot.background.mutate().setTint(ContextCompat.getColor(requireContext(), color))
        }
    }

    /** Tap tempo: average of the last few intervals. */
    private fun onTap() {
        val now = SystemClock.elapsedRealtime()
        if (taps.isNotEmpty() && now - taps.last() > 2000) taps.clear()
        taps.addLast(now)
        while (taps.size > 5) taps.removeFirst()
        if (taps.size >= 2) {
            val avg = (taps.last() - taps.first()).toDouble() / (taps.size - 1)
            setBpm((60000 / avg).toInt())
        }
    }

    private fun tempoName(bpm: Int): String = when {
        bpm < 60 -> "Largo"
        bpm < 76 -> "Adagio"
        bpm < 108 -> "Andante"
        bpm < 120 -> "Moderato"
        bpm < 168 -> "Allegro"
        bpm < 200 -> "Presto"
        else -> "Prestissimo"
    }

    companion object {
        private const val MIN_BPM = 30
        private const val MAX_BPM = 250
    }
}

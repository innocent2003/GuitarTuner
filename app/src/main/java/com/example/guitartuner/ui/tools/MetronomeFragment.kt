package com.example.guitartuner.ui.tools

import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.audio.ClickSounds
import com.example.guitartuner.audio.MetronomePlayer
import com.example.guitartuner.ui.MainActivity
import com.example.guitartuner.ui.widget.BeatBoxesView
import com.example.guitartuner.ui.widget.TempoDialView
import com.example.guitartuner.ui.widget.showOptionSheet

/**
 * Metronome: beat boxes (tap to set accent / normal / silent per beat; a normal last beat
 * sounds an end-of-bar beep), tempo dial with
 * previous / next, play, time signature, mute, click sound and a large tap-tempo area.
 */
class MetronomeFragment : Fragment(R.layout.fragment_metronome) {

    private lateinit var dial: TempoDialView
    private lateinit var boxes: BeatBoxesView
    private lateinit var startButton: ImageButton
    private lateinit var muteButton: ImageButton
    private lateinit var signatureText: TextView
    private lateinit var soundText: TextView
    private lateinit var minusButton: View
    private lateinit var plusButton: View

    private val main get() = requireActivity() as MainActivity
    private val settings get() = main.settings
    private var running = false
    private val player = MetronomePlayer { beat -> view?.post { if (running) boxes.current = beat } }
    private val taps = ArrayDeque<Long>()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupSubHeader(view, R.string.tool_metronome)
        dial = view.findViewById(R.id.tempo_dial)
        boxes = view.findViewById(R.id.beat_boxes)
        startButton = view.findViewById(R.id.start_button)
        muteButton = view.findViewById(R.id.mute_button)
        signatureText = view.findViewById(R.id.signature_text)
        soundText = view.findViewById(R.id.sound_text)

        dial.minValue = MIN_BPM
        dial.maxValue = MAX_BPM
        dial.onValueChange = { setBpm(it) }
        minusButton = view.findViewById(R.id.minus_button)
        plusButton = view.findViewById(R.id.plus_button)
        repeatOnHold(minusButton) { setBpm(player.bpm - 1) }
        repeatOnHold(plusButton) { setBpm(player.bpm + 1) }
        startButton.setOnClickListener { if (running) stop() else start() }
        muteButton.setOnClickListener { setMuted(!player.muted) }
        view.findViewById<View>(R.id.signature_card).setOnClickListener { chooseSignature() }
        view.findViewById<View>(R.id.sound_card).setOnClickListener { chooseSound() }
        view.findViewById<View>(R.id.tap_area).setOnClickListener { onTap() }

        boxes.onLevelsChange = { levels ->
            player.levels = levels
            settings.metronomeLevels = levels
        }

        setBpm(settings.metronomeBpm)
        setLevels(settings.metronomeLevels)
        showSignature()
        setMuted(settings.metronomeMuted)
        setSound(settings.metronomeSound)
    }

    override fun onPause() {
        super.onPause()
        stop()
    }

    private fun start() {
        running = true
        boxes.running = true
        player.start()
        startButton.setImageResource(R.drawable.ic_stop)
    }

    private fun stop() {
        running = false
        player.stop()
        if (!::startButton.isInitialized) return
        startButton.setImageResource(R.drawable.ic_play)
        boxes.current = -1
        boxes.running = false
    }

    private fun setBpm(value: Int) {
        val bpm = value.coerceIn(MIN_BPM, MAX_BPM)
        player.bpm = bpm
        settings.metronomeBpm = bpm
        dial.value = bpm
        // Greyed out at the ends of the range.
        for ((button, enabled) in listOf(minusButton to (bpm > MIN_BPM), plusButton to (bpm < MAX_BPM))) {
            button.isEnabled = enabled
            button.alpha = if (enabled) 1f else 0.35f
        }
    }

    private fun setLevels(levels: IntArray) {
        player.levels = levels
        boxes.levels = levels
        settings.metronomeLevels = levels
        settings.metronomeBeats = levels.size
    }

    private fun showSignature() {
        signatureText.text = "${boxes.levels.size}/${settings.metronomeNoteValue}"
    }

    private fun chooseSignature() {
        val labels = SIGNATURES.map { "${it.first}/${it.second}" }
        val current = SIGNATURES.indexOf(boxes.levels.size to settings.metronomeNoteValue)
        showOptionSheet(requireContext(), labels, current) { which ->
            val (beats, note) = SIGNATURES[which]
            settings.metronomeNoteValue = note
            // Keep the accents already set; new beats are normal, the first is accented.
            val old = boxes.levels
            setLevels(IntArray(beats) { i -> old.getOrElse(i) { if (i == 0) 2 else 1 } })
            showSignature()
        }
    }

    private fun setMuted(muted: Boolean) {
        player.muted = muted
        settings.metronomeMuted = muted
        muteButton.setImageResource(if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume)
        muteButton.alpha = if (muted) 0.6f else 1f
    }

    private fun chooseSound() {
        showOptionSheet(requireContext(), ClickSounds.NAMES, settings.metronomeSound) { setSound(it) }
    }

    private fun setSound(index: Int) {
        val i = index.coerceIn(ClickSounds.NAMES.indices)
        settings.metronomeSound = i
        soundText.text = ClickSounds.NAMES[i]
        // The last normal beat of every bar is a beep (end of bar).
        if (i == ClickSounds.RECORDED) { // Stick: recorded clicks from res/raw, decoded in the background.
            val samples = main.samples
            samples.preloadMetronome {
                if (settings.metronomeSound == ClickSounds.RECORDED) {
                    player.setSounds(samples.metronomeAccent(), samples.metronomeBeat(), ClickSounds.endBeep())
                }
            }
        } else {
            val (accent, normal) = ClickSounds.kit(i)
            player.setSounds(accent, normal, ClickSounds.endBeep())
        }
    }

    /** Tap tempo: average of the last few intervals. */
    private fun onTap() {
        val now = SystemClock.elapsedRealtime()
        if (taps.isNotEmpty() && now - taps.last() > 2000) taps.clear()
        taps.addLast(now)
        while (taps.size > 6) taps.removeFirst()
        if (taps.size >= 2) {
            val avg = (taps.last() - taps.first()).toDouble() / (taps.size - 1)
            setBpm((60000 / avg).toInt())
        }
    }

    /** Click = one step; hold = keep stepping, faster after a moment. */
    private fun repeatOnHold(button: View, step: () -> Unit) {
        var held = 0
        val repeater = object : Runnable {
            override fun run() {
                // Disabled at the end of the range: a disabled view gets no ACTION_UP, so stop here.
                if (!button.isEnabled) return
                step()
                held++
                button.postDelayed(this, if (held > 8) 40L else 120L)
            }
        }
        button.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    held = 0
                    step()
                    v.postDelayed(repeater, 400)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    v.removeCallbacks(repeater)
                    if (e.actionMasked == MotionEvent.ACTION_UP) v.performClick()
                }
            }
            true
        }
    }

    companion object {
        private const val MIN_BPM = 20
        private const val MAX_BPM = 300
        private val SIGNATURES = listOf(
            2 to 4, 3 to 4, 4 to 4, 5 to 4, 7 to 4,
            5 to 8, 6 to 8, 7 to 8, 9 to 8, 12 to 8,
        )
    }
}

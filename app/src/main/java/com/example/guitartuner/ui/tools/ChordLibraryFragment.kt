package com.example.guitartuner.ui.tools

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.audio.TonePlayer
import com.example.guitartuner.audio.playInstrumentChord
import com.example.guitartuner.music.ChordQuality
import com.example.guitartuner.music.ChordVoicer
import com.example.guitartuner.music.Fingering
import com.example.guitartuner.music.Instrument
import com.example.guitartuner.ui.MainActivity
import com.example.guitartuner.ui.widget.ChordDiagramView
import com.example.guitartuner.ui.widget.showOptionPopup
import kotlin.math.abs

/**
 * Chord library: pick guitar or ukulele, a root and a chord type; browse up to four shapes
 * (arrows, swipe or the page dots) with finger colours, and hear the chord from the recorded
 * samples in res/raw.
 */
class ChordLibraryFragment : Fragment(R.layout.fragment_chord_library) {

    private lateinit var diagram: ChordDiagramView
    private lateinit var dots: LinearLayout
    private lateinit var prev: ImageButton
    private lateinit var next: ImageButton
    private lateinit var playButton: ImageButton
    private lateinit var playProgress: View
    private lateinit var instrumentChip: TextView
    private lateinit var rootRow: LinearLayout
    private lateinit var typeRow: LinearLayout

    private val main get() = requireActivity() as MainActivity
    private val tonePlayer = TonePlayer()

    private var instrument = Instrument.GUITAR
    private var root = 0
    private var quality = ChordQuality.MAJOR
    private var voicings: List<Fingering> = emptyList()
    private var shape = 0

    @SuppressLint("ClickableViewAccessibility")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        view.findViewById<View>(R.id.header_back).setOnClickListener { parentFragmentManager.popBackStack() }
        diagram = view.findViewById(R.id.diagram)
        dots = view.findViewById(R.id.page_dots)
        prev = view.findViewById(R.id.prev_shape)
        next = view.findViewById(R.id.next_shape)
        playButton = view.findViewById(R.id.play_button)
        playProgress = view.findViewById(R.id.play_progress)
        instrumentChip = view.findViewById(R.id.instrument_chip)
        rootRow = view.findViewById(R.id.root_row)
        typeRow = view.findViewById(R.id.type_row)
        diagram.colored = true

        prev.setOnClickListener { showShape(shape - 1) }
        next.setOnClickListener { showShape(shape + 1) }
        playButton.setOnClickListener { playChord() }
        instrumentChip.setOnClickListener { chooseInstrument() }

        // Swipe the diagram to change shape.
        val swipe = GestureDetector(requireContext(), object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (abs(vx) < abs(vy)) return false
                showShape(if (vx < 0) shape + 1 else shape - 1)
                return true
            }
        })
        diagram.setOnTouchListener { _, e -> swipe.onTouchEvent(e) }

        buildTypes()
        setInstrument(runCatching { Instrument.valueOf(main.settings.chordInstrument) }.getOrDefault(Instrument.GUITAR))
    }

    override fun onPause() {
        super.onPause()
        tonePlayer.stop()
    }

    private fun chooseInstrument() {
        val options = listOf(getString(R.string.instrument_guitar), getString(R.string.instrument_ukulele))
        showOptionPopup(instrumentChip, options, instrument.ordinal) { setInstrument(Instrument.entries[it]) }
    }

    private fun setInstrument(value: Instrument) {
        instrument = value
        main.settings.chordInstrument = value.name
        instrumentChip.setText(if (value == Instrument.GUITAR) R.string.instrument_guitar else R.string.instrument_ukulele)
        diagram.instrument = value
        buildRoots()
        update()
    }

    // ---- Root and type rows ----

    /** Roots as listed for each instrument (pitch class to label). */
    private fun roots(): List<Pair<Int, String>> =
        if (instrument == Instrument.GUITAR) GUITAR_ROOTS else UKULELE_ROOTS

    private fun buildRoots() {
        rootRow.removeAllViews()
        for ((pc, label) in roots()) {
            rootRow.addView(chip(label, 20f, minWidthDp = 64) { root = pc; update() }.apply { tag = pc })
        }
    }

    private fun buildTypes() {
        typeRow.removeAllViews()
        for (q in ChordQuality.entries) {
            typeRow.addView(chip(q.label, 16f, minWidthDp = 72) { quality = q; update() }.apply { tag = q })
        }
    }

    private fun chip(label: String, sizeSp: Float, minWidthDp: Int, onClick: () -> Unit): TextView {
        val d = resources.displayMetrics.density
        return TextView(requireContext()).apply {
            text = label
            textSize = sizeSp
            gravity = android.view.Gravity.CENTER
            minWidth = (minWidthDp * d).toInt()
            setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
            setBackgroundResource(R.drawable.bg_chip_selected)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { marginEnd = (6 * d).toInt() }
            setOnClickListener { onClick() }
        }
    }

    private fun markSelected(row: LinearLayout, selectedTag: Any) {
        val accent = ContextCompat.getColor(requireContext(), R.color.accent)
        val white = ContextCompat.getColor(requireContext(), R.color.white)
        for (i in 0 until row.childCount) {
            val v = row.getChildAt(i) as TextView
            val sel = v.tag == selectedTag
            v.isSelected = sel
            v.setTextColor(if (sel) accent else white)
            v.paint.isFakeBoldText = sel
            v.invalidate()
            if (sel) v.post { (row.parent as HorizontalScrollView).smoothScrollTo((v.left - v.width).coerceAtLeast(0), 0) }
        }
    }

    // ---- Chord ----

    private fun update() {
        markSelected(rootRow, root)
        markSelected(typeRow, quality)
        voicings = ChordVoicer.voicings(instrument, root, quality)
        dots.removeAllViews()
        val d = resources.displayMetrics.density
        repeat(voicings.size) {
            dots.addView(View(requireContext()).apply {
                setBackgroundResource(R.drawable.bg_page_dot)
                layoutParams = LinearLayout.LayoutParams((7 * d).toInt(), (7 * d).toInt()).apply {
                    marginStart = (3 * d).toInt()
                    marginEnd = (3 * d).toInt()
                }
            })
        }
        showShape(0)
    }

    private fun showShape(index: Int) {
        if (voicings.isEmpty()) return
        shape = index.coerceIn(0, voicings.size - 1)
        diagram.fingering = voicings[shape]
        for (i in 0 until dots.childCount) dots.getChildAt(i).isSelected = i == shape
        prev.isEnabled = shape > 0
        prev.alpha = if (prev.isEnabled) 1f else 0.3f
        next.isEnabled = shape < voicings.size - 1
        next.alpha = if (next.isEnabled) 1f else 0.3f
    }

    /** Loads the recorded notes (spinner meanwhile), then strums them. */
    private fun playChord() {
        val f = voicings.getOrNull(shape) ?: return
        val notes = f.midiNotes(instrument)
        val prefix = instrument.soundPrefix
        playButton.setImageDrawable(null)
        playProgress.visibility = View.VISIBLE
        main.samples.load(prefix, notes) {
            if (!isAdded) return@load
            playProgress.visibility = View.GONE
            playButton.setImageResource(R.drawable.ic_volume)
            tonePlayer.playInstrumentChord(main.samples, prefix, notes)
        }
    }

    private companion object {
        val GUITAR_ROOTS = listOf(
            0 to "C", 1 to "C♯", 2 to "D", 3 to "D♯", 4 to "E", 5 to "F",
            6 to "F♯", 7 to "G", 8 to "G♯", 9 to "A", 10 to "A♯", 11 to "B",
        )
        val UKULELE_ROOTS = listOf(
            9 to "A", 8 to "A♭", 11 to "B", 10 to "B♭", 0 to "C", 1 to "C♯",
            2 to "D", 3 to "E♭", 4 to "E", 5 to "F", 6 to "F♯", 7 to "G",
        )
    }
}

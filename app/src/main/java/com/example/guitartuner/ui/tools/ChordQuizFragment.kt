package com.example.guitartuner.ui.tools

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.audio.TonePlayer
import com.example.guitartuner.audio.playGuitarChord
import com.example.guitartuner.music.Chord
import com.example.guitartuner.music.ChordLibrary
import com.example.guitartuner.music.ChordType
import com.example.guitartuner.music.Notes
import com.example.guitartuner.ui.MainActivity
import com.example.guitartuner.ui.widget.ChordDiagramView
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup

/**
 * Learn chords: a diagram is shown, pick its name from four answers.
 * Level "Basic" uses only major/minor chords; "All" uses every chord type.
 */
class ChordQuizFragment : Fragment(R.layout.fragment_chord_quiz) {

    private lateinit var diagram: ChordDiagramView
    private lateinit var scoreText: TextView
    private lateinit var feedback: TextView
    private lateinit var answers: List<MaterialButton>
    private lateinit var nextButton: MaterialButton

    private val tonePlayer = TonePlayer()
    private var basicOnly = true
    private var current: Chord? = null
    private var answered = false
    private var correct = 0
    private var total = 0

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupSubHeader(view, R.string.tool_chord_quiz)
        diagram = view.findViewById(R.id.diagram)
        scoreText = view.findViewById(R.id.score_text)
        feedback = view.findViewById(R.id.feedback_text)
        nextButton = view.findViewById(R.id.next_button)
        answers = listOf(R.id.answer_1, R.id.answer_2, R.id.answer_3, R.id.answer_4).map { view.findViewById<MaterialButton>(it) }

        answers.forEach { b -> b.setOnClickListener { onAnswer(b) } }
        nextButton.setOnClickListener { nextQuestion() }
        view.findViewById<View>(R.id.listen_button).setOnClickListener { playCurrent() }
        view.findViewById<MaterialButtonToggleGroup>(R.id.level_group).apply {
            check(R.id.level_basic)
            addOnButtonCheckedListener { _, id, checked ->
                if (checked) {
                    basicOnly = id == R.id.level_basic
                    nextQuestion()
                }
            }
        }
        updateScore()
        nextQuestion()
    }

    override fun onPause() {
        super.onPause()
        tonePlayer.stop()
    }

    private fun pool(): List<Chord> = ChordLibrary.ALL.filter {
        !basicOnly || it.type == ChordType.MAJOR || it.type == ChordType.MINOR
    }

    private fun nextQuestion() {
        val pool = pool()
        var chord = pool.random()
        while (chord == current && pool.size > 1) chord = pool.random()
        current = chord
        answered = false
        diagram.voicing = chord.voicings.first()
        feedback.text = ""
        nextButton.visibility = View.INVISIBLE

        val options = (pool - chord).shuffled().take(3).plus(chord).shuffled()
        answers.forEachIndexed { i, b ->
            b.text = options[i].name
            b.tag = options[i]
            b.isEnabled = true
            b.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.surface))
        }
    }

    private fun onAnswer(button: MaterialButton) {
        if (answered) return
        answered = true
        total++
        val chord = current ?: return
        val right = button.tag == chord
        if (right) correct++
        val ctx = requireContext()
        answers.forEach { b ->
            val color = when {
                b.tag == chord -> R.color.in_tune
                b == button -> R.color.wrong
                else -> R.color.surface
            }
            b.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, color))
        }
        feedback.text = if (right) getString(R.string.quiz_correct) else getString(R.string.quiz_wrong, chord.name)
        feedback.setTextColor(ContextCompat.getColor(ctx, if (right) R.color.in_tune else R.color.wrong))
        nextButton.visibility = View.VISIBLE
        updateScore()
        playCurrent()
    }

    private fun playCurrent() {
        val voicing = current?.voicings?.first() ?: return
        tonePlayer.playGuitarChord((requireActivity() as MainActivity).samples, voicing.midiNotes())
    }

    private fun updateScore() {
        scoreText.text = getString(R.string.quiz_score, correct, total)
    }
}

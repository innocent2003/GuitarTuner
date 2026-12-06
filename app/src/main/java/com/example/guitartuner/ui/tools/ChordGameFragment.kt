package com.example.guitartuner.ui.tools

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.audio.TonePlayer
import com.example.guitartuner.audio.playGuitarChord
import com.example.guitartuner.music.ChordLevel
import com.example.guitartuner.music.ChordLevels
import com.example.guitartuner.music.Instrument
import com.example.guitartuner.music.LearnChord
import com.example.guitartuner.ui.MainActivity
import com.example.guitartuner.ui.widget.ChordDiagramView
import java.util.Locale

/**
 * One "Learn chords" game:
 * 1. "Remember this chord" for the first two chords of the lesson (tests skip this),
 * 2. GET READY / GO!,
 * 3. timed questions (5 s, 3 lives): which chord is shown? A new chord is introduced after
 *    every two correct answers until the lesson's chords are all in play,
 * 4. when the lives are gone: one more chance for a rewarded ad, or the result screen with
 *    stars and the best score.
 * Chords are heard from the recorded guitar samples in res/raw.
 */
class ChordGameFragment : Fragment(R.layout.fragment_chord_game) {

    private enum class State { MEMORIZE, READY, QUESTION, FEEDBACK, DIALOG, RESULT }

    private val main get() = requireActivity() as MainActivity
    private val handler = Handler(Looper.getMainLooper())
    private val tonePlayer = TonePlayer()

    private lateinit var level: ChordLevel
    private lateinit var views: Views

    private var state = State.MEMORIZE
    private val pool = ArrayList<LearnChord>() // chords already introduced
    private val toIntroduce = ArrayDeque<LearnChord>()
    private var current: LearnChord? = null
    private var score = 0
    private var lives = LIVES
    private var correctSinceNewChord = 0
    private var usedSecondChance = false

    /** Question timer: time left when paused, deadline while running. */
    private var remainingMs = QUESTION_MS
    private var deadline = 0L

    private class Views(root: View) {
        val quizDiagram: ChordDiagramView = root.findViewById(R.id.quiz_diagram)
        val timerTrack: View = root.findViewById(R.id.timer_track)
        val timerFill: View = root.findViewById(R.id.timer_fill)
        val timerText: TextView = root.findViewById(R.id.timer_text)
        val scoreText: TextView = root.findViewById(R.id.score_text)
        val livesRow: LinearLayout = root.findViewById(R.id.lives_row)
        val feedback: TextView = root.findViewById(R.id.feedback_text)
        val question: TextView = root.findViewById(R.id.question_text)
        val answers: LinearLayout = root.findViewById(R.id.answers)
        val memorizeLayer: View = root.findViewById(R.id.memorize_layer)
        val memorizeDiagram: ChordDiagramView = root.findViewById(R.id.memorize_diagram)
        val memorizeName: TextView = root.findViewById(R.id.memorize_name)
        val readyLayer: View = root.findViewById(R.id.ready_layer)
        val readyText: View = root.findViewById(R.id.ready_text)
        val goText: View = root.findViewById(R.id.go_text)
        val dialogLayer: View = root.findViewById(R.id.dialog_layer)
        val dialogTitle: TextView = root.findViewById(R.id.dialog_title)
        val dialogMessage: TextView = root.findViewById(R.id.dialog_message)
        val dialogPrimary: TextView = root.findViewById(R.id.dialog_primary)
        val dialogSecondary: TextView = root.findViewById(R.id.dialog_secondary)
        val resultLayer: View = root.findViewById(R.id.result_layer)
        val resultScore: TextView = root.findViewById(R.id.result_score)
        val highScoreBadge: View = root.findViewById(R.id.high_score_badge)
        val resultStars: LinearLayout = root.findViewById(R.id.result_stars)
        val resultMessage: TextView = root.findViewById(R.id.result_message)
        val nextButton: View = root.findViewById(R.id.next_button)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val id = requireArguments().getString(ARG_LEVEL)
        level = ChordLevels.GUITAR.firstOrNull { it.id == id } ?: ChordLevels.GUITAR.first()
        views = Views(view)

        view.findViewById<View>(R.id.pause_button).setOnClickListener { pause() }
        view.findViewById<View>(R.id.close_button).setOnClickListener { parentFragmentManager.popBackStack() }
        view.findViewById<View>(R.id.give_up_button).setOnClickListener { parentFragmentManager.popBackStack() }
        view.findViewById<View>(R.id.replay_button).setOnClickListener { start() }
        views.nextButton.setOnClickListener { openNextLevel() }

        // Decode the lesson's notes now so the first strum is instant.
        main.samples.preload(Instrument.GUITAR.soundPrefix, level.chords.flatMap { it.fingering.midiNotes(Instrument.GUITAR) }.distinct())
        main.ads.loadRewarded()
        start()
    }

    override fun onPause() {
        super.onPause()
        tonePlayer.stop()
        if (state == State.QUESTION) pause()
    }

    override fun onDestroyView() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroyView()
    }

    // ---- Flow ----

    private fun start() {
        handler.removeCallbacksAndMessages(null)
        pool.clear()
        toIntroduce.clear()
        score = 0
        lives = LIVES
        correctSinceNewChord = 0
        usedSecondChance = false
        updateScore()
        updateLives()
        views.resultLayer.visibility = View.GONE
        views.dialogLayer.visibility = View.GONE
        if (level.isTest) {
            pool += level.chords
            showReady()
        } else {
            toIntroduce += level.chords
            introduce(2) { showReady() }
        }
    }

    /** Shows the next [count] new chords one by one ("Remember this chord"), then [then]. */
    private fun introduce(count: Int, then: () -> Unit) {
        val chord = toIntroduce.removeFirstOrNull()
        if (count == 0 || chord == null) {
            views.memorizeLayer.visibility = View.GONE
            then()
            return
        }
        state = State.MEMORIZE
        pool += chord
        views.memorizeLayer.visibility = View.VISIBLE
        views.memorizeLayer.alpha = 0f
        views.memorizeLayer.animate().alpha(1f).setDuration(200)
        views.memorizeDiagram.fingering = chord.fingering
        views.memorizeName.text = chord.name
        playChord(chord)
        views.memorizeLayer.setOnClickListener { introduce(count - 1, then) }
    }

    private fun showReady() {
        state = State.READY
        views.readyLayer.visibility = View.VISIBLE
        views.readyText.alpha = 0f
        views.goText.alpha = 0f
        views.readyText.animate().alpha(1f).setDuration(400)
        handler.postDelayed({
            views.goText.scaleX = 0.3f
            views.goText.scaleY = 0.3f
            views.goText.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(350)
                .setInterpolator(OvershootInterpolator())
        }, 600)
        handler.postDelayed({
            views.readyLayer.visibility = View.GONE
            nextQuestion()
        }, 1600)
    }

    private fun nextQuestion() {
        val previous = current
        val chord = pool.filter { it != previous || pool.size == 1 }.random()
        current = chord
        val options = (pool.filter { it != chord }.shuffled().take(minOf(2, pool.size - 1)) + chord).shuffled()

        views.quizDiagram.fingering = chord.fingering
        views.quizDiagram.animate().alpha(1f).setDuration(150)
        views.feedback.visibility = View.GONE
        views.question.setText(R.string.which_chord)
        views.question.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
        views.answers.removeAllViews()
        val d = resources.displayMetrics.density
        options.forEachIndexed { i, option ->
            views.answers.addView(TextView(requireContext()).apply {
                text = option.name
                textSize = 26f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = android.view.Gravity.CENTER
                setBackgroundResource(R.drawable.bg_answer)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (i > 0) marginStart = (12 * d).toInt()
                }
                setOnClickListener { answer(this, option) }
            })
        }
        state = State.QUESTION
        remainingMs = QUESTION_MS
        startTimer()
    }

    private fun answer(button: TextView, chosen: LearnChord) {
        if (state != State.QUESTION) return
        stopTimer()
        state = State.FEEDBACK
        val chord = current ?: return
        views.quizDiagram.animate().alpha(0.25f).setDuration(150)
        if (chosen == chord) {
            score++
            correctSinceNewChord++
            updateScore()
            tint(button, GREEN, Color.parseColor("#0B0C0E"))
            views.feedback.text = resources.getStringArray(R.array.praise).random()
            views.feedback.visibility = View.VISIBLE
            views.feedback.scaleX = 0.5f
            views.feedback.scaleY = 0.5f
            views.feedback.animate().scaleX(1f).scaleY(1f).setDuration(250).setInterpolator(OvershootInterpolator())
            playChord(chord)
        } else {
            tint(button, RED, Color.WHITE)
            loseLife(resources.getStringArray(R.array.wrong_messages).random())
        }
        handler.postDelayed({ afterFeedback() }, FEEDBACK_MS)
    }

    private fun onTimeUp() {
        state = State.FEEDBACK
        views.quizDiagram.animate().alpha(0.25f).setDuration(150)
        loseLife(getString(R.string.time_up))
        handler.postDelayed({ afterFeedback() }, FEEDBACK_MS)
    }

    private fun loseLife(message: String) {
        lives--
        updateLives()
        views.question.text = message
        views.question.setTextColor(RED)
    }

    private fun afterFeedback() {
        when {
            lives <= 0 -> gameOver()
            toIntroduce.isNotEmpty() && correctSinceNewChord >= NEW_CHORD_EVERY -> {
                correctSinceNewChord = 0
                introduce(1) { showReady() }
            }
            else -> nextQuestion()
        }
    }

    private fun gameOver() {
        val canRetry = !usedSecondChance
        showDialog(
            getString(R.string.game_over),
            if (canRetry) getString(R.string.watch_ad_hint) else null,
            if (canRetry) getString(R.string.watch_ad) else null,
            getString(R.string.end_game),
            onPrimary = { watchAdForLife() },
            onSecondary = { showResult() },
        )
    }

    private fun watchAdForLife() {
        val shown = main.ads.showRewarded { earned ->
            if (!isAdded) return@showRewarded
            if (earned) {
                usedSecondChance = true
                lives = 1
                updateLives()
                views.dialogLayer.visibility = View.GONE
                nextQuestion()
            }
        }
        if (!shown) {
            Toast.makeText(requireContext(), R.string.ad_not_ready, Toast.LENGTH_SHORT).show()
            main.ads.loadRewarded()
        }
    }

    private fun pause() {
        if (state != State.QUESTION) return
        stopTimer()
        showDialog(
            getString(R.string.paused), null, getString(R.string.resume), getString(R.string.quit),
            onPrimary = {
                views.dialogLayer.visibility = View.GONE
                state = State.QUESTION
                startTimer()
            },
            onSecondary = { parentFragmentManager.popBackStack() },
        )
    }

    private fun showDialog(
        title: String, message: String?, primary: String?, secondary: String,
        onPrimary: () -> Unit, onSecondary: () -> Unit,
    ) {
        state = State.DIALOG
        views.dialogTitle.text = title
        views.dialogMessage.text = message.orEmpty()
        views.dialogMessage.visibility = if (message == null) View.GONE else View.VISIBLE
        views.dialogPrimary.text = primary.orEmpty()
        views.dialogPrimary.visibility = if (primary == null) View.GONE else View.VISIBLE
        views.dialogSecondary.text = secondary
        views.dialogPrimary.setOnClickListener { onPrimary() }
        views.dialogSecondary.setOnClickListener { onSecondary() }
        views.dialogLayer.visibility = View.VISIBLE
    }

    private fun showResult() {
        state = State.RESULT
        views.dialogLayer.visibility = View.GONE
        val best = main.settings.bestScore(level.id)
        val newBest = score > best
        if (newBest) main.settings.setBestScore(level.id, score)
        views.resultScore.text = score.toString()
        views.highScoreBadge.visibility = if (newBest) View.VISIBLE else View.INVISIBLE

        val stars = ChordLevels.stars(score)
        views.resultStars.removeAllViews()
        val d = resources.displayMetrics.density
        ChordLevels.STAR_SCORES.forEachIndexed { i, need ->
            views.resultStars.addView(LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams((52 * d).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
                addView(ImageView(context).apply {
                    setImageResource(if (i < stars) R.drawable.ic_star_filled else R.drawable.ic_star)
                    if (i >= stars) imageTintList = ColorStateList.valueOf(Color.parseColor("#B8BCC4"))
                    layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt())
                })
                addView(TextView(context).apply {
                    text = need.toString()
                    textSize = 16f
                    setTextColor(Color.parseColor("#B8BCC4"))
                })
            })
        }
        views.resultMessage.setText(
            when (stars) {
                0 -> R.string.keep_practicing
                1, 2 -> R.string.well_done
                3, 4 -> R.string.excellent
                else -> R.string.perfect
            }
        )
        val next = nextLevel()
        views.nextButton.isEnabled = next != null
        views.nextButton.alpha = if (next != null) 1f else 0.4f
        views.resultLayer.visibility = View.VISIBLE
        views.resultLayer.alpha = 0f
        views.resultLayer.animate().alpha(1f).setDuration(250)
    }

    /** The lesson after this one, if it is open (scores were just saved). */
    private fun nextLevel(): ChordLevel? {
        val all = ChordLevels.GUITAR
        val next = all.getOrNull(all.indexOf(level) + 1) ?: return null
        return next.takeIf { ChordLevelsFragment.isUnlocked(main.settings, it) }
    }

    private fun openNextLevel() {
        val next = nextLevel() ?: return
        val activity = main
        parentFragmentManager.popBackStack()
        activity.openScreen(newInstance(next.id))
    }

    // ---- Timer ----

    private val tick = object : Runnable {
        override fun run() {
            val left = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0)
            showTime(left)
            if (left == 0L) onTimeUp() else handler.postDelayed(this, 50)
        }
    }

    private fun startTimer() {
        deadline = SystemClock.elapsedRealtime() + remainingMs
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    private fun stopTimer() {
        handler.removeCallbacks(tick)
        remainingMs = (deadline - SystemClock.elapsedRealtime()).coerceIn(0, QUESTION_MS)
    }

    private fun showTime(leftMs: Long) {
        views.timerText.text = String.format(Locale.getDefault(), "%.1fs", leftMs / 1000f)
        val lp = views.timerFill.layoutParams
        lp.width = (views.timerTrack.width * leftMs / QUESTION_MS).toInt()
        views.timerFill.layoutParams = lp
    }

    // ---- UI helpers ----

    private fun updateScore() {
        views.scoreText.text = score.toString()
    }

    /** Three bars; lost lives turn red from the right. */
    private fun updateLives() {
        val row = views.livesRow
        if (row.childCount != LIVES) {
            row.removeAllViews()
            val d = resources.displayMetrics.density
            repeat(LIVES) { i ->
                row.addView(View(requireContext()).apply {
                    setBackgroundResource(R.drawable.bg_life)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        if (i > 0) marginStart = (8 * d).toInt()
                    }
                })
            }
        }
        for (i in 0 until LIVES) {
            row.getChildAt(i).backgroundTintList = ColorStateList.valueOf(if (i < lives) GREEN else RED)
        }
    }

    private fun tint(button: TextView, background: Int, text: Int) {
        button.backgroundTintList = ColorStateList.valueOf(background)
        button.setTextColor(text)
    }

    private fun playChord(chord: LearnChord) {
        tonePlayer.playGuitarChord(main.samples, chord.fingering.midiNotes(Instrument.GUITAR))
    }

    companion object {
        private const val ARG_LEVEL = "level"
        private const val LIVES = 3
        private const val QUESTION_MS = 5000L
        private const val FEEDBACK_MS = 1300L
        private const val NEW_CHORD_EVERY = 2
        private val GREEN = Color.parseColor("#1DE9A0")
        private val RED = Color.parseColor("#F0553A")

        fun newInstance(levelId: String) = ChordGameFragment().apply { arguments = bundleOf(ARG_LEVEL to levelId) }
    }
}

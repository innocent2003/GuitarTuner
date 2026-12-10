package com.example.guitartuner.ui.tools

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.data.AppSettings
import com.example.guitartuner.music.ChordLevel
import com.example.guitartuner.music.ChordLevels
import com.example.guitartuner.ui.MainActivity

/**
 * "Learn chords": lessons with their stars and best score. Lessons come in groups (two lessons
 * and a test); the next group opens once the previous test has a star.
 */
class ChordLevelsFragment : Fragment(R.layout.fragment_chord_levels) {

    private lateinit var list: LinearLayout
    private val main get() = requireActivity() as MainActivity

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupSubHeader(view, R.string.tool_chord_quiz)
        list = view.findViewById(R.id.level_list)
    }

    override fun onResume() {
        super.onResume()
        build() // scores may have changed in a game
    }

    private fun build() {
        list.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())
        for (level in ChordLevels.GUITAR) {
            val row = inflater.inflate(R.layout.item_chord_level, list, false)
            val unlocked = isUnlocked(main.settings, level)
            val best = main.settings.bestScore(level.id)
            val badge = row.findViewById<View>(R.id.badge)
            val badgeText = row.findViewById<TextView>(R.id.badge_text)
            if (level.isTest) {
                badge.setBackgroundResource(R.drawable.bg_level_badge_test)
                badgeText.setText(R.string.test_badge)
                badgeText.setTextColor(0xFF0B0C0E.toInt())
            } else {
                badgeText.text = level.number
            }
            row.findViewById<TextView>(R.id.level_title).text = level.title
            row.findViewById<TextView>(R.id.level_subtitle).text = level.subtitle
            row.findViewById<TextView>(R.id.best_text).text = best.toString()
            val stars = row.findViewById<LinearLayout>(R.id.stars)
            val earned = ChordLevels.stars(best)
            val size = (12 * resources.displayMetrics.density).toInt()
            repeat(ChordLevels.STAR_SCORES.size) { i ->
                stars.addView(ImageView(requireContext()).apply {
                    setImageResource(if (i < earned) R.drawable.ic_star_filled else R.drawable.ic_star)
                    if (i >= earned) setColorFilter(ContextCompat.getColor(requireContext(), R.color.text_secondary))
                    layoutParams = LinearLayout.LayoutParams(size, size).apply { marginStart = size / 6 }
                })
            }
            row.findViewById<View>(R.id.progress_box).visibility = if (unlocked) View.VISIBLE else View.GONE
            row.findViewById<View>(R.id.lock_icon).visibility = if (unlocked) View.GONE else View.VISIBLE
            row.alpha = if (unlocked) 1f else 0.45f
            row.setOnClickListener {
                if (unlocked) {
                    main.openScreen(ChordGameFragment.newInstance(level.id))
                } else {
                    Toast.makeText(requireContext(), R.string.level_locked, Toast.LENGTH_SHORT).show()
                }
            }
            list.addView(row)
        }
    }

    companion object {
        /** Group 0 is always open; group g opens when the test of group g-1 has a star. */
        fun isUnlocked(settings: AppSettings, level: ChordLevel): Boolean {
            if (level.group == 0) return true
            val previousTest = ChordLevels.GUITAR.firstOrNull { it.group == level.group - 1 && it.isTest } ?: return true
            return ChordLevels.stars(settings.bestScore(previousTest.id)) >= 1
        }
    }
}

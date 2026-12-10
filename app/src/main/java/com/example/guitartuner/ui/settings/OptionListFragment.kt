package com.example.guitartuner.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import com.example.guitartuner.R

/**
 * Full-screen single-choice list (temperament, note names, accidentals...). The chosen index
 * is sent back with setFragmentResult([requestKey], [RESULT_INDEX] -> index) and the screen closes.
 */
class OptionListFragment : Fragment(R.layout.fragment_settings_list) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val args = requireArguments()
        val key = args.getString(ARG_KEY).orEmpty()
        val options = args.getStringArrayList(ARG_OPTIONS).orEmpty()
        val selected = args.getInt(ARG_SELECTED)
        view.findViewById<TextView>(R.id.header_title).text = args.getString(ARG_TITLE)
        view.findViewById<View>(R.id.header_back).setOnClickListener { parentFragmentManager.popBackStack() }

        val rows = view.findViewById<LinearLayout>(R.id.rows)
        val inflater = LayoutInflater.from(requireContext())
        val accent = ContextCompat.getColor(requireContext(), R.color.accent)
        options.forEachIndexed { i, label ->
            if (i > 0) rows.addView(divider())
            val row = inflater.inflate(R.layout.item_option_row, rows, false)
            row.findViewById<TextView>(R.id.option_label).apply {
                text = label
                if (i == selected) {
                    setTextColor(accent)
                    paint.isFakeBoldText = true
                }
            }
            row.findViewById<ImageView>(R.id.option_radio)
                .setImageResource(if (i == selected) R.drawable.ic_radio_on else R.drawable.ic_radio_off)
            row.setOnClickListener {
                parentFragmentManager.setFragmentResult(key, bundleOf(RESULT_INDEX to i))
                parentFragmentManager.popBackStack()
            }
            rows.addView(row)
        }
    }

    private fun divider() = View(requireContext()).apply {
        val d = resources.displayMetrics.density
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, d.toInt().coerceAtLeast(1)).apply {
            marginStart = (20 * d).toInt()
            marginEnd = (20 * d).toInt()
        }
        setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.divider))
    }

    companion object {
        const val RESULT_INDEX = "index"
        private const val ARG_KEY = "key"
        private const val ARG_TITLE = "title"
        private const val ARG_OPTIONS = "options"
        private const val ARG_SELECTED = "selected"

        fun newInstance(requestKey: String, title: String, options: List<String>, selected: Int) =
            OptionListFragment().apply {
                arguments = bundleOf(
                    ARG_KEY to requestKey, ARG_TITLE to title,
                    ARG_OPTIONS to ArrayList(options), ARG_SELECTED to selected,
                )
            }
    }
}

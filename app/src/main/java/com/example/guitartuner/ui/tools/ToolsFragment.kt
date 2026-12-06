package com.example.guitartuner.ui.tools

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.ui.MainActivity

/** Tools tab: entry cards for the metronome, chord quiz and chord library. */
class ToolsFragment : Fragment(R.layout.fragment_tools) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val main = requireActivity() as MainActivity
        view.findViewById<View>(R.id.card_metronome).setOnClickListener { main.openScreen(MetronomeFragment()) }
        view.findViewById<View>(R.id.card_chord_quiz).setOnClickListener { main.openScreen(ChordLevelsFragment()) }
        view.findViewById<View>(R.id.card_chord_library).setOnClickListener { main.openScreen(ChordLibraryFragment()) }
    }
}

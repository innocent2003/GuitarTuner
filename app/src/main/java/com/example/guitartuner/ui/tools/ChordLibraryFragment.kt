package com.example.guitartuner.ui.tools

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.audio.TonePlayer
import com.example.guitartuner.audio.playGuitarChord
import com.example.guitartuner.music.ChordLibrary
import com.example.guitartuner.music.ChordType
import com.example.guitartuner.music.Notes
import com.example.guitartuner.ui.MainActivity
import com.example.guitartuner.ui.widget.ChordDiagramView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

/** Chord library: choose a root and a chord type, see every voicing and hear it strummed. */
class ChordLibraryFragment : Fragment(R.layout.fragment_chord_library) {

    private lateinit var title: TextView
    private lateinit var notesText: TextView
    private lateinit var voicingList: LinearLayout

    private val tonePlayer = TonePlayer()
    private var root = 0
    private var type = ChordType.MAJOR

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupSubHeader(view, R.string.tool_chord_library)
        title = view.findViewById(R.id.chord_title)
        notesText = view.findViewById(R.id.chord_notes)
        voicingList = view.findViewById(R.id.voicing_list)

        val roots = view.findViewById<ChipGroup>(R.id.root_group)
        ChordLibrary.ROOT_NAMES.forEachIndexed { i, name ->
            roots.addView(chip(roots, name, i == root) { root = i; refresh() })
        }
        val types = view.findViewById<ChipGroup>(R.id.type_group)
        ChordType.entries.forEach { t ->
            types.addView(chip(types, typeLabel(t), t == type) { type = t; refresh() })
        }
        refresh()
    }

    override fun onPause() {
        super.onPause()
        tonePlayer.stop()
    }

    private fun chip(group: ChipGroup, text: String, checked: Boolean, onSelect: () -> Unit): Chip {
        val chip = LayoutInflater.from(group.context).inflate(R.layout.item_choice_chip, group, false) as Chip
        chip.text = text
        chip.id = View.generateViewId()
        chip.isChecked = checked
        chip.setOnCheckedChangeListener { _, isChecked -> if (isChecked) onSelect() }
        return chip
    }

    private fun typeLabel(t: ChordType) = when (t) {
        ChordType.MAJOR -> getString(R.string.chord_major)
        ChordType.MINOR -> getString(R.string.chord_minor)
        else -> t.suffix
    }

    private fun refresh() {
        val chord = ChordLibrary.get(root, type)
        title.text = chord.name
        notesText.text = type.intervals.sorted().joinToString("  ·  ") { Notes.name(root + it) }

        voicingList.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())
        chord.voicings.forEachIndexed { i, voicing ->
            val item = inflater.inflate(R.layout.item_chord_voicing, voicingList, false) as ViewGroup
            item.findViewById<ChordDiagramView>(R.id.diagram).voicing = voicing
            item.findViewById<TextView>(R.id.voicing_label).text =
                getString(R.string.voicing_n, i + 1, voicing.frets.joinToString(" ") { if (it < 0) "x" else "$it" })
            item.setOnClickListener {
                tonePlayer.playGuitarChord((requireActivity() as MainActivity).samples, voicing.midiNotes())
            }
            voicingList.addView(item)
        }
    }
}

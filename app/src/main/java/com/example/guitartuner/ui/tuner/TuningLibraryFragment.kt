package com.example.guitartuner.ui.tuner

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.music.Tuning
import com.example.guitartuner.music.TuningRepository
import com.example.guitartuner.ui.MainActivity
import com.example.guitartuner.ui.tools.setupSubHeader
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

/**
 * Full-screen tuning picker (opened from the tuning card on the Tuner tab):
 * instrument cards → instrument type chips → category filter → tunings grouped into
 * "Free" and "Premium". Picking a tuning saves it and returns to the tuner.
 */
class TuningLibraryFragment : Fragment(R.layout.fragment_tuning_library) {

    private lateinit var repository: TuningRepository
    private lateinit var instrumentRow: LinearLayout
    private lateinit var typeScroll: View
    private lateinit var typeGroup: ChipGroup
    private lateinit var categoryText: TextView
    private lateinit var sections: LinearLayout

    private val settings get() = (requireActivity() as MainActivity).settings

    private lateinit var current: Tuning
    private var instrument = ""
    private var type = ""
    private var category: String? = null // null = all

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupSubHeader(view, R.string.tuning_library)
        repository = TuningRepository.get(requireContext())
        instrumentRow = view.findViewById(R.id.instrument_row)
        typeScroll = view.findViewById(R.id.type_scroll)
        typeGroup = view.findViewById(R.id.type_group)
        categoryText = view.findViewById(R.id.category_text)
        sections = view.findViewById(R.id.sections)
        view.findViewById<View>(R.id.category_button).setOnClickListener { showCategoryMenu(it) }

        current = repository.byId(settings.tuningId) ?: repository.default
        instrument = current.instrument
        type = current.instrumentType
        buildInstrumentCards()
        selectInstrument(instrument, keepType = true)
    }

    // ---- Instruments ----

    private val instruments: List<String> by lazy { repository.tunings.map { it.instrument }.distinct() }

    private fun buildInstrumentCards() {
        val inflater = LayoutInflater.from(requireContext())
        instrumentRow.removeAllViews()
        for (name in instruments) {
            val card = inflater.inflate(R.layout.item_instrument_card, instrumentRow, false)
            card.findViewById<ImageView>(R.id.icon).setImageResource(iconFor(name))
            card.findViewById<TextView>(R.id.name).text = name
            card.tag = name
            card.setOnClickListener { selectInstrument(name, keepType = false) }
            instrumentRow.addView(card)
        }
    }


    private fun selectInstrument(name: String, keepType: Boolean) {
        instrument = name
        for (i in 0 until instrumentRow.childCount) {
            val card = instrumentRow.getChildAt(i)
            card.isSelected = card.tag == name
            if (card.isSelected) card.post { (instrumentRow.parent as View).scrollTo(maxOf(0, card.left - card.width), 0) }
        }
        val types = repository.tunings.filter { it.instrument == name }.map { it.instrumentType }.distinct()
        if (!keepType || type !in types) type = types.first()
        category = null
        buildTypeChips(types)
        refresh()
    }

    // ---- Types ----

    private fun buildTypeChips(types: List<String>) {
        typeGroup.removeAllViews()
        // Instruments with a single unnamed type (e.g. Violin) need no chips.
        typeScroll.visibility = if (types.size > 1 || types.first().isNotBlank()) View.VISIBLE else View.GONE
        val inflater = LayoutInflater.from(requireContext())
        for (t in types) {
            val chip = inflater.inflate(R.layout.item_type_chip, typeGroup, false) as Chip
            chip.id = View.generateViewId()
            chip.text = t.ifBlank { instrument }
            chip.isChecked = t == type
            chip.setOnCheckedChangeListener { _, checked ->
                if (checked && type != t) {
                    type = t
                    category = null
                    refresh()
                }
            }
            typeGroup.addView(chip)
        }
    }

    // ---- Category ----

    private fun tuningsOfType(): List<Tuning> =
        repository.tunings.filter { it.instrument == instrument && it.instrumentType == type }

    private fun showCategoryMenu(anchor: View) {
        val categories = tuningsOfType().map { it.category }.filter { it.isNotBlank() }.distinct()
        val menu = PopupMenu(requireContext(), anchor)
        menu.menu.add(0, 0, 0, R.string.all_categories)
        categories.forEachIndexed { i, c -> menu.menu.add(0, i + 1, i + 1, c) }
        menu.setOnMenuItemClickListener { item ->
            category = if (item.itemId == 0) null else categories[item.itemId - 1]
            refresh()
            true
        }
        menu.show()
    }

    // ---- List ----

    private fun refresh() {
        categoryText.text = category ?: getString(R.string.category)
        val list = tuningsOfType().filter { category == null || it.category == category }
        sections.removeAllViews()
        addSection(R.string.free_tunings, list.filter { !it.isPremium })
        addSection(R.string.premium_tunings, list.filter { it.isPremium })
    }

    private fun addSection(title: Int, tunings: List<Tuning>) {
        if (tunings.isEmpty()) return
        val inflater = LayoutInflater.from(requireContext())
        val section = inflater.inflate(R.layout.item_tuning_section, sections, false)
        section.findViewById<TextView>(R.id.section_title).setText(title)
        val items = section.findViewById<LinearLayout>(R.id.section_items)
        tunings.forEachIndexed { i, t ->
            if (i > 0) items.addView(divider())
            items.addView(tuningRow(inflater, items, t))
        }
        sections.addView(section)
    }

    private fun tuningRow(inflater: LayoutInflater, parent: ViewGroup, t: Tuning): View {
        val row = inflater.inflate(R.layout.item_tuning_row, parent, false)
        val isCurrent = t.id == current.id
        row.isSelected = isCurrent
        row.findViewById<TextView>(R.id.tuning_name).apply {
            text = t.name
            setTextColor(ContextCompat.getColor(context, if (isCurrent) R.color.accent else R.color.white))
            paint.isFakeBoldText = isCurrent
        }
        row.findViewById<View>(R.id.premium_badge).visibility = if (t.isPremium) View.VISIBLE else View.GONE
        val notes = row.findViewById<ChipGroup>(R.id.notes)
        for (s in t.strings) {
            val box = inflater.inflate(R.layout.item_note_box, notes, false) as TextView
            box.text = s.display
            notes.addView(box)
        }
        row.setOnClickListener {
            settings.tuningId = t.id
            parentFragmentManager.popBackStack() // the tuner reloads the saved tuning
        }
        return row
    }

    private fun divider() = View(requireContext()).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, resources.displayMetrics.density.toInt().coerceAtLeast(1)).apply {
            marginStart = (14 * resources.displayMetrics.density).toInt()
            marginEnd = marginStart
        }
        setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.divider))
    }

    companion object {
        /** Icon for an instrument name from tunings.json. */
        fun iconFor(instrument: String): Int = when (instrument.lowercase()) {
            "ukulele", "cavaquinho", "balalaika", "domra" -> R.drawable.ic_inst_ukulele
            "violin", "viola", "cello", "doublebass", "fiddle" -> R.drawable.ic_inst_violin
            "clarinet", "oboe", "flute", "saxophone", "trumpet", "trombone" -> R.drawable.ic_inst_wind
            else -> R.drawable.ic_inst_guitar
        }
    }
}

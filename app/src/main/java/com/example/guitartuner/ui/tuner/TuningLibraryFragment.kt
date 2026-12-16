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
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.guitartuner.R
import com.example.guitartuner.music.Tuning
import com.example.guitartuner.music.TuningRepository
import com.example.guitartuner.ui.MainActivity
import com.example.guitartuner.ui.tools.setupSubHeader
import com.example.guitartuner.ui.widget.NoteBoxesView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

/**
 * Full-screen tuning picker (opened from the tuning card on the Tuner tab):
 * instrument cards → instrument type chips → category filter → tunings grouped into
 * "Free" and "Premium". Picking a tuning saves it and returns to the tuner.
 *
 * Everything scrolls in one RecyclerView (the controls are its first item), so switching
 * instrument only rebinds the rows on screen instead of building ~100 rows at once.
 */
class TuningLibraryFragment : Fragment(R.layout.fragment_tuning_library) {

    private lateinit var repository: TuningRepository
    private lateinit var header: View
    private lateinit var instrumentRow: LinearLayout
    private lateinit var typeScroll: View
    private lateinit var typeGroup: ChipGroup
    private lateinit var categoryText: TextView
    private val adapter = Adapter()

    private val settings get() = (requireActivity() as MainActivity).settings

    private lateinit var current: Tuning
    private var instrument = ""
    private var type = ""
    private var category: String? = null // null = all

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupSubHeader(view, R.string.tuning_library)
        repository = TuningRepository.get(requireContext())

        val list = view.findViewById<RecyclerView>(R.id.list)
        list.layoutManager = LinearLayoutManager(requireContext())
        // Inflated without a parent (RecyclerView can only build layout params once it has a
        // layout manager), then given full-width params explicitly.
        header = LayoutInflater.from(requireContext()).inflate(R.layout.view_tuning_library_header, null).apply {
            layoutParams = RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT,
            )
        }
        instrumentRow = header.findViewById(R.id.instrument_row)
        typeScroll = header.findViewById(R.id.type_scroll)
        typeGroup = header.findViewById(R.id.type_group)
        categoryText = header.findViewById(R.id.category_text)
        header.findViewById<View>(R.id.category_button).setOnClickListener { showCategoryMenu(it) }

        list.adapter = adapter
        list.setHasFixedSize(true)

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
            card.setOnClickListener { if (instrument != name) selectInstrument(name, keepType = false) }
            instrumentRow.addView(card)
        }
    }

    private fun selectInstrument(name: String, keepType: Boolean) {
        instrument = name
        for (i in 0 until instrumentRow.childCount) {
            val card = instrumentRow.getChildAt(i)
            card.isSelected = card.tag == name
            if (card.isSelected && keepType) {
                // Bring the current instrument into view once, when the screen opens.
                card.post { (instrumentRow.parent as View).scrollTo(maxOf(0, card.left - card.width), 0) }
            }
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

    private sealed interface Item {
        data object Header : Item
        data class Section(val title: Int) : Item
        data class Row(val tuning: Tuning, val last: Boolean) : Item
    }

    private fun refresh() {
        categoryText.text = category ?: getString(R.string.category)
        val list = tuningsOfType().filter { category == null || it.category == category }
        val items = ArrayList<Item>()
        items += Item.Header
        for ((title, tunings) in listOf(
            R.string.free_tunings to list.filter { !it.isPremium },
            R.string.premium_tunings to list.filter { it.isPremium },
        )) {
            if (tunings.isEmpty()) continue
            items += Item.Section(title)
            tunings.forEachIndexed { i, t -> items += Item.Row(t, i == tunings.lastIndex) }
        }
        adapter.submit(items)
    }

    private fun onTuningPicked(t: Tuning) {
        settings.tuningId = t.id
        parentFragmentManager.popBackStack() // the tuner reloads the saved tuning
    }

    private inner class Adapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private var items: List<Item> = emptyList()

        @Suppress("NotifyDataSetChanged") // the whole list changes with the filter
        fun submit(newItems: List<Item>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun getItemCount() = items.size

        override fun getItemViewType(position: Int) = when (items[position]) {
            Item.Header -> TYPE_HEADER
            is Item.Section -> TYPE_SECTION
            is Item.Row -> TYPE_ROW
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            val view = when (viewType) {
                TYPE_HEADER -> header.also { (it.parent as? ViewGroup)?.removeView(it) }
                TYPE_SECTION -> inflater.inflate(R.layout.item_tuning_section, parent, false)
                else -> inflater.inflate(R.layout.item_tuning_row, parent, false)
            }
            return object : RecyclerView.ViewHolder(view) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val v = holder.itemView
            when (val item = items[position]) {
                Item.Header -> Unit
                is Item.Section -> v.findViewById<TextView>(R.id.section_title).setText(item.title)
                is Item.Row -> bindRow(v, item)
            }
        }

        private fun bindRow(v: View, item: Item.Row) {
            val t = item.tuning
            val isCurrent = t.id == current.id
            v.setBackgroundResource(if (item.last) R.drawable.bg_section_bottom else R.drawable.bg_section_mid)
            v.setPadding(0, 0, 0, if (item.last) (8 * resources.displayMetrics.density).toInt() else 0)
            v.findViewById<View>(R.id.row_divider).visibility = if (item.last) View.GONE else View.VISIBLE
            val row = v.findViewById<View>(R.id.row)
            row.isSelected = isCurrent
            row.setOnClickListener { onTuningPicked(t) }
            v.findViewById<TextView>(R.id.tuning_name).apply {
                text = t.name
                setTextColor(ContextCompat.getColor(context, if (isCurrent) R.color.accent else R.color.white))
                paint.isFakeBoldText = isCurrent
                invalidate()
            }
            v.findViewById<View>(R.id.premium_badge).visibility = if (t.isPremium) View.VISIBLE else View.GONE
            v.findViewById<NoteBoxesView>(R.id.notes).labels = t.strings.map { it.display }
        }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_SECTION = 1
        private const val TYPE_ROW = 2

        /** Icon for an instrument name from tunings.json. */
        fun iconFor(instrument: String): Int = when (instrument.lowercase()) {
            "ukulele", "cavaquinho" -> R.drawable.ic_inst_ukulele
            "banjo" -> R.drawable.ic_inst_banjo
            "mandolin", "bouzouki", "domra" -> R.drawable.ic_inst_mandolin
            "balalaika" -> R.drawable.ic_inst_balalaika
            "violin", "viola", "cello", "doublebass", "fiddle" -> R.drawable.ic_inst_violin
            "clarinet", "oboe", "flute", "saxophone", "trumpet", "trombone" -> R.drawable.ic_inst_wind
            else -> R.drawable.ic_inst_guitar
        }
    }
}

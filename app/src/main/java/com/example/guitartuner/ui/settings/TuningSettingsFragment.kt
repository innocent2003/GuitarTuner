package com.example.guitartuner.ui.settings

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.data.AppSettings
import com.example.guitartuner.music.Notes
import com.example.guitartuner.music.Temperaments
import com.example.guitartuner.music.TuningRepository
import com.example.guitartuner.ui.MainActivity
import com.example.guitartuner.ui.tuner.TuningLibraryFragment
import com.example.guitartuner.ui.widget.showOptionSheet
import com.google.android.material.chip.ChipGroup
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Tuning settings: the current tuning (browse opens the tuning library), concert pitch A4,
 * cents offset, temperament, transpose (with the resulting strings), reset all and presets.
 */
class TuningSettingsFragment : Fragment(R.layout.fragment_tuning_settings) {

    private val main get() = requireActivity() as MainActivity
    private val settings: AppSettings get() = main.settings

    private lateinit var root: View
    private lateinit var a4Value: TextView
    private lateinit var centsValue: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        parentFragmentManager.setFragmentResultListener(KEY_TEMPERAMENT, this) { _, result ->
            val list = Temperaments.all(requireContext())
            list.getOrNull(result.getInt(OptionListFragment.RESULT_INDEX))?.let {
                settings.temperamentId = it.id
                settings.applyTemperament(requireContext())
            }
            if (view != null) render()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        root = view
        view.findViewById<View>(R.id.header_back).setOnClickListener { parentFragmentManager.popBackStack() }
        view.findViewById<View>(R.id.presets_button).setOnClickListener { choosePreset() }
        val browse = View.OnClickListener { main.openScreen(TuningLibraryFragment()) }
        view.findViewById<View>(R.id.browse_button).setOnClickListener(browse)
        view.findViewById<View>(R.id.tuning_row).setOnClickListener(browse)
        view.findViewById<View>(R.id.temperament_row).setOnClickListener { chooseTemperament() }
        view.findViewById<View>(R.id.reset_all).setOnClickListener {
            if (settings.hasCustomPitch) {
                settings.resetPitch(requireContext())
                render()
            }
        }

        a4Value = stepper(R.id.a4_stepper) { delta ->
            settings.a4 = round1(settings.a4 + delta).coerceIn(AppSettings.A4_RANGE)
        }
        centsValue = stepper(R.id.cents_stepper) { delta ->
            settings.centsOffset = round1(settings.centsOffset + delta).coerceIn(AppSettings.CENTS_RANGE)
        }
        val transposeRow = view.findViewById<LinearLayout>(R.id.transpose_row)
        for (i in 0 until transposeRow.childCount) {
            val b = transposeRow.getChildAt(i)
            b.setOnClickListener {
                settings.transpose = (b.tag as String).toInt()
                render()
            }
        }
        render()
    }

    /** Wires an included view_stepper: big steps ±1.0, small ±0.1. Returns its value text. */
    private fun stepper(id: Int, change: (Float) -> Unit): TextView {
        val s = root.findViewById<View>(id)
        mapOf(R.id.step_down_big to -1f, R.id.step_down to -0.1f, R.id.step_up to 0.1f, R.id.step_up_big to 1f)
            .forEach { (button, delta) ->
                s.findViewById<View>(button).apply {
                    contentDescription = getString(
                        if (delta < 0) R.string.decrease_by else R.string.increase_by,
                        String.format(Locale.getDefault(), "%.1f", kotlin.math.abs(delta)),
                    )
                    setOnClickListener {
                        change(delta)
                        render()
                    }
                }
            }
        return s.findViewById(R.id.step_value)
    }

    private fun round1(v: Float) = (v * 10).roundToInt() / 10f

    private fun render() {
        val ctx = requireContext()
        val accent = ContextCompat.getColor(ctx, R.color.accent)
        val white = ContextCompat.getColor(ctx, R.color.white)
        val secondary = ContextCompat.getColor(ctx, R.color.text_secondary)

        // Current tuning.
        val repo = TuningRepository.get(ctx)
        val tuning = repo.byId(settings.tuningId) ?: repo.default
        root.findViewById<TextView>(R.id.tuning_name).text = tuning.name
        root.findViewById<TextView>(R.id.tuning_subtitle).text = tuning.instrumentLabel
        root.findViewById<ImageView>(R.id.tuning_icon).setImageResource(TuningLibraryFragment.iconFor(tuning.instrument))
        fillNotes(root.findViewById(R.id.tuning_notes), tuning.strings.map { it.midi }, filled = false)

        // A4 and cents.
        val a4Custom = settings.a4 != Notes.DEFAULT_A4.toFloat()
        a4Value.text = String.format(Locale.US, "%.1f", settings.a4)
        a4Value.setTextColor(if (a4Custom) accent else white)
        root.findViewById<View>(R.id.a4_modified).visibility = if (a4Custom) View.VISIBLE else View.GONE
        val centsCustom = settings.centsOffset != 0f
        centsValue.text = String.format(Locale.US, "%.1f", settings.centsOffset)
        centsValue.setTextColor(if (centsCustom) accent else white)
        root.findViewById<View>(R.id.cents_modified).visibility = if (centsCustom) View.VISIBLE else View.GONE

        // Temperament.
        root.findViewById<TextView>(R.id.temperament_name).text =
            Temperaments.byId(ctx, settings.temperamentId).name

        // Transpose: 0 selected = white, otherwise the selected step is teal.
        val transpose = settings.transpose
        val row = root.findViewById<LinearLayout>(R.id.transpose_row)
        for (i in 0 until row.childCount) {
            val b = row.getChildAt(i) as TextView
            val value = (b.tag as String).toInt()
            val selected = value == transpose
            b.isSelected = selected
            b.backgroundTintList = if (selected && value != 0) ColorStateList.valueOf(Color.parseColor("#1DE9C8")) else null
            b.setTextColor(if (selected) Color.parseColor("#0B0C0E") else white)
        }
        root.findViewById<View>(R.id.transpose_modified).visibility = if (transpose != 0) View.VISIBLE else View.GONE
        fillNotes(root.findViewById(R.id.transposed_notes), tuning.strings.map { it.midi + transpose }, filled = true)

        root.findViewById<TextView>(R.id.reset_all).setTextColor(if (settings.hasCustomPitch) accent else secondary)
    }

    private fun fillNotes(group: ChipGroup, midis: List<Int>, filled: Boolean) {
        group.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())
        for (m in midis) {
            val box = inflater.inflate(R.layout.item_note_box, group, false) as TextView
            box.text = Notes.display(m)
            if (filled) {
                box.setBackgroundResource(R.drawable.bg_note_box_filled)
                box.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
            }
            group.addView(box)
        }
    }

    private fun chooseTemperament() {
        val list = Temperaments.all(requireContext())
        val selected = list.indexOfFirst { it.id == settings.temperamentId }.coerceAtLeast(0)
        main.openScreen(
            OptionListFragment.newInstance(KEY_TEMPERAMENT, getString(R.string.temperament), list.map { it.name }, selected),
        )
    }

    private fun choosePreset() {
        val labels = PRESETS.map { getString(it.first) }
        val current = PRESETS.indexOfFirst { it.second == settings.a4 }
        showOptionSheet(requireContext(), labels, current) { i ->
            settings.a4 = PRESETS[i].second
            render()
        }
    }

    private companion object {
        const val KEY_TEMPERAMENT = "temperament"
        val PRESETS = listOf(
            R.string.preset_standard to 440f,
            R.string.preset_baroque to 415f,
            R.string.preset_classical to 430f,
            R.string.preset_432 to 432f,
            R.string.preset_orchestra_442 to 442f,
            R.string.preset_orchestra_443 to 443f,
        )
    }
}

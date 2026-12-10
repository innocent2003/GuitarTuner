package com.example.guitartuner.ui.settings

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.data.AppSettings
import com.example.guitartuner.ui.MainActivity
import com.example.guitartuner.ui.tools.setupSubHeader
import com.example.guitartuner.ui.widget.showOptionSheet

/**
 * Tuner options: headstock drawing, string-break warning, text hints, needle response,
 * meter range, the tuner's string sound and the in-tune tolerance.
 */
class TunerOptionsFragment : Fragment(R.layout.fragment_settings_list) {

    private val settings: AppSettings get() = (requireActivity() as MainActivity).settings
    private lateinit var rows: SettingsRows

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupSubHeader(view, R.string.tuner_options)
        rows = SettingsRows(view.findViewById<LinearLayout>(R.id.rows))
        build()
    }

    private fun build() {
        rows.clear()
        rows.toggle(R.drawable.ic_headstock, getString(R.string.headstock_option), settings.showHeadstock) {
            settings.showHeadstock = it
        }
        rows.toggle(R.drawable.ic_alert, getString(R.string.break_warning_option), settings.breakWarning) {
            settings.breakWarning = it
        }
        rows.toggle(R.drawable.ic_bulb, getString(R.string.text_hints), settings.textHints) {
            settings.textHints = it
        }
        val responses = listOf(R.string.response_slow, R.string.response_medium, R.string.response_fast).map { getString(it) }
        rows.nav(R.drawable.ic_speed, getString(R.string.response), responses[settings.response.coerceIn(responses.indices)]) {
            pick(responses, settings.response) { settings.response = it }
        }
        val ranges = AppSettings.METER_RANGES.map { (t, c) -> getString(R.string.meter_range_value, t, c) }
        rows.nav(R.drawable.ic_funnel, getString(R.string.meter_range), ranges[settings.meterRange.coerceIn(ranges.indices)]) {
            pick(ranges, settings.meterRange) { settings.meterRange = it }
        }
        val sounds = listOf(getString(R.string.string_sound_real), getString(R.string.string_sound_synth))
        rows.nav(R.drawable.ic_sound_waves, getString(R.string.string_sound), sounds[if (settings.realStringSound) 0 else 1]) {
            pick(sounds, if (settings.realStringSound) 0 else 1) { settings.realStringSound = it == 0 }
        }
        val tolerances = AppSettings.TOLERANCES.map { getString(R.string.tolerance_option, it) }
        rows.nav(R.drawable.ic_wand, getString(R.string.tolerance_title), getString(R.string.tolerance_option, settings.tolerance)) {
            pick(tolerances, AppSettings.TOLERANCES.indexOf(settings.tolerance)) { settings.tolerance = AppSettings.TOLERANCES[it] }
        }
    }

    private fun pick(options: List<String>, selected: Int, apply: (Int) -> Unit) {
        showOptionSheet(requireContext(), options, selected) {
            apply(it)
            build()
        }
    }
}

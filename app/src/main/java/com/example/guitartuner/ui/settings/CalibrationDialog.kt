package com.example.guitartuner.ui.settings

import android.view.LayoutInflater
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.data.AppSettings
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import java.util.Locale

fun formatHz(v: Float): String = String.format(Locale.getDefault(), "%.1f", v)

/** A4 calibration (430..450 Hz); [onChanged] runs after a new value is saved. */
fun Fragment.showCalibrationDialog(settings: AppSettings, onChanged: () -> Unit) {
    val content = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_calibration, null)
    val slider = content.findViewById<Slider>(R.id.a4_slider)
    val value = content.findViewById<TextView>(R.id.a4_value)
    slider.valueFrom = AppSettings.A4_RANGE.start
    slider.valueTo = AppSettings.A4_RANGE.endInclusive
    slider.stepSize = 0.5f
    slider.value = settings.a4.coerceIn(AppSettings.A4_RANGE)
    value.text = getString(R.string.a4_value, formatHz(slider.value))
    slider.addOnChangeListener { _, v, _ -> value.text = getString(R.string.a4_value, formatHz(v)) }

    MaterialAlertDialogBuilder(requireContext())
        .setTitle(R.string.calibration)
        .setView(content)
        .setNeutralButton(R.string.reset) { _, _ ->
            settings.a4 = 440f
            onChanged()
        }
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(android.R.string.ok) { _, _ ->
            settings.a4 = slider.value
            onChanged()
        }
        .show()
}

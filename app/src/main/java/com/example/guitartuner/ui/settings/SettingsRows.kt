package com.example.guitartuner.ui.settings

import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.example.guitartuner.R
import com.google.android.material.materialswitch.MaterialSwitch

/** Adds settings rows (icon, title, subtitle, chevron or switch) to [container], with dividers. */
class SettingsRows(private val container: LinearLayout) {

    private val inflater = LayoutInflater.from(container.context)

    fun clear() = container.removeAllViews()

    /** Row that opens something (chevron). */
    fun nav(@DrawableRes icon: Int, title: String, subtitle: String?, onClick: () -> Unit) {
        val row = add(icon, title, subtitle)
        row.setOnClickListener { onClick() }
    }

    /** Row with a switch; tapping anywhere on the row toggles it. */
    fun toggle(@DrawableRes icon: Int, title: String, checked: Boolean, subtitle: String? = null, onChange: (Boolean) -> Unit) {
        val row = add(icon, title, subtitle)
        row.findViewById<View>(R.id.row_chevron).visibility = View.GONE
        val switch = row.findViewById<MaterialSwitch>(R.id.row_switch)
        switch.visibility = View.VISIBLE
        switch.isChecked = checked
        row.setOnClickListener {
            switch.isChecked = !switch.isChecked
            onChange(switch.isChecked)
        }
    }

    private fun add(@DrawableRes icon: Int, title: String, subtitle: String?): View {
        if (container.childCount > 0) container.addView(divider())
        val row = inflater.inflate(R.layout.item_setting_row, container, false)
        row.findViewById<ImageView>(R.id.row_icon).setImageResource(icon)
        row.findViewById<TextView>(R.id.row_title).text = title
        row.findViewById<TextView>(R.id.row_subtitle).apply {
            text = subtitle.orEmpty()
            visibility = if (subtitle.isNullOrEmpty()) View.GONE else View.VISIBLE
        }
        container.addView(row)
        return row
    }

    private fun divider() = View(container.context).apply {
        val d = resources.displayMetrics.density
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, d.toInt().coerceAtLeast(1)).apply {
            marginStart = (54 * d).toInt()
            marginEnd = (16 * d).toInt()
        }
        setBackgroundColor(ContextCompat.getColor(context, R.color.divider))
    }
}

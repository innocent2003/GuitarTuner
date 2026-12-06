package com.example.guitartuner.ui.widget

import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.guitartuner.R
import com.google.android.material.bottomsheet.BottomSheetDialog

/**
 * Bottom sheet with a single-choice list: label on the left, radio on the right, the selected
 * row highlighted. [onPick] gets the chosen index; the sheet closes itself.
 */
fun showOptionSheet(context: Context, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    val dialog = BottomSheetDialog(context)
    val inflater = LayoutInflater.from(context)
    val content = inflater.inflate(R.layout.sheet_options, null)
    val items = content.findViewById<LinearLayout>(R.id.sheet_items)
    val accent = Color.parseColor("#1DE9C8")
    options.forEachIndexed { i, label ->
        val row = inflater.inflate(R.layout.item_sheet_option, items, false)
        val isSelected = i == selected
        row.isSelected = isSelected
        row.findViewById<TextView>(R.id.option_label).apply {
            text = label
            setTextColor(if (isSelected) accent else Color.WHITE)
        }
        row.findViewById<ImageView>(R.id.option_radio)
            .setImageResource(if (isSelected) R.drawable.ic_radio_on else R.drawable.ic_radio_off)
        row.setOnClickListener {
            dialog.dismiss()
            onPick(i)
        }
        items.addView(row)
    }
    dialog.setContentView(content)
    dialog.setOnShowListener {
        // Our own rounded background instead of the default sheet surface.
        dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            ?.setBackgroundColor(Color.TRANSPARENT)
    }
    dialog.show()
}

/** Same single-choice rows as [showOptionSheet], in a small dropdown under [anchor]. */
fun showOptionPopup(anchor: View, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    val context = anchor.context
    val inflater = LayoutInflater.from(context)
    val list = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundResource(R.drawable.bg_popup)
        val pad = (6 * resources.displayMetrics.density).toInt()
        setPadding(0, pad, 0, pad)
    }
    val width = (200 * context.resources.displayMetrics.density).toInt()
    val popup = android.widget.PopupWindow(list, width, LinearLayout.LayoutParams.WRAP_CONTENT, true)
    popup.elevation = 8 * context.resources.displayMetrics.density
    val accent = Color.parseColor("#1DE9C8")
    options.forEachIndexed { i, label ->
        val row = inflater.inflate(R.layout.item_sheet_option, list, false)
        row.findViewById<TextView>(R.id.option_label).apply {
            text = label
            setTextColor(if (i == selected) accent else Color.WHITE)
        }
        row.findViewById<ImageView>(R.id.option_radio)
            .setImageResource(if (i == selected) R.drawable.ic_radio_on else R.drawable.ic_radio_off)
        row.setOnClickListener {
            popup.dismiss()
            onPick(i)
        }
        list.addView(row)
    }
    popup.showAsDropDown(anchor, anchor.width - width, 0)
}

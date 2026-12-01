package com.example.guitartuner.ui.tools

import android.view.View
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import com.example.guitartuner.R

/** Wires the shared header (`view_sub_header.xml`): title + back button. */
fun Fragment.setupSubHeader(root: View, @StringRes title: Int) {
    root.findViewById<TextView>(R.id.header_title).setText(title)
    root.findViewById<View>(R.id.header_back).setOnClickListener {
        parentFragmentManager.popBackStack()
    }
}

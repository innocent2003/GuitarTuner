package com.example.guitartuner.ui.settings

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.data.AppSettings
import com.example.guitartuner.music.Notes
import com.example.guitartuner.ui.MainActivity
import com.example.guitartuner.ui.tools.setupSubHeader
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * App settings: note names, accidentals, keep screen on, full screen at start, frequency
 * filter, app language and (where required) the ad privacy options.
 */
class AppSettingsFragment : Fragment(R.layout.fragment_settings_list) {

    private val main get() = requireActivity() as MainActivity
    private val settings: AppSettings get() = main.settings
    private lateinit var rows: SettingsRows

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        parentFragmentManager.setFragmentResultListener(KEY_NAMING, this) { _, r ->
            settings.noteNaming = Notes.Naming.entries[r.getInt(OptionListFragment.RESULT_INDEX)]
            if (view != null) build()
        }
        parentFragmentManager.setFragmentResultListener(KEY_ACCIDENTALS, this) { _, r ->
            settings.useFlats = r.getInt(OptionListFragment.RESULT_INDEX) == 1
            if (view != null) build()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupSubHeader(view, R.string.app_settings)
        rows = SettingsRows(view.findViewById<LinearLayout>(R.id.rows))
        build()
    }

    private fun build() {
        rows.clear()
        rows.nav(R.drawable.ic_note_names, getString(R.string.note_names), NAMING_LABELS[settings.noteNaming.ordinal]) {
            main.openScreen(
                OptionListFragment.newInstance(KEY_NAMING, getString(R.string.note_names), NAMING_LABELS, settings.noteNaming.ordinal),
            )
        }
        val accidentals = listOf(getString(R.string.sharps_only), getString(R.string.flats_only))
        val flats = if (settings.useFlats) 1 else 0
        rows.nav(R.drawable.ic_accidentals, getString(R.string.accidentals), accidentals[flats]) {
            main.openScreen(OptionListFragment.newInstance(KEY_ACCIDENTALS, getString(R.string.accidentals), accidentals, flats))
        }
        rows.toggle(R.drawable.ic_sun, getString(R.string.keep_screen_on), settings.keepScreenOn) {
            settings.keepScreenOn = it
            main.applyKeepScreenOn()
        }
        rows.toggle(R.drawable.ic_fullscreen_frame, getString(R.string.fullscreen_on_start), settings.fullscreenOnStart) {
            settings.fullscreenOnStart = it
        }
        rows.toggle(R.drawable.ic_funnel, getString(R.string.frequency_filter), settings.frequencyFilter,
            getString(R.string.frequency_filter_hint)) { settings.frequencyFilter = it }
        rows.nav(R.drawable.ic_translate, getString(R.string.app_language), currentLanguageName()) { chooseLanguage() }
        if (main.ads.isPrivacyOptionsRequired) {
            rows.nav(R.drawable.ic_shield, getString(R.string.ad_privacy_options), null) { main.ads.showPrivacyOptions() }
        }
    }

    private fun chooseLanguage() {
        val tags = listOf("", "en", "vi")
        val names = arrayOf(getString(R.string.language_system), "English", "Tiếng Việt")
        var choice = tags.indexOf(AppCompatDelegate.getApplicationLocales().toLanguageTags()).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.change_language)
            .setSingleChoiceItems(names, choice) { _, which -> choice = which }
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                // Recreates the activity with the new locale (persisted by AppCompat).
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tags[choice]))
            }
            .show()
    }

    private fun currentLanguageName(): String = when (AppCompatDelegate.getApplicationLocales().toLanguageTags()) {
        "en" -> "English"
        "vi" -> "Tiếng Việt"
        else -> getString(R.string.language_system)
    }

    private companion object {
        const val KEY_NAMING = "note_naming"
        const val KEY_ACCIDENTALS = "accidentals"

        /** In the order of [Notes.Naming]. */
        val NAMING_LABELS = listOf("CDEFGAB", "CDEFGAH", "Do Re Mi Fa Sol La Si")
    }
}

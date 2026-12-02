package com.example.guitartuner.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.net.toUri
import androidx.core.os.LocaleListCompat
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.data.AppSettings
import com.example.guitartuner.ui.MainActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import java.util.Locale

/** Settings tab: calibration, tuner options, app options and about / share / links. */
class SettingsFragment : Fragment(R.layout.fragment_settings) {

    private val main get() = requireActivity() as MainActivity
    private val settings: AppSettings get() = main.settings

    private lateinit var calibrationSubtitle: TextView
    private lateinit var tunerSubtitle: TextView
    private lateinit var appSubtitle: TextView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        calibrationSubtitle = view.findViewById(R.id.calibration_subtitle)
        tunerSubtitle = view.findViewById(R.id.tuner_subtitle)
        appSubtitle = view.findViewById(R.id.app_subtitle)

        view.findViewById<View>(R.id.item_calibration).setOnClickListener { showCalibrationDialog() }
        view.findViewById<View>(R.id.item_tuner).setOnClickListener { showToleranceDialog() }
        view.findViewById<View>(R.id.item_app).setOnClickListener { showAppSettingsDialog() }
        view.findViewById<View>(R.id.item_about).setOnClickListener { showAbout() }
        view.findViewById<View>(R.id.item_support).setOnClickListener { contactSupport() }
        view.findViewById<View>(R.id.item_rate).setOnClickListener { rateApp() }
        view.findViewById<View>(R.id.item_share).setOnClickListener { shareApp() }
        view.findViewById<View>(R.id.item_privacy).setOnClickListener { openUrl(getString(R.string.privacy_url)) }
        view.findViewById<View>(R.id.item_terms).setOnClickListener { openUrl(getString(R.string.terms_url)) }
        view.findViewById<View>(R.id.item_ad_privacy).apply {
            visibility = if (main.ads.isPrivacyOptionsRequired) View.VISIBLE else View.GONE
            setOnClickListener { main.ads.showPrivacyOptions() }
        }
        view.findViewById<TextView>(R.id.version_text).text = getString(R.string.version_format, appVersion())

        refreshSubtitles()
    }

    private fun refreshSubtitles() {
        calibrationSubtitle.text = getString(R.string.calibration_subtitle, formatHz(settings.a4))
        tunerSubtitle.text = getString(R.string.tuner_options_subtitle, settings.tolerance)
        val screen = getString(if (settings.keepScreenOn) R.string.on else R.string.off)
        appSubtitle.text = getString(R.string.app_settings_subtitle, currentLanguageName(), screen)
    }

    private fun formatHz(v: Float) = String.format(Locale.getDefault(), "%.1f", v)

    private fun showCalibrationDialog() {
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
                refreshSubtitles()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                settings.a4 = slider.value
                refreshSubtitles()
            }
            .show()
    }

    private fun showToleranceDialog() {
        val options = AppSettings.TOLERANCES
        val labels = options.map { getString(R.string.tolerance_option, it) }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.tuner_options)
            .setSingleChoiceItems(labels, options.indexOf(settings.tolerance)) { d, which ->
                settings.tolerance = options[which]
                refreshSubtitles()
                d.dismiss()
            }
            .show()
    }

    private fun showAppSettingsDialog() {
        val content = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_app_settings, null)
        val screenSwitch = content.findViewById<MaterialSwitch>(R.id.screen_on_switch)
        screenSwitch.isChecked = settings.keepScreenOn
        screenSwitch.setOnCheckedChangeListener { _, checked ->
            settings.keepScreenOn = checked
            main.applyKeepScreenOn()
            refreshSubtitles()
        }
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.app_settings)
            .setView(content)
            .setPositiveButton(android.R.string.ok, null)
            .show()
        content.findViewById<View>(R.id.language_row).setOnClickListener {
            dialog.dismiss()
            showLanguageDialog()
        }
        content.findViewById<TextView>(R.id.language_value).text = currentLanguageName()
    }

    private fun showLanguageDialog() {
        val tags = listOf("", "en", "vi")
        val names = arrayOf(getString(R.string.language_system), "English", "Tiếng Việt")
        val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.language)
            .setSingleChoiceItems(names, tags.indexOf(current).coerceAtLeast(0)) { d, which ->
                d.dismiss()
                // Recreates the activity with the new locale (persisted by AppCompat).
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tags[which]))
            }
            .show()
    }

    private fun currentLanguageName(): String = when (AppCompatDelegate.getApplicationLocales().toLanguageTags()) {
        "en" -> "English"
        "vi" -> "Tiếng Việt"
        else -> getString(R.string.language_system)
    }

    private fun showAbout() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.app_name)
            .setMessage(getString(R.string.about_message, appVersion()))
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun contactSupport() {
        val email = getString(R.string.support_email)
        if (email.isBlank()) return notConfigured()
        val intent = Intent(Intent.ACTION_SENDTO, "mailto:$email".toUri())
            .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.support_subject, appVersion()))
        startSafely(intent)
    }

    private fun rateApp() {
        val pkg = requireContext().packageName
        try {
            startActivity(Intent(Intent.ACTION_VIEW, "market://details?id=$pkg".toUri()))
        } catch (_: ActivityNotFoundException) {
            openUrl("https://play.google.com/store/apps/details?id=$pkg")
        }
    }

    private fun shareApp() {
        val pkg = requireContext().packageName
        val text = getString(R.string.share_text, "https://play.google.com/store/apps/details?id=$pkg")
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, getString(R.string.share)))
    }

    private fun openUrl(url: String) {
        if (url.isBlank()) return notConfigured()
        startSafely(Intent(Intent.ACTION_VIEW, url.toUri()))
    }

    private fun startSafely(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(requireContext(), R.string.no_app_to_open, Toast.LENGTH_SHORT).show()
        }
    }

    private fun notConfigured() {
        Toast.makeText(requireContext(), R.string.coming_soon, Toast.LENGTH_SHORT).show()
    }

    private fun appVersion(): String {
        val ctx = requireContext()
        return ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
    }
}

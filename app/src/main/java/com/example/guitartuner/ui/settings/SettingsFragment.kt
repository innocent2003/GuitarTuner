package com.example.guitartuner.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import com.example.guitartuner.R
import com.example.guitartuner.data.AppSettings
import com.example.guitartuner.ui.MainActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale

/** Settings tab: premium banner, tuning settings, tuner options, app settings and about / share / links. */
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

        view.findViewById<View>(R.id.premium_banner).setOnClickListener { main.showPremium() }
        view.findViewById<View>(R.id.premium_pill).setOnClickListener { main.showPremium() }
        view.findViewById<View>(R.id.item_calibration).setOnClickListener { main.openScreen(TuningSettingsFragment()) }
        view.findViewById<View>(R.id.item_tuner).setOnClickListener { main.openScreen(TunerOptionsFragment()) }
        view.findViewById<View>(R.id.item_app).setOnClickListener { main.openScreen(AppSettingsFragment()) }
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
    }

    override fun onResume() {
        super.onResume()
        refreshSubtitles() // values may have changed on a sub-screen
    }

    private fun refreshSubtitles() {
        val transpose = settings.transpose.let { if (it > 0) "+$it" else "$it" }
        calibrationSubtitle.text = getString(
            R.string.pitch_settings_subtitle,
            String.format(Locale.US, "%.1f", settings.a4),
            String.format(Locale.US, "%.1f", settings.centsOffset),
            transpose,
        )
        tunerSubtitle.setText(R.string.tuner_options_summary)
        appSubtitle.setText(R.string.app_settings_summary)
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

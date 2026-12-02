package com.example.guitartuner.ads

import android.app.Activity
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.example.guitartuner.R
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AdMob for one activity:
 * 1. asks for consent with Google's User Messaging Platform (required in the EEA/UK),
 * 2. initializes the Mobile Ads SDK once consent allows it,
 * 3. shows an adaptive banner in [container] (hidden until an ad has loaded).
 *
 * The ad unit and app IDs live in res/values/ads.xml.
 */
class AdsManager(private val activity: Activity, private val container: FrameLayout) {

    private val consent: ConsentInformation = UserMessagingPlatform.getConsentInformation(activity)
    private val sdkStarted = AtomicBoolean(false)
    private var banner: AdView? = null

    /** True when the user must be able to change their ad privacy choices from the settings. */
    val isPrivacyOptionsRequired: Boolean
        get() = consent.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun start() {
        container.visibility = View.GONE
        val params = ConsentRequestParameters.Builder().build()
        consent.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
                    if (error != null) Log.w(TAG, "Consent form: ${error.message}")
                    if (consent.canRequestAds()) startSdk()
                }
            },
            { error -> Log.w(TAG, "Consent info: ${error.message}") },
        )
        // Consent from a previous session can be used right away.
        if (consent.canRequestAds()) startSdk()
    }

    /** Re-opens the consent form (for the "Ad privacy options" item in the settings). */
    fun showPrivacyOptions(onDone: () -> Unit = {}) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
            if (error != null) Log.w(TAG, "Privacy options: ${error.message}")
            onDone()
        }
    }

    fun resume() = banner?.resume()

    fun pause() = banner?.pause()

    fun destroy() {
        banner?.destroy()
        banner = null
    }

    private fun startSdk() {
        if (!sdkStarted.compareAndSet(false, true)) return
        MobileAds.initialize(activity) {}
        activity.runOnUiThread { loadBanner() }
    }

    private fun loadBanner() {
        if (activity.isFinishing || activity.isDestroyed) return
        val adView = AdView(activity).apply {
            adUnitId = activity.getString(R.string.admob_banner_id)
            setAdSize(adaptiveSize())
            adListener = object : AdListener() {
                override fun onAdLoaded() {
                    container.visibility = View.VISIBLE
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w(TAG, "Banner failed: ${error.message}")
                    container.visibility = View.GONE
                }
            }
        }
        container.removeAllViews()
        container.addView(
            adView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        banner = adView
        adView.loadAd(AdRequest.Builder().build())
    }

    /** Anchored adaptive banner as wide as the screen. */
    private fun adaptiveSize(): AdSize {
        val metrics = activity.resources.displayMetrics
        val widthPx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.windowManager.currentWindowMetrics.bounds.width()
        } else {
            metrics.widthPixels
        }
        val widthDp = (widthPx / metrics.density).toInt()
        return AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, widthDp)
    }

    companion object {
        private const val TAG = "AdsManager"
    }
}

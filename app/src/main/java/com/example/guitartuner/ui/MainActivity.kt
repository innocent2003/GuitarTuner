package com.example.guitartuner.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.widget.ImageButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.example.guitartuner.R
import com.example.guitartuner.ads.AdsManager
import com.example.guitartuner.audio.SampleBank
import com.example.guitartuner.data.AppSettings
import com.example.guitartuner.ui.chromatic.ChromaticFragment
import com.example.guitartuner.ui.settings.SettingsFragment
import com.example.guitartuner.ui.tools.ToolsFragment
import com.example.guitartuner.ui.tuner.TunerFragment

/**
 * Single activity: top bar + one fragment per bottom-navigation tab.
 * Tool screens (metronome, chords) are pushed on top of the Tools tab with [openScreen].
 */
class MainActivity : AppCompatActivity() {

    lateinit var settings: AppSettings
        private set

    lateinit var ads: AdsManager
        private set

    /** Recorded instrument samples (res/raw), shared by all screens. */
    val samples: SampleBank by lazy { SampleBank(this) }

    private var currentTab = R.id.nav_tuner

    private val requestMic =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val current = supportFragmentManager.findFragmentById(R.id.fragment_container)
            if (current is MicFragment) {
                if (granted) current.onMicReady() else current.onMicDenied()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = AppSettings(this).also { it.apply(this) }
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            // The nav bar's background runs behind the system navigation bar.
            findViewById<View>(R.id.nav_bar).setPadding(0, 0, 0, systemBars.bottom)
            bottomInset = systemBars.bottom
            updateChrome()
            insets
        }

        for (id in NAV_ITEMS) {
            findViewById<View>(id).setOnClickListener { onNavClick(id) }
        }
        // Sub-screens (metronome, chords…) use the whole screen: no top bar or tab bar.
        supportFragmentManager.addOnBackStackChangedListener { updateChrome() }
        currentTab = savedInstanceState?.getInt(KEY_TAB, R.id.nav_tuner) ?: R.id.nav_tuner
        updateNavSelection()
        if (savedInstanceState == null) {
            if (settings.onboardingDone) showTab(currentTab) else showOnboarding()
        }
        updateChrome()

        findViewById<View>(R.id.premium_button).setOnClickListener { showPremium() }
        findViewById<View>(R.id.fullscreen_button).setOnClickListener { setFullscreen(!fullscreen) }
        setFullscreen(savedInstanceState?.getBoolean(KEY_FULLSCREEN) ?: settings.fullscreenOnStart)

        ads = AdsManager(this, findViewById(R.id.ad_container))
        ads.start()
    }

    private var fullscreen = false

    /** Hides the status and navigation bars (they come back briefly with a swipe). */
    private fun setFullscreen(on: Boolean) {
        fullscreen = on
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (on) controller.hide(WindowInsetsCompat.Type.systemBars())
        else controller.show(WindowInsetsCompat.Type.systemBars())
        findViewById<ImageButton>(R.id.fullscreen_button)
            .setImageResource(if (on) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen)
    }

    fun showPremium() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.premium)
            .setMessage(R.string.premium_message)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    override fun onPause() {
        ads.pause()
        super.onPause()
    }

    override fun onDestroy() {
        ads.destroy()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_TAB, currentTab)
        outState.putBoolean(KEY_FULLSCREEN, fullscreen)
    }

    private fun onNavClick(id: Int) {
        if (id == currentTab) {
            // Re-tapping a tab returns to its root screen (e.g. Tools > Metronome > Tools).
            if (supportFragmentManager.backStackEntryCount > 0) showTab(id)
            return
        }
        currentTab = id
        updateNavSelection()
        showTab(id)
        updateChrome()
    }

    /** Height of the system navigation bar; kept clear by the tab bar, or by padding without it. */
    private var bottomInset = 0

    /** First launch: the instrument picker fills the screen (no top bar, no tabs). */
    private fun showOnboarding() {
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .replace(R.id.fragment_container, OnboardingFragment())
            .commitNow() // so the top bar and tabs are hidden right away
    }

    /** Called by [OnboardingFragment] once an instrument is picked (or skipped). */
    fun finishOnboarding(tab: Int) {
        settings.onboardingDone = true
        currentTab = tab
        updateNavSelection()
        showTab(tab)
        supportFragmentManager.executePendingTransactions()
        updateChrome()
    }

    private val onboardingShown: Boolean
        get() = supportFragmentManager.findFragmentById(R.id.fragment_container) is OnboardingFragment

    private fun updateChrome() {
        val root = supportFragmentManager.backStackEntryCount == 0 && !onboardingShown
        val visibility = if (root) View.VISIBLE else View.GONE
        for (id in listOf(R.id.nav_divider, R.id.nav_bar)) findViewById<View>(id).visibility = visibility
        // The Settings tab starts with its own banner instead of the top bar.
        findViewById<View>(R.id.top_bar).visibility = if (root && currentTab != R.id.nav_settings) View.VISIBLE else View.GONE
        val main = findViewById<View>(R.id.main)
        main.setPadding(main.paddingLeft, main.paddingTop, main.paddingRight, if (root) 0 else bottomInset)
    }

    private fun updateNavSelection() {
        for (id in NAV_ITEMS) findViewById<View>(id).isSelected = id == currentTab
    }

    override fun onResume() {
        super.onResume()
        ads.resume()
        applyKeepScreenOn()
    }

    fun applyKeepScreenOn() {
        if (settings.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun showTab(itemId: Int) {
        val fragment: Fragment = when (itemId) {
            R.id.nav_chromatic -> ChromaticFragment()
            R.id.nav_tools -> ToolsFragment()
            R.id.nav_settings -> SettingsFragment()
            else -> TunerFragment()
        }
        supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .replace(R.id.fragment_container, fragment)
            .commit()
    }

    /** Opens a sub-screen on top of the current tab; Back returns to it. */
    fun openScreen(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .setCustomAnimations(
                android.R.anim.fade_in, android.R.anim.fade_out,
                android.R.anim.fade_in, android.R.anim.fade_out,
            )
            .replace(R.id.fragment_container, fragment)
            .addToBackStack(null)
            .commit()
    }

    fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private var micRequested = false

    /** Asks for the microphone once per session; after a refusal, reports it to [fragment] instead. */
    fun requestMicPermission(fragment: MicFragment) {
        if (micRequested) {
            fragment.onMicDenied()
        } else {
            micRequested = true
            requestMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    companion object {
        private const val KEY_TAB = "tab"
        private const val KEY_FULLSCREEN = "fullscreen"
        private val NAV_ITEMS = listOf(R.id.nav_tuner, R.id.nav_chromatic, R.id.nav_tools, R.id.nav_settings)
    }
}

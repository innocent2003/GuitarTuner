package com.example.guitartuner.ui

import androidx.annotation.LayoutRes
import androidx.fragment.app.Fragment
import com.example.guitartuner.audio.AudioPitchRecorder
import com.example.guitartuner.audio.SampleBank
import com.example.guitartuner.data.AppSettings

/**
 * Base for screens that listen to the microphone: the recorder runs only while the fragment
 * is resumed, and the permission is requested through [MainActivity].
 */
abstract class MicFragment(@LayoutRes layout: Int) : Fragment(layout) {

    private val recorder = AudioPitchRecorder { hz ->
        activity?.runOnUiThread { if (isResumed) onPitch(hz) }
    }

    protected val mainActivity: MainActivity get() = requireActivity() as MainActivity
    protected val settings: AppSettings get() = mainActivity.settings
    protected val samples: SampleBank get() = mainActivity.samples

    /** Called on the UI thread for every analyzed frame: pitch in Hz, or -1 for none. */
    protected abstract fun onPitch(hz: Float)

    /** Called when the microphone can't be used. */
    abstract fun onMicDenied()

    protected open fun onMicUnavailable() = onMicDenied()

    override fun onResume() {
        super.onResume()
        if (mainActivity.hasMicPermission()) onMicReady() else mainActivity.requestMicPermission(this)
    }

    override fun onPause() {
        super.onPause()
        recorder.stop()
    }

    fun onMicReady() {
        if (isResumed && !recorder.start()) onMicUnavailable()
    }
}

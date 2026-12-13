package com.example.guitartuner

import android.app.Application
import android.content.Context
import com.example.guitartuner.net.TlsCompat

class GuitarTunerApplication : Application() {

    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        TlsCompat.install()
    }

    override fun onCreate() {
        super.onCreate()
        TlsCompat.install()
    }
}

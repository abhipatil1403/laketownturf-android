package com.example.laketownturf

import android.app.Application
import com.example.laketownturf.utils.ThemePreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async

// FirebaseInitProvider initializes the default Firebase app before Application.onCreate.
class LakeTownTurfApp : Application() {
    private val appScope = CoroutineScope(Dispatchers.IO)
    val themeReady by lazy { appScope.async { ThemePreference.init(this@LakeTownTurfApp) } }

    override fun onCreate() {
        super.onCreate()
        themeReady.start()
    }
}

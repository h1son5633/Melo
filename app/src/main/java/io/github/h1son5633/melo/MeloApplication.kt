package io.github.h1son5633.melo

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import io.github.h1son5633.melo.util.CrashLog

@HiltAndroidApp
class MeloApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}

package com.z10cam.app

import android.app.Application
import com.z10cam.core.audio.SpeakerDspEngine
import com.z10cam.core.prefs.ConfigRepository

class Z10CamApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val repo = ConfigRepository.getInstance(this)
        repo.initXposedService()
        SpeakerDspEngine.applyFromConfig(this, repo.originConfig.value)
    }
}

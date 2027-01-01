package com.gbz.spycamera

import android.app.Application
import com.gbz.spycamera.services.CameraStreamingForegroundService

class GbzApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CameraStreamingForegroundService.ensureChannel(this)
    }
}

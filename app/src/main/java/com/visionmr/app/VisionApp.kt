package com.visionmr.app

import android.app.Application
import android.content.Context

/**
 * Application: é inicializada antes da Activity e dos providers (CameraX, etc.),
 * então qualquer erro de início fica registrado pelo CrashReporter.
 */
class VisionApp : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        CrashReporter.install(base)
    }
}

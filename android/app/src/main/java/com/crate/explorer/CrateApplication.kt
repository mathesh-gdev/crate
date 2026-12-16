package com.crate.explorer

import android.app.Application
import android.system.Os

class CrateApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        System.setProperty("jna.nosys", "false")
        cacheDir.mkdirs()
        runCatching { Os.setenv("TMPDIR", cacheDir.absolutePath, true) }
    }
}

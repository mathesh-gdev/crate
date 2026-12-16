package com.crate.explorer

import android.app.Application

class CrateApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        System.setProperty("jna.nosys", "false")
    }
}

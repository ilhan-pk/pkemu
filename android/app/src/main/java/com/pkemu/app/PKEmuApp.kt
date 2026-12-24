package com.pkemu.app

import android.app.Application

/** Installs Documents-folder error logging before any Activity starts. */
class PKEmuApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ErrorLog.init(this)
    }
}

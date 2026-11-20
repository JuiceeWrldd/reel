package com.reel.personal

import android.app.Application

class ReelApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Motor.iniciar(this)
    }
}

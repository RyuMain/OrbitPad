package com.example.orbitpad

import android.app.Application
import com.example.orbitpad.di.AppContainer

class OrbitPadApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

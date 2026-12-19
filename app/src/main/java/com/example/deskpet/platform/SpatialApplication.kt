package com.example.deskpet.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.example.deskpet.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        com.example.deskpet.Home.start(this)
        launch(::mainApp)
    }
}


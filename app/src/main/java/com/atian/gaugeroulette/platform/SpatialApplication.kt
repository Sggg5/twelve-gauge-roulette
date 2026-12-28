package com.atian.gaugeroulette.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.atian.gaugeroulette.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}

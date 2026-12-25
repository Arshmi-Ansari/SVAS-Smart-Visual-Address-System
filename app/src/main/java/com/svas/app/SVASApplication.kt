package com.svas.app

import android.app.Application
import com.svas.app.utils.CloudinaryConfig

class SVASApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        CloudinaryConfig.initialize(this)
    }
}
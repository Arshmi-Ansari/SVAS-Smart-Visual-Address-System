package com.svas.app.utils

import android.content.Context
import com.cloudinary.android.MediaManager

object CloudinaryConfig {

    const val CLOUD_NAME = "bg8juibd"

    const val UPLOAD_PRESET = "svas_products"

    @Volatile
    private var initialized = false

    fun initialize(context: Context) {

        if (!initialized) {

            synchronized(this) {

                if (!initialized) {

                    val config = hashMapOf(
                        "cloud_name" to CLOUD_NAME,
                        "secure" to true
                    )

                    MediaManager.init(
                        context.applicationContext,
                        config
                    )

                    initialized = true
                }
            }
        }
    }
}
package com.jdcr.base

import android.app.Application
import com.jdcr.jdcrbase.app.JdcrAppUtils

class DemoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        JdcrAppUtils.initialize(this, trackForeground = true, trackActivities = true)
    }
}

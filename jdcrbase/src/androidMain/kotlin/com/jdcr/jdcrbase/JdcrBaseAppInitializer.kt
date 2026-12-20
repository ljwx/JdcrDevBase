package com.jdcr.jdcrbase

import android.content.Context
import androidx.startup.Initializer
import com.jdcr.jdcrbase.app.JdcrAppUtils
import com.jdcr.jdcrbase.log.JdcrDevBaseLog

internal class JdcrBaseAppInitializer : Initializer<Unit> {

    override fun create(context: Context) {
        JdcrAppUtils.installContext(context)
        JdcrDevBaseLog.i("JdcrSdk启动器启动")
    }

    override fun dependencies(): List<Class<out Initializer<*>?>?> {
        return emptyList()
    }
}

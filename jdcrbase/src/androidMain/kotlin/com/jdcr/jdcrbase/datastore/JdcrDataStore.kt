package com.jdcr.jdcrbase.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import com.jdcr.jdcrbase.app.JdcrAppUtils
import com.jdcr.jdcrbase.log.JdcrDevBaseLog


internal actual fun reportStoreError(error: Exception) = JdcrDevBaseLog.eDS("偏好存储操作失败", error)

internal actual fun defaultStore(): androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
    return PreferenceDataStoreFactory.create {
        JdcrAppUtils.getAppContext().preferencesDataStoreFile("jdcr_base_store")
    }
}

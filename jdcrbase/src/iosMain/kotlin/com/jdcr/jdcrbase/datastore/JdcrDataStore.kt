package com.jdcr.jdcrbase.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

internal actual fun reportStoreError(error: Exception) = error.printStackTrace()

internal actual fun defaultStore(): androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
    val directory = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String
    return PreferenceDataStoreFactory.createWithPath {
        "$directory/jdcr_base_store.preferences_pb".toPath()
    }
}

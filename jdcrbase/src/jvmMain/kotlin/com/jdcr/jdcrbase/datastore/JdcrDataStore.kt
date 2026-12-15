package com.jdcr.jdcrbase.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import okio.Path.Companion.toPath


internal actual fun reportStoreError(error: Exception) = error.printStackTrace()

internal actual fun defaultStore(): androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
    val directory = System.getProperty("user.home") + "/.jdcr"
    return PreferenceDataStoreFactory.createWithPath {
        "$directory/jdcr_base_store.preferences_pb".toPath()
    }
}

package com.jdcr.jdcrbase.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

object JdcrDataStore {
    private val preferences = JdcrPreferences(::defaultStore)

    suspend fun getDataStore(): DataStore<Preferences> = preferences.getDataStore()
    suspend fun putString(key: String, value: String?): Boolean = preferences.putString(key, value)
    suspend fun getString(key: String, default: String? = null): String? = preferences.getString(key, default)
    suspend fun putInt(key: String, value: Int): Boolean = preferences.putInt(key, value)
    suspend fun getInt(key: String, default: Int = 0): Int = preferences.getInt(key, default)
    suspend fun putLong(key: String, value: Long): Boolean = preferences.putLong(key, value)
    suspend fun getLong(key: String, default: Long = 0L): Long = preferences.getLong(key, default)
    suspend fun putBoolean(key: String, value: Boolean): Boolean = preferences.putBoolean(key, value)
    suspend fun getBoolean(key: String, default: Boolean = false): Boolean = preferences.getBoolean(key, default)
    suspend fun putFloat(key: String, value: Float): Boolean = preferences.putFloat(key, value)
    suspend fun getFloat(key: String, default: Float = 0f): Float = preferences.getFloat(key, default)
    suspend fun putDouble(key: String, value: Double) = preferences.putDouble(key, value)
    suspend fun getDouble(key: String, default: Double = 0.0) = preferences.getDouble(key, default)
    suspend fun remove(key: String) = preferences.remove(key)
    suspend fun clear() = preferences.clear()
    suspend fun put(key: String, value: Any): Boolean = preferences.put(key, value)
    suspend fun <T : Any> get(key: String, default: T): T = preferences.get(key, default)

    // 兼容旧 Android 调用，耗时读写优先使用上方挂起入口。
    private fun <T> runSync(default: T, block: suspend () -> T): T =
        runBlocking(Dispatchers.IO) { withTimeoutOrNull(1_500) { block() } ?: default }

    fun putStringSync(key: String, value: String?): Boolean {
        return runSync(false) { putString(key, value) }
    }

    fun putIntSync(key: String, value: Int): Boolean {
        return runSync(false) { putInt(key, value) }
    }

    fun putLongSync(key: String, value: Long): Boolean {
        return runSync(false) { putLong(key, value) }
    }

    fun putBooleanSync(key: String, value: Boolean): Boolean {
        return runSync(false) { putBoolean(key, value) }
    }

    fun putFloatSync(key: String, value: Float): Boolean {
        return runSync(false) { putFloat(key, value) }
    }

    fun putDoubleSync(key: String, value: Double): Boolean {
        return runSync(false) { putDouble(key, value) }
    }

    fun getStringSync(key: String, default: String? = null): String? {
        return runSync(default) { getString(key, default) }
    }

    fun getIntSync(key: String, default: Int = 0): Int {
        return runSync(default) { getInt(key, default) }
    }

    fun getLongSync(key: String, default: Long = 0L): Long {
        return runSync(default) { getLong(key, default) }
    }

    fun getBooleanSync(key: String, default: Boolean = false): Boolean {
        return runSync(default) { getBoolean(key, default) }
    }

    fun getFloatSync(key: String, default: Float = 0f): Float {
        return runSync(default) { getFloat(key, default) }
    }

    fun getDoubleSync(key: String, default: Double = 0.0): Double {
        return runSync(default) { getDouble(key, default) }
    }

    fun removeSync(key: String): Boolean {
        return runSync(false) { remove(key) }
    }

    fun putSync(key: String, value: Any): Boolean {
        return runSync(false) { put(key, value) }
    }

    fun <T : Any> getSync(key: String, default: T): T {
        return runSync(default) { get(key, default) }
    }

}

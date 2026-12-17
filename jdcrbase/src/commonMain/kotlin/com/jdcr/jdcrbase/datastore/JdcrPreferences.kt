package com.jdcr.jdcrbase.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

internal expect fun defaultStore(): DataStore<Preferences>

/** 调用方拥有传入的 DataStore，同一个文件只能创建一个实例。 */
class JdcrPreferences(private val create: () -> DataStore<Preferences>) {
    private val store by lazy(create)

    suspend fun getDataStore(): DataStore<Preferences> = store

    private suspend fun <T> attempt(default: T, block: suspend () -> T): T = try {
        withTimeoutOrNull(5_000) { block() } ?: default
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        reportStoreError(error)
        default
    }

    private suspend inline fun <reified T : Any> read(key: Preferences.Key<T>, default: T?): T? {
        if (key.name.isBlank()) return default
        return attempt(default) {
            // Preferences 以键名寻址。旧值的实际类型可能与本次请求不一致。
            val value: Any? = store.data.first()[key]
            value as? T ?: default
        }
    }

    private suspend fun <T> write(key: Preferences.Key<T>, value: T?): Boolean {
        if (key.name.isBlank()) return false
        return attempt(false) {
            store.edit { if (value == null) it.remove(key) else it[key] = value }
            true
        }
    }

    suspend fun putString(key: String, value: String?): Boolean = write(stringPreferencesKey(key), value)
    suspend fun getString(key: String, default: String? = null): String? = read(stringPreferencesKey(key), default)

    suspend fun putInt(key: String, value: Int): Boolean = write(intPreferencesKey(key), value)
    suspend fun getInt(key: String, default: Int = 0): Int = read(intPreferencesKey(key), default) ?: default

    suspend fun putLong(key: String, value: Long): Boolean = write(longPreferencesKey(key), value)
    suspend fun getLong(key: String, default: Long = 0L): Long = read(longPreferencesKey(key), default) ?: default

    suspend fun putBoolean(key: String, value: Boolean): Boolean = write(booleanPreferencesKey(key), value)
    suspend fun getBoolean(key: String, default: Boolean = false): Boolean = read(booleanPreferencesKey(key), default) ?: default

    suspend fun putFloat(key: String, value: Float): Boolean = write(floatPreferencesKey(key), value)
    suspend fun getFloat(key: String, default: Float = 0f): Float = read(floatPreferencesKey(key), default) ?: default

    // 保持旧文件中 Double 的字符串表示。
    suspend fun putDouble(key: String, value: Double) = putString(key, value.toString())
    suspend fun getDouble(key: String, default: Double = 0.0) =
        getString(key)?.toDoubleOrNull() ?: default

    suspend fun remove(key: String) = write(stringPreferencesKey(key), null)
    suspend fun clear() = attempt(false) {
        store.edit { it.clear() }
        true
    }

    suspend fun put(key: String, value: Any): Boolean {
        return when (value) {
            is String -> putString(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is Boolean -> putBoolean(key, value)
            is Float -> putFloat(key, value)
            is Double -> putDouble(key, value)
            else -> {
                false
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun <T : Any> get(key: String, default: T): T {
        return when (default) {
            is String -> getString(key, default) as T
            is Int -> getInt(key, default) as T
            is Long -> getLong(key, default) as T
            is Boolean -> getBoolean(key, default) as T
            is Float -> getFloat(key, default) as T
            is Double -> getDouble(key, default) as T
            else -> {
                default
            }
        }
    }

}

internal expect fun reportStoreError(error: Exception)

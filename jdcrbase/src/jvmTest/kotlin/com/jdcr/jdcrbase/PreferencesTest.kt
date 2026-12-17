package com.jdcr.jdcrbase

import androidx.datastore.preferences.core.*
import com.jdcr.jdcrbase.datastore.JdcrPreferences
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.nio.file.Files
import kotlin.test.*

class PreferencesTest {
    @Test fun legacyEncodingAndReopen() = runBlocking {
        val dir = Files.createTempDirectory("jdcr-test").toFile()
        val file = dir.resolve("jdcr_base_store.preferences_pb")
        suspend fun open(block: suspend JdcrPreferences.() -> Unit) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                JdcrPreferences { PreferenceDataStoreFactory.create(scope = scope) { file } }.block()
            } finally {
                scope.coroutineContext.job.cancelAndJoin()
            }
        }
        try {
            open {
                getDataStore().edit { it[stringPreferencesKey("d")] = "2.125" }
                assertEquals(2.125, getDouble("d"))
                assertTrue(putDouble("d", 3.25))
                assertTrue(putInt("n", 5))
                assertFalse(putString(" ", "bad"))
                assertFalse(put("list", listOf(1)))
            }
            open {
                assertEquals("3.25", getDataStore().data.first()[stringPreferencesKey("d")])
                assertEquals(5, get("n", 0))
                assertEquals("fallback", getString("n", "fallback"))
                assertEquals(33L, getLong("n", 33L))
                assertEquals(7, getInt("d", 7))
                assertEquals(5, getInt("n"))
                assertTrue(remove("n"))
                assertEquals(9, getInt("n", 9))
                assertTrue(clear())
                assertNull(getString("d"))
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}

package com.sl.uptivue

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sl.uptivue.data.SettingsRepository
import com.sl.uptivue.data.SettingsSerializer
import com.sl.uptivue.data.ThemePreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SettingsStorageFailureTest {
    @Test
    fun corruptSettingsCannotBeReadOrSilentlyOverwritten() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val file = File.createTempFile("settings-fixture-", ".pb", context.cacheDir)
            val corrupt = byteArrayOf(0x0a, 0x04, 0x01)
            file.writeBytes(corrupt)
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val store =
                    DataStoreFactory.create(
                        serializer = SettingsSerializer,
                        scope = scope,
                        produceFile = { file },
                    )
                val settings = SettingsRepository(store)
                val read = runCatching { withTimeout(10_000) { settings.theme.first() } }
                assertTrue("Read must report corruption", read.exceptionOrNull() is CorruptionException)
                val write = runCatching { withTimeout(10_000) { settings.setTheme(ThemePreference.DARK) } }
                assertTrue(
                    "Update must not silently replace corruption",
                    write.exceptionOrNull() is CorruptionException,
                )
                assertArrayEquals(corrupt, file.readBytes())
            } finally {
                scope.cancel()
                file.delete()
            }
        }
}

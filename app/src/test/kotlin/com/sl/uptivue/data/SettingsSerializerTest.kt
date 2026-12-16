package com.sl.uptivue.data

import androidx.datastore.core.CorruptionException
import com.sl.uptivue.settings.AppSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class SettingsSerializerTest {
    @Test fun defaultsToSystem() {
        assertEquals(AppSettings.Theme.SYSTEM, SettingsSerializer.defaultValue.theme)
    }

    @Test fun roundTrip() =
        runBlocking {
            val expected = AppSettings.newBuilder().setTheme(AppSettings.Theme.DARK).build()
            val output = ByteArrayOutputStream()
            SettingsSerializer.writeTo(expected, output)
            assertEquals(expected, SettingsSerializer.readFrom(ByteArrayInputStream(output.toByteArray())))
        }

    @Test(expected = CorruptionException::class)
    fun invalidSettingsAreNotSilentlyReset() =
        runBlocking {
            SettingsSerializer.readFrom(ByteArrayInputStream(byteArrayOf(0x0a, 0x04, 0x01)))
            Unit
        }

    @Test fun futureEnumValueIsPreserved() =
        runBlocking {
            val unknown = AppSettings.newBuilder().setThemeValue(42).build()
            val output = ByteArrayOutputStream()
            SettingsSerializer.writeTo(unknown, output)
            val decoded = SettingsSerializer.readFrom(ByteArrayInputStream(output.toByteArray()))
            assertEquals(42, decoded.themeValue)
        }
}

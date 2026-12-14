package com.sl.uptivue.data

import androidx.datastore.core.DataStore
import com.sl.uptivue.core.resource.MonitoringIntensity
import com.sl.uptivue.settings.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonitoringSettingsTest {
    private class MemoryStore(
        initial: AppSettings,
    ) : DataStore<AppSettings> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<AppSettings> = state

        override suspend fun updateData(transform: suspend (t: AppSettings) -> AppSettings): AppSettings {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }

    @Test
    fun legacySettingsDefaultToBalancedAndUpdatesPreserveTheme() =
        runBlocking {
            val legacy = AppSettings.parseFrom(byteArrayOf(8, 2))
            val store = MemoryStore(legacy)
            val repository = SettingsRepository(store)
            assertEquals(
                UserSettings(ThemePreference.DARK, MonitoringIntensity.BALANCED),
                repository.preferences.first(),
            )
            repository.setIntensity(MonitoringIntensity.ECO)
            repository.setTheme(ThemePreference.LIGHT)
            val encoded = AppSettings.parseFrom(store.data.first().toByteArray())
            assertEquals(AppSettings.Intensity.ECO, encoded.intensity)
            assertEquals(AppSettings.Theme.LIGHT, encoded.theme)
        }

    @Test
    fun unknownIntensityIsNotSilentlyTreatedAsBalanced() =
        runBlocking {
            val unknown = AppSettings.newBuilder().setIntensityValue(99).build()
            val repository = SettingsRepository(MemoryStore(unknown))
            assertNull(repository.preferences.first())
        }
}

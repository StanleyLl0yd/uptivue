package com.sl.uptivue.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.dataStoreFile
import com.google.protobuf.InvalidProtocolBufferException
import com.sl.uptivue.core.resource.MonitoringIntensity
import com.sl.uptivue.settings.AppSettings
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.map
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemePreference { SYSTEM, LIGHT, DARK }

data class UserSettings(
    val theme: ThemePreference,
    val intensity: MonitoringIntensity,
)

object SettingsSerializer : Serializer<AppSettings> {
    override val defaultValue = AppSettings.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): AppSettings =
        try {
            AppSettings.parseFrom(input)
        } catch (error: InvalidProtocolBufferException) {
            throw CorruptionException("Invalid settings data", error)
        }

    override suspend fun writeTo(
        t: AppSettings,
        output: OutputStream,
    ) = t.writeTo(output)
}

@Module
@InstallIn(SingletonComponent::class)
object SettingsModule {
    @Provides
    @Singleton
    fun store(
        @ApplicationContext context: Context,
    ): DataStore<AppSettings> =
        DataStoreFactory.create(
            serializer = SettingsSerializer,
            produceFile = { context.dataStoreFile("settings.pb") },
        )
}

private fun AppSettings.Theme.toPreference(): ThemePreference? =
    when (this) {
        AppSettings.Theme.SYSTEM -> ThemePreference.SYSTEM
        AppSettings.Theme.LIGHT -> ThemePreference.LIGHT
        AppSettings.Theme.DARK -> ThemePreference.DARK
        else -> null
    }

private fun AppSettings.Intensity.toPreference(): MonitoringIntensity? =
    when (this) {
        AppSettings.Intensity.BALANCED -> MonitoringIntensity.BALANCED
        AppSettings.Intensity.ECO -> MonitoringIntensity.ECO
        AppSettings.Intensity.ENHANCED -> MonitoringIntensity.ENHANCED
        else -> null
    }

@Singleton
class SettingsRepository
    @Inject
    constructor(
        private val store: DataStore<AppSettings>,
    ) {
        val theme = store.data.map { it.theme.toPreference() }

        val preferences =
            store.data.map { settings ->
                val theme = settings.theme.toPreference()
                val intensity = settings.intensity.toPreference()
                if (theme == null || intensity == null) null else UserSettings(theme, intensity)
            }

        suspend fun setIntensity(intensity: MonitoringIntensity) {
            val value =
                when (intensity) {
                    MonitoringIntensity.BALANCED -> AppSettings.Intensity.BALANCED
                    MonitoringIntensity.ECO -> AppSettings.Intensity.ECO
                    MonitoringIntensity.ENHANCED -> AppSettings.Intensity.ENHANCED
                }
            store.updateData { it.toBuilder().setIntensity(value).build() }
        }

        suspend fun setTheme(theme: ThemePreference) {
            val value =
                when (theme) {
                    ThemePreference.SYSTEM -> AppSettings.Theme.SYSTEM
                    ThemePreference.LIGHT -> AppSettings.Theme.LIGHT
                    ThemePreference.DARK -> AppSettings.Theme.DARK
                }
            store.updateData { it.toBuilder().setTheme(value).build() }
        }
    }

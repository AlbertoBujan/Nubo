package com.nubo.nubo.data.local

import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first

/** Con qué empieza la clave de la previsión de cada ciudad. */
internal const val WEATHER_PREFIX = "weather_data_"

/**
 * Lleva a su propio fichero las previsiones que hasta la 1.7.3 se guardaban
 * junto a las ciudades y los ajustes.
 *
 * Se borran del viejo cuando ya están escritas en el nuevo: si se corta a
 * medias, se repite, y lo que ya hubiera en el nuevo manda.
 */
internal class WeatherCacheMigration(private val old: DataStore<Preferences>) : DataMigration<Preferences> {

    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        old.data.first().weatherNames().isNotEmpty()

    override suspend fun migrate(currentData: Preferences): Preferences {
        val previous = old.data.first()
        return currentData.toMutablePreferences().apply {
            previous.weatherNames().map(::stringPreferencesKey).forEach { key ->
                if (key !in this) previous[key]?.let { set(key, it) }
            }
        }
    }

    override suspend fun cleanUp() {
        old.edit { prefs -> prefs.weatherNames().forEach { prefs.remove(stringPreferencesKey(it)) } }
    }

    private fun Preferences.weatherNames() =
        asMap().keys.map { it.name }.filter { it.startsWith(WEATHER_PREFIX) }
}

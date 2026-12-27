package com.nubo.nubo.data.repository

import com.nubo.nubo.data.remote.GeocodingApi
import com.nubo.nubo.data.remote.MarineApi
import com.nubo.nubo.domain.landscape.Landscape
import com.nubo.nubo.domain.landscape.classifyLandscape
import com.nubo.nubo.domain.model.SavedLocation
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

interface LandscapeRepository {
    /** Paisaje que le toca al sitio, o `null` si no se ha podido averiguar. */
    suspend fun detect(location: SavedLocation): Landscape?
}

class LandscapeRepositoryImpl(
    private val geocoding: GeocodingApi,
    private val marine: MarineApi,
) : LandscapeRepository {

    // Si falla cualquiera de las dos no se clasifica a medias: el resultado se
    // guarda para siempre, y una ciudad de costa se quedaría sin mar por un corte.
    override suspend fun detect(location: SavedLocation): Landscape? {
        val lat = location.lat ?: return null
        val lon = location.lon ?: return null

        return coroutineScope {
            val place = async { runCatching { geocoding.placeFacts(location) }.getOrNull() }
            val sea = async { runCatching { marine.fetch(lat, lon) }.getOrNull() }
            val facts = place.await()
            val marineFacts = sea.await()
            if (facts == null || marineFacts == null) return@coroutineScope null

            classifyLandscape(
                // Sin id propio, los datos son del sitio con ese nombre más
                // cercano: su altitud puede ser la del valle y no la del punto.
                facts.copy(
                    elevation = if (GeocodingApi.isOwnId(location.locationId)) {
                        facts.elevation ?: marineFacts.elevation
                    } else {
                        marineFacts.elevation ?: facts.elevation
                    },
                ),
                marineFacts.seaNearby,
            )
        }
    }
}

package com.nubo.nubo.data.remote

import com.nubo.nubo.domain.geo.distanceKm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

/** Coordenadas de un punto. */
data class Coordinates(val lat: Double, val lon: Double)

/**
 * Zona de aviso de AEMET a partir de su lista de municipios.
 *
 * Solo sirve para dos cosas, ambas exclusivas de España:
 *
 * 1. Resolver la **zona de aviso** de un punto, que es lo único que permite
 *    filtrar los avisos CAP. Ver [AlertService].
 * 2. Rellenar las coordenadas de las ciudades guardadas en el formato
 *    anterior, que solo tenían el código INE.
 *
 * Los ~8.000 municipios van en la app: bajarlos de AEMET pedía una clave que
 * caduca. El fichero y su formato son los de `tools/aemet-municipios.py`. Se lee
 * la primera vez que hace falta, y se queda en memoria.
 */
class AemetZoneService(private val open: () -> InputStream) {

    /** Un municipio, con lo justo que se usa. */
    internal class Municipio(
        /** Código INE. */
        val id: String,
        val lat: Double,
        val lon: Double,
        /**
         * Zona de aviso: área (2) + provincia (2) + zona (2). Es el mismo
         * código que viaja en el `geocode` de cada aviso CAP.
         */
        val zonaAviso: String,
    )

    private val municipios: List<Municipio> by lazy { open().use { parse(it.readBytes()) } }

    /** Zona de aviso del municipio con ese código INE. */
    suspend fun zonaForIne(ineId: String): String? = forIne(ineId)?.zonaAviso

    /**
     * Zona de aviso del municipio más cercano a unas coordenadas.
     *
     * Es como se resuelve la zona de una localización que viene de
     * Open-Meteo, que no trae código INE. Las zonas de AEMET son grandes
     * —A Coruña entera son cuatro—, así que el municipio más próximo cae en
     * la misma salvo justo en el borde.
     */
    suspend fun zonaNear(lat: Double, lon: Double): String? = withContext(Dispatchers.Default) {
        nearest(municipios, lat, lon)?.zonaAviso
    }

    /** Coordenadas del municipio con ese código INE. */
    suspend fun coordinatesForIne(ineId: String): Coordinates? =
        forIne(ineId)?.let { Coordinates(it.lat, it.lon) }

    private suspend fun forIne(ineId: String): Municipio? = withContext(Dispatchers.Default) {
        municipios.firstOrNull { it.id == ineId }
    }

    private fun parse(bytes: ByteArray): List<Municipio> {
        val input = PackedReader(bytes)
        check(input.text(MAGIC.length) == MAGIC) { "Fichero de municipios desconocido" }

        val zonas = List(input.varint()) { input.text(ZONA_LENGTH) }
        var ine = 0
        var lat = 0
        var lon = 0
        return List(input.varint()) {
            ine += input.varint()
            val zona = zonas[input.varint()]
            lat += input.signed()
            lon += input.signed()
            Municipio(ine.toString().padStart(INE_LENGTH, '0'), lat / SCALE, lon / SCALE, zona)
        }
    }

    internal companion object {
        const val ASSET = "aemet_municipios.bin"
        private const val MAGIC = "NAM1"
        private const val SCALE = 10_000.0
        private const val INE_LENGTH = 5
        private const val ZONA_LENGTH = 6

        /**
         * Municipio más cercano, en kilómetros.
         *
         * No vale comparar grados: a la latitud de España uno de longitud mide
         * unas tres cuartas partes de uno de latitud, y cerca del límite entre
         * dos zonas eso elegía el municipio de la vecina.
         */
        fun nearest(municipios: List<Municipio>, lat: Double, lon: Double): Municipio? =
            municipios.minByOrNull { distanceKm(lat, lon, it.lat, it.lon) }
    }
}

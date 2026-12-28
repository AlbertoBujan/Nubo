package com.nubo.nubo.data.remote

import com.nubo.nubo.domain.geo.Outline
import java.io.InputStream

/**
 * Zonas de aviso de MeteoAlarm.
 *
 * La mayoría de los países no dan el contorno en el aviso, solo el código de la
 * zona, así que los contornos van en la app. El fichero y su formato son los de
 * `tools/meteoalarm-zones.py`.
 */
class MeteoAlarmZones(private val open: () -> InputStream) {

    private class Zone(val codes: List<String>, val outline: Outline)

    private val zonesByCountry: Map<String, List<Zone>> by lazy {
        open().use { parse(it.readBytes()) }
    }

    /**
     * Códigos de las zonas de un punto, como «TIPO:CÓDIGO».
     *
     * El tipo forma parte del código: en Lituania `LT001` es una zona como
     * EMMA_ID y otra distinta como NUTS3.
     *
     * En la costa el contorno simplificado puede dejar fuera un punto que está
     * en tierra; entonces vale la zona más cercana, si está al lado.
     */
    fun codesAt(country: String, lat: Double, lon: Double): Set<String> {
        val zones = zonesByCountry[country].orEmpty()
        val around = zones.filter { it.outline.contains(lat, lon) }
            .ifEmpty {
                listOfNotNull(
                    zones.map { it to it.outline.distanceKm(lat, lon) }
                        .filter { (_, km) -> km <= NEARBY_KM }
                        .minByOrNull { (_, km) -> km }
                        ?.first,
                )
            }
        return around.flatMapTo(mutableSetOf()) { it.codes }
    }

    private fun parse(bytes: ByteArray): Map<String, List<Zone>> {
        val input = Reader(bytes)
        check(input.ascii(MAGIC.length) == MAGIC) { "Fichero de zonas desconocido" }

        val result = mutableMapOf<String, MutableList<Zone>>()
        repeat(input.varint()) {
            val country = input.text()
            val codes = List(input.varint()) { input.text() }
            val rings = List(input.varint()) {
                var x = 0
                var y = 0
                val ring = DoubleArray(input.varint() * 2)
                for (i in ring.indices step 2) {
                    x += input.signed()
                    y += input.signed()
                    ring[i] = x / SCALE
                    ring[i + 1] = y / SCALE
                }
                ring
            }
            result.getOrPut(country) { mutableListOf() } += Zone(codes, Outline(rings))
        }
        return result
    }

    private class Reader(private val bytes: ByteArray) {
        private var position = 0

        fun varint(): Int {
            var value = 0
            var shift = 0
            while (true) {
                val byte = bytes[position++].toInt()
                value = value or ((byte and 0x7F) shl shift)
                if (byte and 0x80 == 0) return value
                shift += 7
            }
        }

        /** Zigzag: los negativos van intercalados con los positivos. */
        fun signed(): Int = varint().let { (it ushr 1) xor -(it and 1) }

        fun text(): String = ascii(varint())

        fun ascii(length: Int): String =
            String(bytes, position, length, Charsets.UTF_8).also { position += length }
    }

    companion object {
        const val ASSET = "meteoalarm_zones.bin"
        private const val MAGIC = "NMZ1"
        private const val SCALE = 1000.0
        private const val NEARBY_KM = 5.0
    }
}

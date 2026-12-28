package com.nubo.nubo.domain.geo

import kotlin.math.cos
import kotlin.math.hypot

/**
 * Contorno de una zona: uno o varios anillos, cada uno con sus puntos seguidos
 * como lon, lat, lon, lat…
 *
 * Los huecos y las zonas partidas en trozos no necesitan trato aparte: un punto
 * está dentro si cruza un número impar de lados contando todos los anillos.
 */
class Outline(private val rings: List<DoubleArray>) {

    fun contains(lat: Double, lon: Double): Boolean {
        var inside = false
        forEachSide { ax, ay, bx, by ->
            if ((ay > lat) != (by > lat) && lon < (ax - bx) * (lat - by) / (ay - by) + bx) {
                inside = !inside
            }
        }
        return inside
    }

    /** Kilómetros hasta el borde más cercano. Plano: vale para distancias cortas. */
    fun distanceKm(lat: Double, lon: Double): Double {
        val shrink = cos(Math.toRadians(lat))
        var nearest = Double.MAX_VALUE
        forEachSide { ax, ay, bx, by ->
            val dx = (bx - ax) * shrink
            val dy = by - ay
            val px = (lon - ax) * shrink
            val py = lat - ay
            val length = dx * dx + dy * dy
            val t = if (length == 0.0) 0.0 else ((px * dx + py * dy) / length).coerceIn(0.0, 1.0)
            nearest = minOf(nearest, hypot(px - t * dx, py - t * dy))
        }
        return nearest * KM_PER_DEGREE
    }

    /** Recorre los lados, incluido el que cierra cada anillo. */
    private inline fun forEachSide(action: (Double, Double, Double, Double) -> Unit) {
        for (ring in rings) {
            var j = ring.size - 2
            for (i in 0 until ring.size - 1 step 2) {
                action(ring[j], ring[j + 1], ring[i], ring[i + 1])
                j = i
            }
        }
    }

    companion object {
        private const val KM_PER_DEGREE = 111.2

        /** `<polygon>` del CAP: «lat,lon lat,lon …». `null` si no se entiende. */
        fun fromCap(polygon: String): Outline? {
            val points = polygon.trim().split(WHITESPACE).map { pair ->
                val lat = pair.substringBefore(',').toDoubleOrNull() ?: return null
                val lon = pair.substringAfter(',', "").toDoubleOrNull() ?: return null
                lon to lat
            }
            if (points.size < 3) return null
            return Outline(listOf(points.flatMap { listOf(it.first, it.second) }.toDoubleArray()))
        }

        private val WHITESPACE = Regex("\\s+")
    }
}

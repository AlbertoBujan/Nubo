package com.nubo.nubo.domain.geo

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Una coordenada con dos decimales, alrededor de un kilómetro.
 *
 * Para una previsión sobra, y así ni sale del móvil ni se guarda en él dónde
 * está exactamente quien pulsa «mi ubicación».
 */
fun coarse(degrees: Double): Double = (degrees * 100).roundToInt() / 100.0

/** Con qué empieza el identificador de una ciudad añadida con «mi ubicación». */
const val GEO_PREFIX = "geo:"

/** Identificador de una posición. */
fun geoId(lat: Double, lon: Double): String =
    "$GEO_PREFIX%.2f,%.2f".format(Locale.US, coarse(lat), coarse(lon))

/** Los identificadores de posición que haya en [text], con dos decimales. Hasta la 1.9.1 llevaban cuatro. */
fun coarseGeoIds(text: String): String =
    GEO_ID.replace(text) { geoId(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()) }

private val GEO_ID = Regex("""$GEO_PREFIX(-?\d+\.\d+),(-?\d+\.\d+)""")

package com.nubo.nubo.domain.landscape

/** Lo que rodea al sitio: decide el fondo del paisaje. */
enum class Terrain { COAST, MOUNTAIN, INLAND }

/** Lo que hay en el sitio: decide el primer plano. */
enum class Settlement { CITY, VILLAGE, WILD }

/** Un paisaje. Los dos ejes son independientes, así que salen nueve. */
data class Landscape(val terrain: Terrain, val settlement: Settlement) {

    /** Se guardan los nombres, no las posiciones, para poder añadir en medio. */
    fun toPrefsString(): String = "${terrain.name}/${settlement.name}"

    companion object {
        /** Mientras no se sabe nada del sitio: lo menos llamativo si no acierta. */
        val DEFAULT = Landscape(Terrain.INLAND, Settlement.VILLAGE)

        fun fromPrefsString(raw: String?): Landscape? {
            val parts = raw?.split('/') ?: return null
            if (parts.size != 2) return null
            return Landscape(
                Terrain.entries.firstOrNull { it.name == parts[0] } ?: return null,
                Settlement.entries.firstOrNull { it.name == parts[1] } ?: return null,
            )
        }
    }
}

/** El paisaje detectado y el elegido a mano, que manda si lo hay. */
data class LandscapeChoice(
    val detected: Landscape? = null,
    val manual: Landscape? = null,
) {
    val shown: Landscape get() = manual ?: detected ?: Landscape.DEFAULT
}

/** Lo que se sabe de un sitio; todo puede faltar. */
data class PlaceFacts(
    /** Código de GeoNames: `PPL…` es población; `AIRP`, un aeropuerto; `MT`, un monte. */
    val featureCode: String? = null,
    val population: Int? = null,
    val elevation: Double? = null,
)

/** Clasifica un sitio. Sin tipo de lugar se da por pueblo, que es lo más común. */
fun classifyLandscape(facts: PlaceFacts, seaNearby: Boolean): Landscape {
    val terrain = when {
        (facts.elevation ?: 0.0) >= MOUNTAIN_METRES -> Terrain.MOUNTAIN
        seaNearby -> Terrain.COAST
        else -> Terrain.INLAND
    }

    val code = facts.featureCode
    val population = facts.population ?: 0
    val settlement = when {
        population >= CITY_POPULATION -> Settlement.CITY
        population > 0 -> Settlement.VILLAGE
        code == null -> Settlement.VILLAGE
        // Capitales y barrios de ciudad vienen a veces sin habitantes.
        code == "PPLC" || code == "PPLA" || code == "PPLX" -> Settlement.CITY
        code.startsWith("PPL") || code.startsWith("ADM") -> Settlement.VILLAGE
        else -> Settlement.WILD
    }
    return Landscape(terrain, settlement)
}

internal const val MOUNTAIN_METRES = 1000.0
internal const val CITY_POPULATION = 50_000

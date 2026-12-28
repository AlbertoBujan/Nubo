package com.nubo.nubo.domain.landscape

/** Lo que rodea al sitio: decide el fondo del paisaje. */
enum class Terrain { COAST, MOUNTAIN, INLAND }

/**
 * Lo que hay en el sitio: decide el primer plano.
 *
 * Aislado y diez tamaños de población, de menor a mayor. Los nombres se guardan
 * en el móvil: `VILLAGE`, `TOWN`, `CITY` y `METROPOLIS` son de cuando había
 * cuatro tamaños y no se pueden renombrar.
 */
enum class Settlement {
    WILD,
    SMALL_HAMLET, MEDIUM_HAMLET, LARGE_HAMLET,
    /** Pueblo pequeño. */
    VILLAGE,
    MEDIUM_VILLAGE, LARGE_VILLAGE,
    /** Ciudad pequeña. */
    TOWN,
    MEDIUM_CITY,
    /** Ciudad grande. */
    CITY,
    /** Megalópolis. */
    METROPOLIS,
}

/** Un paisaje. Los dos ejes son independientes, así que salen treinta y tres. */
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
    /**
     * Si lo detectado es de cuando había menos tamaños de población.
     *
     * Vale mientras tanto, pero hay que volver a preguntar.
     */
    val outdated: Boolean = false,
) {
    val needsDetection: Boolean get() = detected == null || outdated

    val shown: Landscape get() = manual ?: detected ?: Landscape.DEFAULT
}

/** Lo detectado se guarda con su versión, para saber de qué reglas salió. */
fun detectedToPrefs(landscape: Landscape, outdated: Boolean): String =
    landscape.toPrefsString() + if (outdated) "" else DETECTION_VERSION

/** Lo contrario de [detectedToPrefs]: el paisaje y si se ha quedado viejo. */
fun detectedFromPrefs(raw: String?): Pair<Landscape?, Boolean> {
    val current = raw?.endsWith(DETECTION_VERSION) == true
    // Sin la versión, sea cual sea: lo de reglas viejas se sigue viendo mientras tanto.
    val landscape = Landscape.fromPrefsString(raw?.split('/')?.take(2)?.joinToString("/"))
    // Los tamaños nuevos parten todas las poblaciones; un monte sigue siendo un monte.
    return landscape to (!current && landscape != null && landscape.settlement != Settlement.WILD)
}

private const val DETECTION_VERSION = "/3"

/** Lo que se sabe de un sitio; todo puede faltar. */
data class PlaceFacts(
    /** Código de GeoNames: `PPL…` es población; `AIRP`, un aeropuerto; `MT`, un monte. */
    val featureCode: String? = null,
    val population: Int? = null,
    val elevation: Double? = null,
)

/** Clasifica un sitio. Sin datos se da por pueblo pequeño, lo menos llamativo si no acierta. */
fun classifyLandscape(facts: PlaceFacts, seaNearby: Boolean): Landscape {
    val terrain = when {
        (facts.elevation ?: 0.0) >= MOUNTAIN_METRES -> Terrain.MOUNTAIN
        seaNearby -> Terrain.COAST
        else -> Terrain.INLAND
    }

    val code = facts.featureCode
    val population = facts.population ?: 0
    val settlement = when {
        population >= METROPOLIS_POPULATION -> Settlement.METROPOLIS
        population >= CITY_POPULATION -> Settlement.CITY
        population >= MEDIUM_CITY_POPULATION -> Settlement.MEDIUM_CITY
        population >= TOWN_POPULATION -> Settlement.TOWN
        population >= LARGE_VILLAGE_POPULATION -> Settlement.LARGE_VILLAGE
        population >= MEDIUM_VILLAGE_POPULATION -> Settlement.MEDIUM_VILLAGE
        population >= VILLAGE_POPULATION -> Settlement.VILLAGE
        population >= LARGE_HAMLET_POPULATION -> Settlement.LARGE_HAMLET
        population >= MEDIUM_HAMLET_POPULATION -> Settlement.MEDIUM_HAMLET
        population > 0 -> Settlement.SMALL_HAMLET
        code == null -> Settlement.VILLAGE
        // Capitales y barrios de ciudad vienen a veces sin habitantes.
        code == "PPLC" || code == "PPLA" || code == "PPLX" -> Settlement.CITY
        // Cabeceras de municipio y municipios.
        code in MUNICIPAL_SEATS || code.startsWith("ADM") -> Settlement.VILLAGE
        // El buscador no da los habitantes de muchas parroquias.
        code.startsWith("PPL") -> Settlement.MEDIUM_HAMLET
        else -> Settlement.WILD
    }
    return Landscape(terrain, settlement)
}

internal const val MOUNTAIN_METRES = 1000.0
private val MUNICIPAL_SEATS = setOf("PPLA2", "PPLA3", "PPLA4")

/** Habitantes desde los que empieza cada tamaño. */
internal const val MEDIUM_HAMLET_POPULATION = 100
internal const val LARGE_HAMLET_POPULATION = 300
internal const val VILLAGE_POPULATION = 1_000
internal const val MEDIUM_VILLAGE_POPULATION = 5_000
internal const val LARGE_VILLAGE_POPULATION = 15_000
internal const val TOWN_POPULATION = 50_000
internal const val MEDIUM_CITY_POPULATION = 150_000
internal const val CITY_POPULATION = 500_000
internal const val METROPOLIS_POPULATION = 1_500_000

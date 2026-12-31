package com.nubo.nubo.ui.scene

import androidx.compose.ui.graphics.Color
import com.nubo.nubo.domain.landscape.Region

/** Un edificio del catálogo. Perezoso: crear los dibujos cuesta, y cada ciudad usa unos pocos. */
internal class Model(
    /** Con tejado de teja, que en la montaña es de pizarra. */
    val tiled: Boolean = false,
    /** Propio de una región, y no de los que valen en cualquiera. */
    val local: Boolean = true,
    private val source: () -> SceneArt,
) {
    val art get() = source()
}

/** Para qué hueco vale un edificio, de menor a mayor. */
internal enum class BlockKind { TOWN, BLOCK, TOWER }

/** Con qué se construye en una región. */
internal class Catalog(
    /** Casas de una, dos y tres plantas. */
    val houses: List<List<Model>>,
    private val town: List<Model>,
    private val blocks: List<Model>,
    private val towers: List<Model>,
    val church: Model,
    val chapel: Model,
    val townHall: Model,
    /** Lo que va entre dos edificios. */
    val gaps: List<SceneDecor>,
    /** Adornos de calle que solo salen aquí. */
    val street: List<SceneDecor>,
    val walls: List<Color>,
    /** Matas al pie de las fachadas. */
    val bushes: List<SceneDecor> = GREEN_BUSHES,
    /** Los árboles del paseo de las ciudades grandes. */
    val promenade: List<SceneDecor>,
    /** Lo que preside la plaza de una ciudad grande. */
    val monument: SceneDecor,
    /** Lo que se ve en el centro de una parroquia o un pueblo. */
    val heritage: SceneDecor,
) {
    fun of(kind: BlockKind) = when (kind) {
        BlockKind.TOWN -> town
        BlockKind.BLOCK -> blocks
        BlockKind.TOWER -> towers
    }
}

internal fun catalogOf(region: Region): Catalog = when (region) {
    Region.EUROPE -> EUROPE
    Region.AFRICA -> AFRICA
    Region.AMERICA -> AMERICA
    Region.ASIA -> ASIA
    Region.OCEANIA -> OCEANIA
    Region.MIDDLE_EAST -> MIDDLE_EAST
}

private fun models(vararg sources: () -> SceneArt) = sources.map { Model(source = it) }
private fun tiled(vararg sources: () -> SceneArt) = sources.map { Model(tiled = true, source = it) }

/** Los rascacielos de siempre, que se ven igual en todas partes. */
private val WORLD_TOWERS = listOf<() -> SceneArt>(
    { METRO_1 }, { METRO_2 }, { METRO_3 }, { METRO_4 }, { METRO_5 }, { METRO_6 }, { METRO_7 }, { METRO_8 },
).map { Model(local = false, source = it) }

private val GREEN_BUSHES by lazy { listOf(MATA_1, MATA_2, MATA_3, MATA_4, MATA_5, MATA_6) }

/** Donde llueve poco, las secas el doble de veces. */
private val DRY_BUSHES by lazy {
    List(2) { listOf(MATA_SECA_1, MATA_SECA_2, MATA_SECA_3) }.flatten() + listOf(MATA_1, MATA_2, MATA_5)
}
private val COMMON_GAPS by lazy { listOf(HUECO_1, HUECO_2, HUECO_3, HUECO_4, HUECO_5, HUECO_6) }

private val EUROPE by lazy {
    Catalog(
        houses = listOf(tiled({ CASA_1_A }, { CASA_1_B }), tiled({ CASA_2_A }, { CASA_2_B }), tiled({ CASA_3_A }, { CASA_3_B })),
        town = tiled({ TOWN_1 }, { TOWN_2 }, { TOWN_3 }, { TOWN_4 }, { TOWN_5 }, { TOWN_6 }, { TOWN_7 }) +
            models({ EU_TOWN_8 }, { EU_TOWN_9 }, { EU_TOWN_10 }),
        blocks = models(
            { CIUDAD_1 }, { CIUDAD_2 }, { CIUDAD_4 }, { CIUDAD_5 }, { CIUDAD_6 }, { CIUDAD_8 },
            { MEDIA_1 }, { MEDIA_2 }, { MEDIA_3 }, { MEDIA_4 }, { MEDIA_5 }, { MEDIA_6 }, { MEDIA_7 }, { MEDIA_8 },
            { EU_BLOQUE_1 }, { EU_BLOQUE_2 }, { EU_BLOQUE_3 }, { EU_BLOQUE_4 },
        ) + tiled({ CIUDAD_3 }, { CIUDAD_7 }),
        towers = models({ EU_METRO_9 }, { EU_METRO_10 }, { EU_METRO_11 }) + WORLD_TOWERS,
        church = Model { IGLESIA },
        chapel = Model { CAPILLA },
        townHall = Model { AYUNTAMIENTO },
        gaps = COMMON_GAPS + listOf(EU_HUECO_1, EU_HUECO_2, EU_HUECO_3),
        street = listOf(EU_CARRETILLA, EU_MESA, EU_FUENTE),
        promenade = listOf(PASEO_PLATANO, PASEO_PLATANO, PASEO_CIPRES),
        monument = EU_MONUMENTO,
        heritage = EU_HITO,
        walls = listOf(0xFFF6DDB5, 0xFFE9A98A, 0xFFF3E6CB, 0xFFF0C27A, 0xFF8FBFB0, 0xFFD98A73).map { Color(it) },
    )
}

private val ASIA by lazy {
    Catalog(
        houses = listOf(models({ AS_CASA_1_A }, { AS_CASA_1_B }), models({ AS_CASA_2_A }, { AS_CASA_2_B }), models({ AS_CASA_3_A }, { AS_CASA_3_B })),
        town = models({ AS_TOWN_1 }, { AS_TOWN_2 }, { AS_TOWN_3 }, { AS_TOWN_4 }, { AS_TOWN_5 }, { AS_TOWN_6 }, { AS_TOWN_7 }),
        blocks = models(
            { AS_BLOQUE_1 }, { AS_BLOQUE_2 }, { AS_BLOQUE_3 }, { AS_BLOQUE_4 }, { AS_BLOQUE_5 },
            { AS_BLOQUE_6 }, { AS_BLOQUE_7 }, { AS_BLOQUE_8 }, { AS_BLOQUE_9 },
        ),
        towers = models({ AS_METRO_1 }, { AS_METRO_2 }, { AS_METRO_3 }, { AS_METRO_4 }) + WORLD_TOWERS,
        church = Model { AS_TEMPLO },
        chapel = Model { AS_CAPILLA },
        townHall = Model { AS_AYUNTAMIENTO },
        gaps = COMMON_GAPS + listOf(AS_HUECO_1, AS_HUECO_2, AS_HUECO_3),
        street = listOf(AS_FAROL, AS_BONSAI, AS_REPARTO),
        promenade = listOf(PASEO_GINKGO),
        monument = AS_MONUMENTO,
        heritage = AS_HITO,
        walls = listOf(0xFFF3E6CB, 0xFFE8D2A6, 0xFFD98A73, 0xFFB9C7A8, 0xFFE6B08A, 0xFF9DB8B4).map { Color(it) },
    )
}

private val AFRICA by lazy {
    Catalog(
        houses = listOf(models({ AF_CASA_1_A }, { AF_CASA_1_B }), models({ AF_CASA_2_A }, { AF_CASA_2_B }), models({ AF_CASA_3_A }, { AF_CASA_3_B })),
        town = models({ AF_TOWN_1 }, { AF_TOWN_2 }, { AF_TOWN_3 }, { AF_TOWN_4 }, { AF_TOWN_5 }, { AF_TOWN_6 }, { AF_TOWN_7 }),
        blocks = models(
            { AF_BLOQUE_1 }, { AF_BLOQUE_2 }, { AF_BLOQUE_3 }, { AF_BLOQUE_4 }, { AF_BLOQUE_5 },
            { AF_BLOQUE_6 }, { AF_BLOQUE_7 }, { AF_BLOQUE_8 }, { AF_BLOQUE_9 },
        ),
        towers = models({ AF_METRO_1 }, { AF_METRO_2 }, { AF_METRO_3 }, { AF_METRO_4 }) + WORLD_TOWERS,
        church = Model { AF_TEMPLO },
        chapel = Model { AF_CAPILLA },
        townHall = Model { AF_AYUNTAMIENTO },
        gaps = COMMON_GAPS + listOf(AF_HUECO_1, AF_HUECO_2, AF_HUECO_3),
        street = listOf(AF_TINAJA, AF_CESTO, AF_PALMERITA),
        promenade = listOf(PASEO_PALMERA, PASEO_ACACIA),
        monument = AF_MONUMENTO,
        heritage = AF_HITO,
        walls = listOf(0xFFD9A066, 0xFFF0D6A4, 0xFFC98A4B, 0xFFE9B47C, 0xFFD98A73, 0xFFF3E6CB).map { Color(it) },
        bushes = DRY_BUSHES,
    )
}

private val AMERICA by lazy {
    Catalog(
        houses = listOf(models({ AM_CASA_1_A }, { AM_CASA_1_B }), models({ AM_CASA_2_A }, { AM_CASA_2_B }), models({ AM_CASA_3_A }, { AM_CASA_3_B })),
        town = models({ AM_TOWN_1 }, { AM_TOWN_2 }, { AM_TOWN_3 }, { AM_TOWN_4 }, { AM_TOWN_5 }, { AM_TOWN_6 }, { AM_TOWN_7 }),
        blocks = models(
            { AM_BLOQUE_1 }, { AM_BLOQUE_2 }, { AM_BLOQUE_3 }, { AM_BLOQUE_4 }, { AM_BLOQUE_5 },
            { AM_BLOQUE_6 }, { AM_BLOQUE_7 }, { AM_BLOQUE_8 }, { AM_BLOQUE_9 },
        ),
        towers = models({ AM_METRO_1 }, { AM_METRO_2 }, { AM_METRO_3 }, { AM_METRO_4 }) + WORLD_TOWERS,
        church = Model { AM_TEMPLO },
        chapel = Model { AM_CAPILLA },
        townHall = Model { AM_AYUNTAMIENTO },
        gaps = COMMON_GAPS + listOf(AM_HUECO_1, AM_HUECO_2, AM_HUECO_3),
        street = listOf(AM_HIDRANTE, AM_BUZON, AM_CALABAZAS),
        promenade = listOf(PASEO_PLATANO, PASEO_PLATANO, PASEO_PALMA_REAL),
        monument = AM_MONUMENTO,
        heritage = AM_HITO,
        walls = listOf(0xFFB5604A, 0xFFF3E6CB, 0xFF8FB4C4, 0xFFF0C27A, 0xFFD98A73, 0xFF9DBE9A).map { Color(it) },
    )
}

private val OCEANIA by lazy {
    Catalog(
        houses = listOf(models({ OC_CASA_1_A }, { OC_CASA_1_B }), models({ OC_CASA_2_A }, { OC_CASA_2_B }), models({ OC_CASA_3_A }, { OC_CASA_3_B })),
        town = models({ OC_TOWN_1 }, { OC_TOWN_2 }, { OC_TOWN_3 }, { OC_TOWN_4 }, { OC_TOWN_5 }, { OC_TOWN_6 }, { OC_TOWN_7 }),
        blocks = models(
            { OC_BLOQUE_1 }, { OC_BLOQUE_2 }, { OC_BLOQUE_3 }, { OC_BLOQUE_4 }, { OC_BLOQUE_5 },
            { OC_BLOQUE_6 }, { OC_BLOQUE_7 }, { OC_BLOQUE_8 }, { OC_BLOQUE_9 },
        ),
        towers = models({ OC_METRO_1 }, { OC_METRO_2 }, { OC_METRO_3 }, { OC_METRO_4 }) + WORLD_TOWERS,
        church = Model { OC_TEMPLO },
        chapel = Model { OC_CAPILLA },
        townHall = Model { OC_AYUNTAMIENTO },
        gaps = COMMON_GAPS + listOf(OC_HUECO_1, OC_HUECO_2, OC_HUECO_3),
        street = listOf(OC_HELECHO, OC_SURF, OC_FLOR),
        promenade = listOf(PASEO_EUCALIPTO, PASEO_EUCALIPTO, PASEO_PALMA_REAL),
        monument = OC_MONUMENTO,
        heritage = OC_HITO,
        walls = listOf(0xFFF3E6CB, 0xFFA9CFC8, 0xFFF6DDB5, 0xFFEBB7A0, 0xFFB7CBE0, 0xFFF2D48A).map { Color(it) },
    )
}

private val MIDDLE_EAST by lazy {
    Catalog(
        houses = listOf(models({ MO_CASA_1_A }, { MO_CASA_1_B }), models({ MO_CASA_2_A }, { MO_CASA_2_B }), models({ MO_CASA_3_A }, { MO_CASA_3_B })),
        town = models({ MO_TOWN_1 }, { MO_TOWN_2 }, { MO_TOWN_3 }, { MO_TOWN_4 }, { MO_TOWN_5 }, { MO_TOWN_6 }, { MO_TOWN_7 }),
        blocks = models(
            { MO_BLOQUE_1 }, { MO_BLOQUE_2 }, { MO_BLOQUE_3 }, { MO_BLOQUE_4 }, { MO_BLOQUE_5 },
            { MO_BLOQUE_6 }, { MO_BLOQUE_7 }, { MO_BLOQUE_8 }, { MO_BLOQUE_9 },
        ),
        towers = models({ MO_METRO_1 }, { MO_METRO_2 }, { MO_METRO_3 }, { MO_METRO_4 }) + WORLD_TOWERS,
        church = Model { MO_TEMPLO },
        chapel = Model { MO_CAPILLA },
        townHall = Model { MO_AYUNTAMIENTO },
        gaps = COMMON_GAPS + listOf(MO_HUECO_1, MO_HUECO_2, MO_HUECO_3),
        street = listOf(MO_COJINES, MO_FAROL, MO_GRANADO),
        promenade = listOf(PASEO_PALMERA, PASEO_PALMERA, PASEO_CIPRES),
        monument = MO_MONUMENTO,
        heritage = MO_HITO,
        walls = listOf(0xFFF3E6CB, 0xFFE6C9B0, 0xFFF6DDB5, 0xFFD9B59A, 0xFFC7D3CC, 0xFFE9D9C0).map { Color(it) },
        bushes = DRY_BUSHES,
    )
}

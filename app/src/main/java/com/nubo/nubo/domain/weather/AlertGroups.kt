package com.nubo.nubo.domain.weather

import com.nubo.nubo.domain.model.AlertLevel
import com.nubo.nubo.domain.model.AlertType
import com.nubo.nubo.domain.model.WeatherAlert

/**
 * Una tarjeta de la lista de avisos: un fenómeno **y un nivel**, con los
 * avisos de AEMET que la componen.
 */
data class AlertGroup(
    val type: AlertType,
    val level: AlertLevel,
    val alerts: List<WeatherAlert>,
) {
    val key: AlertKey get() = AlertKey(type, level)
}

/** Cuál es una tarjeta, aunque cambie de sitio en la lista. */
data class AlertKey(val type: AlertType, val level: AlertLevel)

/**
 * Las tarjetas de aviso, **una por fenómeno y nivel**.
 *
 * Se agrupaba solo por fenómeno, y la tarjeta se pintaba del color del peor
 * aviso que contenía. AEMET parte un mismo fenómeno en varios avisos cuando
 * cambia de nivel —costeros naranja por la mañana y amarillo por la tarde son
 * dos avisos—, así que el amarillo quedaba escondido dentro de una tarjeta
 * naranja: al desplegarla, los dos renglones de dentro no dicen el nivel en
 * ninguna parte, solo la zona, las horas y el texto. No había forma de saber
 * cuál era cuál.
 *
 * Partiéndolas por nivel, cada aviso sale con su color, su etiqueta y su
 * propia cabecera, que es lo único que distingue un naranja de un amarillo a
 * simple vista. Lo que no se parte es el fenómeno: dos avisos costeros del
 * mismo nivel para dos tramos del día siguen siendo una tarjeta, porque
 * dentro ya se distinguen por sus horas.
 *
 * El orden manda arriba lo más grave, pero ordenar **solo** por gravedad
 * separaría las dos tarjetas de un mismo fenómeno en cuanto otro se colara
 * entre ellas por nivel —costeros rojo, viento naranja, costeros naranja—, y
 * dos tarjetas iguales en sitios distintos de la lista se leen como un fallo
 * en vez de como lo que son. Así que ordena primero el **fenómeno**, por el
 * peor nivel que alcanza, y dentro de él van sus niveles de mayor a menor:
 * la tarjeta de arriba sigue siendo la más grave de todas y las del mismo
 * fenómeno quedan juntas. Los empates entre fenómenos los rompe el orden de
 * declaración de [AlertType] y no el de llegada, que haría bailar dos
 * tarjetas de un refresco a otro.
 *
 * Dentro de cada tarjeta, los avisos van por hora de comienzo: son el mismo
 * fenómeno al mismo nivel, así que lo único que los ordena es cuándo empiezan.
 */
fun alertGroups(alerts: List<WeatherAlert>): List<AlertGroup> {
    val groups = alerts
        .groupBy { it.type to it.level }
        .map { (key, group) ->
            AlertGroup(
                type = key.first,
                level = key.second,
                alerts = group.sortedWith(compareBy(nullsLast()) { it.onset }),
            )
        }

    val worstOf = groups.groupBy { it.type }
        .mapValues { (_, familia) -> familia.maxOf { it.level.severity } }

    return groups.sortedWith(
        compareByDescending<AlertGroup> { worstOf.getValue(it.type) }
            .thenBy { it.type.ordinal }
            .thenByDescending { it.level.severity },
    )
}

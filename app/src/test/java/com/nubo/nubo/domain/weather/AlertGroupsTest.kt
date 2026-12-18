package com.nubo.nubo.domain.weather

import com.nubo.nubo.domain.model.AlertLevel
import com.nubo.nubo.domain.model.AlertType
import com.nubo.nubo.domain.model.WeatherAlert
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/**
 * Las tarjetas de aviso de la cabecera.
 *
 * Lo que se fija aquí es que **el nivel se vea**: una tarjeta por fenómeno y
 * nivel, con su color. Agrupando solo por fenómeno, un costeros amarillo
 * quedaba dentro de una tarjeta naranja y al desplegarla no había forma de
 * saber cuál de los dos renglones era el naranja, porque ahí dentro solo se
 * enseñan zona, horas y texto.
 */
class AlertGroupsTest {

    private fun aviso(
        tipo: String,
        nivel: String,
        desde: LocalDateTime? = null,
    ) = WeatherAlert(
        nivel = nivel,
        event = "Aviso de $tipo de nivel $nivel",
        headline = "",
        description = "",
        instruction = "",
        areaDescription = "",
        onset = desde,
        expires = desde?.plusHours(6),
        probability = "",
    )

    private fun el(dia: Int, hora: Int) = LocalDateTime.of(2026, 12, dia, hora, 0)

    @Test
    fun `el mismo fenomeno con dos niveles son dos tarjetas`() {
        val grupos = alertGroups(
            listOf(aviso("costeros", "naranja"), aviso("costeros", "rojo")),
        )

        assertEquals(
            listOf(
                AlertType.COASTAL to AlertLevel.RED,
                AlertType.COASTAL to AlertLevel.ORANGE,
            ),
            grupos.map { it.type to it.level },
        )
    }

    @Test
    fun `el mismo fenomeno al mismo nivel sigue siendo una tarjeta`() {
        // Dos tramos de costeros naranja, mañana y tarde: dentro ya se
        // distinguen por sus horas, y partirlos sería repetir la cabecera.
        val grupos = alertGroups(
            listOf(
                aviso("costeros", "naranja", el(18, 6)),
                aviso("costeros", "naranja", el(19, 0)),
            ),
        )

        assertEquals(1, grupos.size)
        assertEquals(2, grupos.single().alerts.size)
    }

    @Test
    fun `las tarjetas de un fenomeno van juntas y la peor arriba`() {
        // El caso real de A Coruña: costeros en rojo y en naranja, y viento
        // naranja por medio. Ordenando solo por gravedad, el viento se
        // metería entre las dos de costeros.
        val grupos = alertGroups(
            listOf(
                aviso("costeros", "naranja", el(18, 6)),
                aviso("vientos", "naranja", el(19, 6)),
                aviso("costeros", "rojo", el(19, 12)),
            ),
        )

        assertEquals(
            listOf(
                AlertType.COASTAL to AlertLevel.RED,
                AlertType.COASTAL to AlertLevel.ORANGE,
                AlertType.WIND to AlertLevel.ORANGE,
            ),
            grupos.map { it.type to it.level },
        )
    }

    @Test
    fun `los empates entre fenomenos no dependen del orden de llegada`() {
        val unOrden = listOf(aviso("vientos", "amarillo"), aviso("lluvias", "amarillo"))

        assertEquals(
            alertGroups(unOrden).map { it.type },
            alertGroups(unOrden.reversed()).map { it.type },
        )
    }

    @Test
    fun `dentro de una tarjeta los avisos van por hora de comienzo`() {
        val grupos = alertGroups(
            listOf(
                aviso("costeros", "naranja", el(20, 16)),
                aviso("costeros", "naranja", el(18, 6)),
                aviso("costeros", "naranja", null),
            ),
        )

        assertEquals(
            listOf(el(18, 6), el(20, 16), null),
            grupos.single().alerts.map { it.onset },
        )
    }

    @Test
    fun `sin avisos no hay tarjetas`() {
        assertEquals(emptyList<AlertGroup>(), alertGroups(emptyList()))
    }
}

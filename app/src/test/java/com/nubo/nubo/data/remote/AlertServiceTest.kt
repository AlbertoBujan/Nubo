package com.nubo.nubo.data.remote

import com.nubo.nubo.domain.model.WeatherAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/**
 * Cubre el parseo de los avisos CAP de AEMET: uno por fichero, en varios
 * idiomas y para toda una comunidad autónoma, de donde hay que quedarse solo con
 * lo de una zona. La descarga está en [AlertDownloadTest].
 */
class AlertServiceTest {

    private val service = AlertService()

    private fun parse(vararg caps: String, zona: String = this.zona): List<WeatherAlert> =
        service.parseCapAlerts(caps.toList(), zona)!!

    /**
     * Interior de A Coruña, la zona de Curtis.
     *
     * Galicia (71) + A Coruña (15) + zona 03. La provincia tiene otras tres
     * zonas —01 Noroeste, 02 Oeste y 04 Suroeste— que son costeras.
     */
    private val zona = "711503"

    private val futuro = LocalDateTime.now().plusDays(1).toString() + "+02:00"
    private val pasado = LocalDateTime.now().minusDays(2).toString() + "+02:00"

    private fun alertXml(
        geocode: String,
        nivel: String,
        event: String = "Lluvias",
        language: String = "es-ES",
        expires: String = futuro,
        probability: String = "40%-70%",
    ) = """
        <alert xmlns="urn:oasis:names:tc:emergency:cap:1.2">
          <identifier>2.49.0.1.724.0.$geocode</identifier>
          <info>
            <language>$language</language>
            <event>$event</event>
            <onset>$futuro</onset>
            <expires>$expires</expires>
            <headline>Aviso de $event de nivel $nivel</headline>
            <description>Se esperan $event en la zona.</description>
            <instruction>Precaución.</instruction>
            <parameter><valueName>AEMET-Meteoalerta nivel</valueName><value>$nivel</value></parameter>
            <parameter><valueName>AEMET-Meteoalerta probabilidad</valueName><value>$probability</value></parameter>
            <area>
              <areaDesc>Zona costera</areaDesc>
              <geocode><valueName>AEMET-Meteoalerta zona</valueName><value>$geocode</value></geocode>
            </area>
          </info>
        </alert>
    """.trimIndent()

    @Test
    fun `extrae los avisos de todos los ficheros`() {
        val alerts = parse(
            alertXml(zona, "amarillo", event = "Lluvias"),
            alertXml(zona, "naranja", event = "Tormentas"),
        )

        assertEquals(2, alerts.size)
        assertEquals("amarillo", alerts[0].nivel)
        assertEquals("naranja", alerts[1].nivel)
    }

    @Test
    fun `descarta los avisos de otra provincia de la misma comunidad`() {
        // 7115 = A Coruña, 7127 = Lugo. Ambas están en el área 71.
        val alerts = parse(alertXml(zona, "amarillo"), alertXml("712701", "rojo"))

        assertEquals(1, alerts.size)
        assertEquals("amarillo", alerts[0].nivel)
    }

    @Test
    fun `ignora el nivel verde porque significa que no hay aviso`() {
        assertTrue(parse(alertXml(zona, "verde")).isEmpty())
    }

    @Test
    fun `se queda solo con la version en español`() {
        val alerts = parse(
            alertXml(zona, "amarillo", event = "Rain", language = "en-GB"),
            alertXml(zona, "amarillo", event = "Lluvias", language = "es-ES"),
        )

        assertEquals(1, alerts.size)
        assertEquals("Lluvias", alerts[0].event)
    }

    @Test
    fun `descarta los avisos ya caducados`() {
        assertTrue(parse(alertXml(zona, "amarillo", expires = pasado)).isEmpty())
    }

    @Test
    fun `lee nivel, probabilidad, zona y textos`() {
        val alerts = parse(alertXml(zona, "naranja"))

        assertEquals(1, alerts.size)
        val alert = alerts[0]
        assertEquals("naranja", alert.nivel)
        assertEquals("40%-70%", alert.probability)
        assertEquals("Zona costera", alert.areaDescription)
        assertEquals("Lluvias", alert.event)
        assertEquals("Precaución.", alert.instruction)
        assertTrue(alert.headline.contains("naranja"))
        assertEquals(2, alert.severity)
    }

    @Test
    fun `un fichero corrupto no invalida los demas`() {
        val alerts = parse(
            "<alert><info><language>es</language>SIN CERRAR",
            alertXml(zona, "amarillo"),
        )

        assertEquals(1, alerts.size)
        assertEquals("amarillo", alerts[0].nivel)
    }

    @Test
    fun `si no se lee ningun CAP es un fallo, y no una lista vacia`() {
        assertNull(service.parseCapAlerts(emptyList(), zona))
        assertNull(service.parseCapAlerts(listOf("no es xml", "<html></html>"), zona))
    }

    @Test
    fun `descarta los avisos de otra zona de la misma provincia`() {
        // El fallo que arrastraba la app: filtrando por el prefijo "7115"
        // entraban las cuatro zonas de A Coruña, así que a Curtis —interior—
        // le llegaban los avisos del Noroeste y del Oeste.
        val alerts = parse(
            alertXml("711501", "rojo", event = "Vientos"),
            alertXml("711502", "naranja", event = "Vientos"),
            alertXml(zona, "amarillo", event = "Lluvias"),
            alertXml("711504", "rojo", event = "Vientos"),
        )

        assertEquals(1, alerts.size)
        assertEquals("Lluvias", alerts[0].event)
        assertEquals("amarillo", alerts[0].nivel)
    }

    @Test
    fun `un municipio costero recibe los avisos de su franja de costa`() {
        // Lo que AEMET publica de verdad: el aviso costero no va a la zona
        // terrestre "711501" sino a "711501C", "Costa - Noroeste de A Coruña".
        // Con la igualdad a secas no llegaba ninguno.
        val noroeste = "711501"
        val alerts = parse(
            alertXml("${noroeste}C", "naranja", event = "Aviso de costeros de nivel naranja"),
            alertXml(noroeste, "amarillo", event = "Vientos"),
            zona = noroeste,
        )

        assertEquals(2, alerts.size)
        assertEquals("naranja", alerts[0].nivel)
        assertEquals("amarillo", alerts[1].nivel)
    }

    @Test
    fun `no recibe la franja costera de otra zona`() {
        // Curtis es interior y no tiene costa; Oeste sí, pero no la del
        // Noroeste. Las dos tienen que seguir sin ver ese aviso.
        val body = alertXml("711501C", "naranja", event = "Costeros")

        assertTrue(parse(body).isEmpty())
        assertTrue(parse(body, zona = "711502").isEmpty())
    }

    @Test
    fun `no confunde una zona con otra que empiece igual`() {
        // Igualdad, no prefijo: "7115" ya no debe casar con "711503".
        assertTrue(parse(alertXml(zona, "amarillo"), zona = "7115").isEmpty())
    }
}

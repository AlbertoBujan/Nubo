package com.nubo.nubo.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.zip.GZIPInputStream

/** El lector de `.tar.gz`, con un archivo real de AEMET entero y estropeado. */
class TarGzTest {

    private val limit = 1024 * 1024

    /** El tar real sin comprimir: 256.000 bytes. */
    private val tar = GZIPInputStream(AemetFixtures.galicia.inputStream()).use { it.readBytes() }

    private fun read(tar: ByteArray) = TarGz.read(gzip(tar), limit)

    private fun assertFails(bytes: ByteArray, maxBytes: Int = limit) {
        assertThrows(IOException::class.java) { TarGz.read(bytes, maxBytes) }
    }

    @Test
    fun `saca entero cada fichero`() {
        val files = TarGz.read(AemetFixtures.galicia, limit).map { String(it) }

        assertEquals(12, files.size)
        assertTrue(files.all { it.startsWith("<?xml") && it.trimEnd().endsWith("</alert>") })
    }

    @Test
    fun `un archivo cortado es un fallo, se corte donde se corte`() {
        val whole = AemetFixtures.galicia
        (0 until whole.size step 97).forEach { assertFails(whole.copyOf(it)) }
        assertFails(whole.copyOf(whole.size - 1))
    }

    @Test
    fun `un byte cambiado es un fallo`() {
        val damaged = AemetFixtures.galicia.copyOf()
        damaged[damaged.size / 2]++
        assertFails(damaged)
    }

    @Test
    fun `una pagina de error no es un archivo`() {
        assertFails("<html>Mantenimiento</html>".toByteArray())
    }

    @Test
    fun `un tar al que le faltan ficheros es un fallo aunque el gzip este bien`() {
        // El primero ocupa la cabecera y 54 bloques: justo ahí empieza el segundo.
        val second = 512 + 54 * 512
        assertEquals("Z_CAP", String(tar, second, 5))

        assertFails(gzip(tar.copyOf(second)))
        assertFails(gzip(tar.copyOf(second - 512)))
    }

    @Test
    fun `una cabecera estropeada es un fallo`() {
        assertFails(gzip(tar.copyOf().also { it[0] = 'X'.code.toByte() }))
    }

    @Test
    fun `no descomprime mas de lo permitido`() {
        assertFails(AemetFixtures.galicia, maxBytes = tar.size - 1)
        assertEquals(12, TarGz.read(AemetFixtures.galicia, tar.size).size)
    }

    @Test
    fun `se salta lo que no es un fichero`() {
        // La primera entrada pasa a ser una carpeta (tipo 5), con su suma al día.
        val folder = tar.copyOf()
        folder[156] = '5'.code.toByte()
        val sum = (0 until 512).sumOf { if (it in 148..155) 32 else folder[it].toInt() and 0xFF }
        "%06o\u0000 ".format(sum).toByteArray().copyInto(folder, 148)

        assertEquals(11, read(folder).size)
    }

    @Test
    fun `un tar vacio no tiene ficheros`() {
        assertTrue(read(ByteArray(1024)).isEmpty())
    }
}

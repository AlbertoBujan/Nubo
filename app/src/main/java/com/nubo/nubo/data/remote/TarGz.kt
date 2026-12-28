package com.nubo.nubo.data.remote

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream

/**
 * Lo justo para leer un `.tar.gz` pequeño: Java descomprime el gzip, pero no
 * entiende el tar.
 *
 * Un archivo cortado o dañado da [IOException], nunca una parte de su
 * contenido: el gzip se lee entero, que es cuando se comprueba su suma, y al
 * tar se le exige su marca de final.
 */
internal object TarGz {

    /** Contenido de cada fichero del archivo, en su orden. */
    fun read(bytes: ByteArray, maxBytes: Int): List<ByteArray> = entries(gunzip(bytes, maxBytes))

    /** El tope es de lo descomprimido: unos pocos KB pueden dar gigas. */
    private fun gunzip(bytes: ByteArray, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(bytes)).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (out.size() + read > maxBytes) throw IOException("Archivo demasiado grande")
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
    }

    /** Cada fichero es una cabecera de un bloque y su contenido, relleno hasta otro. */
    private fun entries(tar: ByteArray): List<ByteArray> {
        val files = mutableListOf<ByteArray>()
        var header = 0
        while (header + BLOCK <= tar.size) {
            // Un bloque a cero cierra el archivo.
            if ((header until header + BLOCK).all { tar[it] == ZERO }) return files

            if (octal(tar, header + CHECKSUM_AT, CHECKSUM_LENGTH) != checksum(tar, header).toLong()) {
                throw IOException("Cabecera de tar dañada")
            }
            val size = octal(tar, header + SIZE_AT, SIZE_LENGTH)
            val start = header + BLOCK
            if (size > tar.size - start) throw IOException("Tar cortado")

            // Los demás tipos son carpetas, enlaces o metadatos.
            val type = tar[header + TYPE_AT]
            if (type == REGULAR || type == ZERO) {
                files += tar.copyOfRange(start, start + size.toInt())
            }
            header = start + (size.toInt() + BLOCK - 1) / BLOCK * BLOCK
        }
        throw IOException("Tar sin final")
    }

    /** Suma de la cabecera, contando como espacios el hueco de la propia suma. */
    private fun checksum(tar: ByteArray, header: Int): Int {
        val own = header + CHECKSUM_AT until header + CHECKSUM_AT + CHECKSUM_LENGTH
        return (header until header + BLOCK).sumOf {
            if (it in own) ' '.code else tar[it].toInt() and 0xFF
        }
    }

    /** Los números van en octal, como texto. */
    private fun octal(tar: ByteArray, offset: Int, length: Int): Long =
        String(tar, offset, length, Charsets.ISO_8859_1)
            .trim(' ', '\u0000')
            .toLongOrNull(radix = 8)
            ?.takeIf { it >= 0 }
            ?: throw IOException("Número ilegible en la cabecera del tar")

    private const val BLOCK = 512
    private const val SIZE_AT = 124
    private const val SIZE_LENGTH = 12
    private const val CHECKSUM_AT = 148
    private const val CHECKSUM_LENGTH = 8
    private const val TYPE_AT = 156
    private const val ZERO: Byte = 0
    private const val REGULAR = '0'.code.toByte()
}

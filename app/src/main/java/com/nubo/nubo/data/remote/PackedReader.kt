package com.nubo.nubo.data.remote

/** Lee los ficheros compactos que generan los scripts de `tools/`. */
internal class PackedReader(private val bytes: ByteArray) {
    private var position = 0

    fun varint(): Int {
        var value = 0
        var shift = 0
        while (true) {
            val byte = bytes[position++].toInt()
            value = value or ((byte and 0x7F) shl shift)
            if (byte and 0x80 == 0) return value
            shift += 7
        }
    }

    /** Zigzag: los negativos van intercalados con los positivos. */
    fun signed(): Int = varint().let { (it ushr 1) xor -(it and 1) }

    /** Texto precedido de su longitud. */
    fun text(): String = text(varint())

    fun text(length: Int): String =
        String(bytes, position, length, Charsets.UTF_8).also { position += length }
}

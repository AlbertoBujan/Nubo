package com.nubo.nubo.data

import kotlinx.coroutines.CancellationException

/**
 * El resultado de [block], o `null` si falla.
 *
 * Es el `runCatching` del código suspendido: aquel se traga también la
 * cancelación, y una tarea ya cancelada seguía adelante como si solo hubiera fallado.
 */
internal inline fun <T> orNull(block: () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

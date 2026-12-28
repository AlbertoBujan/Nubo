package com.nubo.nubo.data.remote

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Una descarga que varias ciudades necesitan a la vez, hecha una sola vez.
 *
 * Quien llega mientras está en marcha espera a esa misma, y lo descargado sirve
 * durante [keepMillis]. Un fallo también se recuerda, unos segundos: sin eso,
 * varias ciudades en serie repetirían una tras otra la misma espera inútil.
 *
 * Corre en su propio ámbito: si quien la pidió se cansa de esperar, sigue y
 * queda lista para el siguiente. Por eso lleva su propio tope de tiempo.
 */
internal class SharedFetch<T : Any>(
    private val keepMillis: Long,
    private val limitMillis: Long = LIMIT_MILLIS,
    private val scope: CoroutineScope = backgroundScope,
    // Cuenta también con el móvil dormido, y no depende de su hora.
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val fetch: suspend () -> T?,
) {
    private class Outcome<T>(val value: T?, val finishedAt: Long)

    private var last: Deferred<Outcome<T>>? = null

    /** Cómo acabó [last]; no dice nada mientras siga en marcha. */
    @Volatile
    private var outcome: Outcome<T>? = null

    /** Lo descargado, o `null` si no se ha podido. */
    suspend fun get(): T? = current().await().value

    @Synchronized
    private fun current(): Deferred<Outcome<T>> {
        last?.takeIf { it.isActive || outcome.isFresh() }?.let { return it }

        return scope.async {
            val value = try {
                withTimeoutOrNull(limitMillis) { fetch() }
            } catch (_: Exception) {
                null
            }
            Outcome(value, clock()).also { outcome = it }
        }.also { last = it }
    }

    private fun Outcome<T>?.isFresh(): Boolean {
        if (this == null) return false
        val keep = if (value != null) keepMillis else FAILURE_MILLIS
        return clock() - finishedAt < keep
    }

    companion object {
        const val LIMIT_MILLIS = 60_000L

        /** Cuánto se da por bueno un fallo antes de volver a preguntar. */
        const val FAILURE_MILLIS = 15_000L

        private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

package com.nubo.nubo.data.remote

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.nio.charset.Charset
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Respuesta cruda, ya leída a memoria para poder reintentar sin fugas. */
data class HttpResult(
    val code: Int,
    val bytes: ByteArray,
    /** Lo que el servidor pide esperar antes de insistir, si lo dice. */
    val retryAfterMillis: Long? = null,
) {
    val isSuccess: Boolean get() = code in 200..299

    /** El cuerpo como texto. Ver la función [decodeText] de este fichero. */
    fun decodeText(): String = decodeText(bytes)

    override fun equals(other: Any?): Boolean =
        other is HttpResult && other.code == code && other.bytes.contentEquals(bytes)

    override fun hashCode(): Int = 31 * code + bytes.contentHashCode()
}

/**
 * Decodifica como UTF-8 y, si el contenido no es válido, reintenta en
 * ISO-8859-1. AEMET sirve algunos payloads en latin1 y otros en UTF-8 sin
 * declararlo de forma fiable.
 */
internal fun decodeText(bytes: ByteArray): String {
    val utf8 = String(bytes, Charsets.UTF_8)
    // El carácter de reemplazo delata que no era UTF-8 válido.
    return if (utf8.contains('�')) {
        String(bytes, Charset.forName("ISO-8859-1"))
    } else {
        utf8
    }
}

/**
 * Cliente HTTP con reintentos y espera creciente.
 *
 * Reintenta ante error de red, ante 429 (AEMET limita por minuto) y ante un
 * servidor caído un momento (502, 503 y 504), doblando la espera en cada
 * intento. Los demás 4xx no se reintentan: no van a cambiar por insistir. El 500
 * tampoco: es un error del propio servicio, no una caída de un momento.
 *
 * Si el servidor manda `Retry-After` se respeta: se espera lo que pide o, si es
 * más de [MAX_RETRY_AFTER_MILLIS], se devuelve la respuesta sin insistir y ese
 * servidor queda en pausa: hasta que pase el plazo se contesta lo mismo sin red.
 *
 * Cancelar la corrutina corta la petición en curso, que es lo que permite poner
 * un tope de tiempo desde fuera.
 */
class HttpClient(
    private val client: OkHttpClient = defaultClient,
    private val maxRetries: Int = 3,
    private val initialBackoffMillis: Long = 500,
    private val pause: suspend (Long) -> Unit = { delay(it) },
    // Cuenta también con el móvil dormido, y no depende de su hora.
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    /** Respuesta con la que cada servidor pidió una espera larga, y hasta cuándo. */
    private val paused = ConcurrentHashMap<String, Pause>()

    private class Pause(val code: Int, val until: Long)

    /** Lo que contestaría un servidor que ha pedido que no se le insista aún. */
    private fun pausedAnswer(host: String): HttpResult? {
        val pause = paused[host] ?: return null
        val left = pause.until - clock()
        if (left > 0) return HttpResult(pause.code, ByteArray(0), left)
        paused.remove(host)
        return null
    }

    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
        timeoutSeconds: Long = 10,
        /** Un solo intento, que si falla no deja el servidor en pausa para los demás. */
        optional: Boolean = false,
    ): HttpResult = withContext(Dispatchers.IO) {
        var backoff = initialBackoffMillis
        var lastError: IOException? = null

        val call = client.newBuilder()
            .callTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .connectTimeout(timeoutSeconds, TimeUnit.SECONDS)
            .build()

        val host = url.toHttpUrlOrNull()?.host.orEmpty()

        val retries = if (optional) 0 else maxRetries
        for (attempt in 0..retries) {
            pausedAnswer(host)?.let { return@withContext it }
            var wait = backoff
            try {
                val request = Request.Builder()
                    .url(url)
                    .apply { headers.forEach { (k, v) -> header(k, v) } }
                    .build()

                val result = call.newCall(request).await()
                if (optional || result.code !in RETRYABLE) return@withContext result

                result.retryAfterMillis?.let {
                    if (it > MAX_RETRY_AFTER_MILLIS) {
                        val until = clock() + minOf(it, MAX_PAUSE_MILLIS)
                        paused[host] = Pause(result.code, until)
                        return@withContext result
                    }
                    wait = maxOf(wait, it)
                }
                if (attempt == retries) return@withContext result
            } catch (e: IOException) {
                lastError = e
                if (attempt == retries) throw e
            }

            pause(wait)
            backoff *= 2
        }

        throw lastError ?: IOException("Error de red persistente en $url")
    }

    private suspend fun Call.await(): HttpResult = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val result = try {
                    response.use {
                        HttpResult(
                            code = it.code,
                            bytes = it.body?.bytes() ?: ByteArray(0),
                            retryAfterMillis = parseRetryAfter(it.header("Retry-After")),
                        )
                    }
                } catch (e: IOException) {
                    onFailure(call, e)
                    return
                }
                if (continuation.isActive) continuation.resume(result)
            }
        })
    }

    companion object {
        /** Más que esto no se espera: quien llama tiene su propio tope. */
        const val MAX_RETRY_AFTER_MILLIS = 10_000L

        /** Tope de esa pausa, por si el servidor pide un disparate. */
        const val MAX_PAUSE_MILLIS = 10 * 60_000L

        private val RETRYABLE = setOf(429, 502, 503, 504)

        /** `Retry-After` viene en segundos o como fecha HTTP. */
        internal fun parseRetryAfter(header: String?, now: Instant = Instant.now()): Long? {
            val value = header?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            value.toLongOrNull()?.let { seconds ->
                return if (seconds in 0..MAX_SECONDS) seconds * 1000 else null
            }
            return runCatching {
                val date = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME)
                Duration.between(now, date.toInstant()).toMillis().coerceAtLeast(0)
            }.getOrNull()
        }

        /** Un día: por encima no es una espera, es un valor sin sentido. */
        private const val MAX_SECONDS = 86_400L

        private val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                // Por defecto son 5 por servidor: con más ciudades, unas
                // gastarían su tiempo haciendo cola detrás de las otras.
                .dispatcher(Dispatcher().apply { maxRequestsPerHost = 20 })
                .retryOnConnectionFailure(true)
                .build()
        }
    }
}

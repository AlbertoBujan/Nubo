package com.nubo.nubo.data.remote

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Instant

/** Cuándo insiste el cliente, cuánto espera y si se le puede cortar. */
class HttpClientTest {

    private lateinit var server: MockWebServer
    private val waits = mutableListOf<Long>()
    private var now = 0L

    @Before
    fun arrancaServidor() {
        server = MockWebServer().also { it.start() }
    }

    @After
    fun paraServidor() {
        server.shutdown()
    }

    private fun client(maxRetries: Int = 3) =
        HttpClient(maxRetries = maxRetries, pause = { waits += it }, clock = { now })

    private fun answer(code: Int, retryAfter: String? = null) {
        server.enqueue(
            MockResponse().setResponseCode(code)
                .apply { retryAfter?.let { setHeader("Retry-After", it) } },
        )
    }

    private fun get(client: HttpClient = client(), timeoutSeconds: Long = 10) = runBlocking {
        client.get(server.url("/").toString(), timeoutSeconds = timeoutSeconds)
    }

    @Test
    fun `un 429 espera lo que pide Retry-After`() {
        answer(429, retryAfter = "4")
        answer(200)

        assertEquals(200, get().code)
        assertEquals(listOf(4_000L), waits)
    }

    @Test
    fun `un Retry-After largo no se espera ni se incumple`() {
        answer(429, retryAfter = "60")

        assertEquals(429, get().code)
        assertEquals(1, server.requestCount)
        assertEquals(emptyList<Long>(), waits)
    }

    @Test
    fun `una espera larga vale tambien para las llamadas siguientes`() {
        answer(429, retryAfter = "60")
        answer(200)
        val client = client()

        get(client)
        now = 59_999
        assertEquals(429, get(client).code)
        assertEquals(1, server.requestCount)

        now = 60_000
        assertEquals(200, get(client).code)
    }

    @Test
    fun `una llamada prescindible ni insiste ni frena a las demas`() = runBlocking {
        answer(503, retryAfter = "60")
        answer(200)
        val client = client()

        assertEquals(503, client.get(server.url("/").toString(), optional = true).code)
        assertEquals(1, server.requestCount)
        assertEquals(200, get(client).code)
    }

    @Test
    fun `sin Retry-After la espera se dobla`() {
        repeat(3) { answer(429) }
        answer(200)

        assertEquals(200, get().code)
        assertEquals(listOf(500L, 1_000L, 2_000L), waits)
    }

    @Test
    fun `un 503 se reintenta y, si sigue, se devuelve`() {
        repeat(4) { answer(503) }

        assertEquals(503, get().code)
        assertEquals(4, server.requestCount)
    }

    @Test
    fun `un 500 y un 404 no se reintentan`() {
        answer(500)
        answer(404)

        assertEquals(500, get().code)
        assertEquals(404, get().code)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `un servidor mudo agota el tiempo, se reintenta y acaba en error`() {
        repeat(2) { server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)) }

        assertThrows(IOException::class.java) { get(client(maxRetries = 1), timeoutSeconds = 1) }
        assertEquals(1, waits.size)
    }

    @Test
    fun `un tope puesto desde fuera corta la peticion en curso`() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val start = System.nanoTime()

        val result = runBlocking {
            withTimeoutOrNull(200) { client().get(server.url("/").toString(), timeoutSeconds = 30) }
        }

        assertNull(result)
        assertTrue(System.nanoTime() - start < 10_000_000_000)
    }

    @Test
    fun `Retry-After se lee en segundos y como fecha`() {
        val now = Instant.parse("2026-12-28T10:00:00Z")

        assertEquals(7_000L, HttpClient.parseRetryAfter("7", now))
        assertEquals(30_000L, HttpClient.parseRetryAfter("Mon, 28 Dec 2026 10:00:30 GMT", now))
        assertEquals(0L, HttpClient.parseRetryAfter("Mon, 28 Dec 2026 09:00:00 GMT", now))
        assertNull(HttpClient.parseRetryAfter("pronto", now))
        assertNull(HttpClient.parseRetryAfter("-1", now))
        assertNull(HttpClient.parseRetryAfter(null, now))
    }
}

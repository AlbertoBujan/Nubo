package com.nubo.nubo.data.remote

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SharedFetchTest {

    private var downloads = 0
    private var now = 0L

    private fun TestScope.shared(fetch: suspend () -> String?) = SharedFetch(
        keepMillis = 60_000,
        scope = backgroundScope,
        clock = { now },
    ) {
        downloads++
        fetch()
    }

    @Test
    fun `quien llega durante la descarga espera a la misma`() = runTest {
        val gate = CompletableDeferred<String>()
        val shared = shared { gate.await() }

        val callers = List(3) { async { shared.get() } }
        testScheduler.runCurrent()
        gate.complete("avisos")

        assertEquals(List(3) { "avisos" }, callers.awaitAll())
        assertEquals(1, downloads)
    }

    @Test
    fun `lo descargado sirve hasta que caduca`() = runTest {
        val shared = shared { "avisos" }

        shared.get()
        now = 59_999
        shared.get()
        assertEquals(1, downloads)

        now = 60_000
        shared.get()
        assertEquals(2, downloads)
    }

    @Test
    fun `un fallo se recuerda unos segundos y luego se reintenta`() = runTest {
        var answer: String? = null
        val shared = shared { answer ?: throw IOException("sin red") }

        assertNull(shared.get())
        assertNull(shared.get())
        assertEquals(1, downloads)

        answer = "avisos"
        now = SharedFetch.FAILURE_MILLIS
        assertEquals("avisos", shared.get())
    }

    @Test
    fun `si quien la pidio se cansa, la descarga sigue y sirve al siguiente`() = runTest {
        val gate = CompletableDeferred<String>()
        val shared = shared { gate.await() }

        assertNull(withTimeoutOrNull(1_000) { shared.get() })
        gate.complete("avisos")

        assertEquals("avisos", shared.get())
        assertEquals(1, downloads)
    }

    @Test
    fun `una descarga que no acaba nunca se corta`() = runTest {
        val shared = shared { awaitCancellation() }

        assertNull(shared.get())
        assertEquals(SharedFetch.LIMIT_MILLIS, currentTime)
    }
}

package com.nubo.nubo.data.remote

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockWebServer
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/**
 * Lo que publicaba AEMET en su web el 28-12-2026.
 *
 * Galicia (71) tenía dos avisos costeros amarillos para el día 30, en `711501C`
 * y `712701C`. Madrid (72) no tenía ninguno: todo en verde.
 */
object AemetFixtures {
    val galiciaRss = resource("CAP_AFAC71_RSS.xml")
    val galicia = resource("AFAC71.tar.gz")
    val madrid = resource("AFAC72.tar.gz")

    private fun resource(name: String): ByteArray =
        checkNotNull(javaClass.getResourceAsStream("/aemet/$name")) { name }.use { it.readBytes() }
}

fun gzip(bytes: ByteArray): ByteArray = ByteArrayOutputStream()
    .also { out -> GZIPOutputStream(out).use { it.write(bytes) } }
    .toByteArray()

/** Cliente que manda cualquier petición a este servidor, conservando la ruta. */
fun MockWebServer.catchAllClient(): HttpClient {
    val target = url("/")
    return HttpClient(
        client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url.newBuilder()
                .scheme("http").host(target.host).port(target.port).build()
            chain.proceed(chain.request().newBuilder().url(url).build())
        }.build(),
    )
}

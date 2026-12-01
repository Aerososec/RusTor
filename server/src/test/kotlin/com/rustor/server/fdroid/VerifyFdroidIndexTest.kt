package com.rustor.server.fdroid

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class VerifyFdroidIndexTest {
    @Test
    fun `does not request the index after receiving an unsigned entry`() {
        val archive = ByteArrayOutputStream()
        JarOutputStream(archive).use { jar ->
            jar.putNextEntry(JarEntry("entry.json"))
            jar.write("{}".encodeToByteArray())
            jar.closeEntry()
        }

        val requestedUrls = mutableListOf<String>()
        val engine = MockEngine { request ->
            requestedUrls.add(request.url.toString())
            respond(archive.toByteArray(), HttpStatusCode.OK)
        }

        runBlocking {
            HttpClient(engine).use { client ->
                assertFailsWith<SecurityException> {
                    verifyRemoteIndex(client)
                }
            }
        }

        assertEquals(listOf("https://f-droid.org/repo/entry.jar"), requestedUrls)
    }
}

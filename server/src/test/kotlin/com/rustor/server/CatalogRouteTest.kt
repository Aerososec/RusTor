package com.rustor.server

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogRouteTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun `catalog returns 503 before first publication`() = testApplication {
        application {
            catalogModule(directory.resolve("catalog.json"))
        }

        val response = client.get("/api/v1/catalog")

        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
    }

    @Test
    fun `catalog serves published JSON without changing its contents`() = testApplication {
        val catalogFile = directory.resolve("catalog.json")
        val json = """
            {
              "categories": [{"id": "tools", "title": "Инструменты"}],
              "apps": [],
              "popularAppIds": []
            }
        """.trimIndent()
        Files.writeString(catalogFile, json)

        application {
            catalogModule(catalogFile)
        }

        val response = client.get("/api/v1/catalog")

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(ContentType.Application.Json, response.contentType()?.withoutParameters())
        assertEquals(json, response.bodyAsText())
    }
}

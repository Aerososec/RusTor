package com.rustor.server.catalog

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogSerializationTest {
    @Test
    fun `published catalog preserves Android field names and screenshot order`() {
        val fixture = """
            {
              "categories": [{"id": "tools", "title": "Инструменты"}],
              "apps": [{
                "packageName": "example.test",
                "name": "Тестовое приложение",
                "developer": "Test",
                "categoryId": "tools",
                "ageRating": "0+",
                "iconUrl": "https://example.org/icon.png",
                "summary": "Краткое описание",
                "description": "Полное описание",
                "screenshots": [
                  "https://example.org/second.png",
                  "https://example.org/first.png"
                ],
                "apkUrl": "https://example.org/app.apk"
              }],
              "popularAppIds": []
            }
        """.trimIndent()

        val catalog = Json.decodeFromString<CatalogDto>(fixture)
        val published = Json.encodeToString(catalog)

        assertEquals(Json.parseToJsonElement(fixture), Json.parseToJsonElement(published))
    }
}

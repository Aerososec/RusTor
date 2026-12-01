package com.rustor.server.fdroid

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FdroidMetadataTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `reads textual metadata and selects a language for each field`() {
        val metadata = json.decodeFromString<FdroidMetadata>(
            """
            {
              "name": {"en-US": "Clock", "ru-RU": "Часы"},
              "summary": {"ru": "  ", "en-US": "A simple clock"},
              "description": {"ru": "Описание", "ru-RU": "Региональное описание"},
              "authorName": "Test Developer",
              "categories": ["System"],
              "lastUpdated": 1700000000000
            }
            """.trimIndent(),
        )

        assertEquals("Часы", selectLocalizedText(metadata.name))
        assertEquals("A simple clock", selectLocalizedText(metadata.summary))
        assertEquals("Описание", selectLocalizedText(metadata.description))
        assertEquals("Test Developer", metadata.authorName)
        assertEquals(listOf("System"), metadata.categories)
    }

    @Test
    fun `keeps missing author and missing translations distinguishable`() {
        val metadata = json.decodeFromString<FdroidMetadata>(
            """{"name":{"de":"Uhr"},"summary":null}""",
        )

        assertNull(metadata.authorName)
        assertNull(selectLocalizedText(metadata.name))
        assertNull(selectLocalizedText(metadata.summary))
        assertNull(selectLocalizedText(metadata.description))
    }

    @Test
    fun `regional fallback is independent of index key order`() {
        val first = linkedMapOf("en-US" to "US text", "en-GB" to "GB text")
        val reversed = linkedMapOf("en-GB" to "GB text", "en-US" to "US text")

        assertEquals("GB text", selectLocalizedText(first))
        assertEquals("GB text", selectLocalizedText(reversed))
    }
}

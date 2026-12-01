package com.rustor.server.catalog

import com.rustor.server.fdroid.CategoryRule
import com.rustor.server.fdroid.FdroidIndex
import com.rustor.server.fdroid.FdroidMetadata
import com.rustor.server.fdroid.loadCategoryRules
import com.rustor.server.fdroid.matchCategory
import com.rustor.server.fdroid.toCandidate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatalogCandidateTest {
    @Test
    fun `first matching rule wins regardless of source category order`() {
        val rules = listOf(
            CategoryRule("games", listOf("Games")),
            CategoryRule("tools", listOf("System")),
        )

        assertEquals("games", matchCategory(listOf("System", "Games"), rules))
        assertEquals("games", matchCategory(listOf("Games", "System"), rules))
    }

    @Test
    fun `packaged rules map public transport and keep unrelated tags unassigned`() {
        val rules = loadCategoryRules()

        assertEquals("transport", matchCategory(listOf("Public Transport"), rules))
        assertNull(matchCategory(listOf("Navigation"), rules))
        assertNull(matchCategory(emptyList(), rules))
    }

    @Test
    fun `incomplete package remains available for editorial additions`() {
        val entry = FdroidIndex.Package(
            metadata = FdroidMetadata(
                name = mapOf("ru" to "Часы"),
                authorName = "   ",
                categories = listOf("Unmapped"),
            ),
        )

        val candidate = entry.toCandidate("org.example.clock", loadCategoryRules())

        assertEquals("org.example.clock", candidate.packageName)
        assertEquals("Часы", candidate.name)
        assertNull(candidate.developer)
        assertNull(candidate.categoryId)
        assertNull(candidate.apkUrl)
        assertTrue(candidate.screenshots.isEmpty())
    }

    @Test
    fun `packaged rules map puzzle games before system tools`() {
        val rules = loadCategoryRules()

        assertEquals("games", matchCategory(listOf("System", "Puzzle Game"), rules))
    }
}

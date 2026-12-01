package com.rustor.server.fdroid

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class EditorialOverrideTest {
    private val candidate = FdroidIndex.Package(
        metadata = FdroidMetadata(categories = listOf("System")),
    ).toCandidate(
        packageName = "org.example.app",
        rules = listOf(CategoryRule("tools", listOf("System"))),
    )

    @Test
    fun `rating alone preserves the imported category`() {
        val entry = EditorialOverride(
            sourceUrl = "https://example.org/app",
            ageRating = "6+",
        )

        val updated = candidate.applyEditorialOverride(entry)

        assertEquals("tools", updated.categoryId)
        assertEquals("6+", updated.ageRating)
        assertNull(candidate.ageRating)
    }

    @Test
    fun `packaged override applies only to the matching package`() {
        val overrides = loadEditorialOverrides()
        val organicMaps = candidate.copy(packageName = "app.organicmaps")

        val updated = organicMaps.applyEditorialOverride(overrides[organicMaps.packageName])

        assertEquals("transport", updated.categoryId)
        assertEquals("0+", updated.ageRating)
        assertSame(candidate, candidate.applyEditorialOverride(overrides[candidate.packageName]))
    }

    @Test
    fun `completeness report reflects editorial additions`() {
        val organicMaps = candidate.copy(
            packageName = "app.organicmaps",
            name = "Organic Maps",
            developer = " ",
            categoryId = null,
            summary = "Test summary",
            description = "Test description",
            iconUrl = "https://example.org/icon.png",
            screenshots = listOf("https://example.org/screen.png"),
            apkUrl = "https://example.org/app.apk",
        )

        assertEquals(listOf("developer", "categoryId", "ageRating"), organicMaps.missingFields())

        val override = loadEditorialOverrides().getValue(organicMaps.packageName)
        val updated = organicMaps.applyEditorialOverride(override)

        assertNull(organicMaps.toAppDtoOrNull())
        assertEquals(emptyList<String>(), updated.missingFields())

        val card = requireNotNull(updated.toAppDtoOrNull())
        assertEquals("app.organicmaps", card.packageName)
        assertEquals("Organic Maps", card.developer)
        assertEquals("transport", card.categoryId)
        assertEquals("0+", card.ageRating)
    }
}

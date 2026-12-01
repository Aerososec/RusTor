package com.rustor.server.catalog

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class CatalogValidationTest {
    @TempDir
    lateinit var directory: Path

    private val app = AppDto(
        packageName = "org.example.tools",
        name = "Тестовое приложение",
        developer = "Test",
        categoryId = "tools",
        ageRating = "0+",
        iconUrl = "https://example.org/icon.png",
        summary = "Краткое описание",
        description = "Полное описание",
        screenshots = listOf("https://example.org/screen.png"),
        apkUrl = "https://example.org/app.apk",
    )

    private val catalog = CatalogDto(
        categories = listOf(
            CategoryDto("finance", "Финансы"),
            CategoryDto("tools", "Инструменты"),
            CategoryDto("games", "Игры"),
            CategoryDto("government", "Государственные"),
            CategoryDto("transport", "Транспорт"),
        ),
        apps = listOf(app),
        popularAppIds = listOf(app.packageName),
    )

    @Test
    fun `accepts a catalog with unused categories`() {
        validateCatalogStructure(catalog)
    }

    @Test
    fun `rejects an empty app list even when popular list is empty`() {
        assertFailsWith<IllegalArgumentException> {
            validateCatalogStructure(catalog.copy(apps = emptyList(), popularAppIds = emptyList()))
        }
    }

    @Test
    fun `rejects a missing category even when no app uses it`() {
        assertFailsWith<IllegalArgumentException> {
            validateCatalogStructure(catalog.copy(categories = catalog.categories.filterNot { it.id == "games" }))
        }
    }

    @Test
    fun `rejects duplicate packages`() {
        assertFailsWith<IllegalArgumentException> {
            validateCatalogStructure(catalog.copy(apps = listOf(app, app)))
        }
    }

    @Test
    fun `rejects an app with an unknown category`() {
        assertFailsWith<IllegalArgumentException> {
            validateCatalogStructure(catalog.copy(apps = listOf(app.copy(categoryId = "unknown"))))
        }
    }

    @Test
    fun `rejects a popular package missing from apps`() {
        assertFailsWith<IllegalArgumentException> {
            validateCatalogStructure(catalog.copy(popularAppIds = listOf("org.example.missing")))
        }
    }

    @Test
    fun `rejects repeated popular packages`() {
        assertFailsWith<IllegalArgumentException> {
            validateCatalogStructure(catalog.copy(popularAppIds = listOf(app.packageName, app.packageName)))
        }
    }

    @Test
    fun `rejects blank card text`() {
        val invalidApps = listOf(
            app.copy(name = ""),
            app.copy(developer = " "),
            app.copy(summary = ""),
            app.copy(description = " "),
        )

        for (invalidApp in invalidApps) {
            assertFailsWith<IllegalArgumentException> {
                validateCatalogStructure(catalog.copy(apps = listOf(invalidApp)))
            }
        }
    }

    @Test
    fun `rejects an unsupported age rating`() {
        val invalidApp = app.copy(ageRating = "unknown")

        assertFailsWith<IllegalArgumentException> {
            validateCatalogStructure(catalog.copy(apps = listOf(invalidApp)))
        }
    }

    @Test
    fun `rejects missing screenshots and invalid resource URLs`() {
        val invalidApps = listOf(
            app.copy(screenshots = emptyList()),
            app.copy(iconUrl = "/icon.png"),
            app.copy(apkUrl = "http://example.org/app.apk"),
            app.copy(apkUrl = "https:///app.apk"),
            app.copy(screenshots = app.screenshots + "https://example.org/bad path.png"),
        )

        for (invalidApp in invalidApps) {
            assertFailsWith<IllegalArgumentException> {
                validateCatalogStructure(catalog.copy(apps = listOf(invalidApp)))
            }
        }
    }

    @Test
    fun `first publication creates directory and writes the complete catalog`() {
        val target = directory.resolve("data").resolve("catalog.json")

        publishCatalog(catalog, target)

        val published = Json.decodeFromString<CatalogDto>(Files.readString(target))
        assertEquals(catalog, published)
    }

    @Test
    fun `second publication replaces the previous catalog`() {
        val target = directory.resolve("catalog.json")
        publishCatalog(catalog, target)
        val updated = catalog.copy(apps = listOf(app.copy(name = "Обновлённое название")))

        publishCatalog(updated, target)

        val published = Json.decodeFromString<CatalogDto>(Files.readString(target))
        assertEquals(updated, published)
    }

    @Test
    fun `rejected publication preserves existing bytes and creates no first catalog`() {
        val target = directory.resolve("catalog.json")
        val invalid = catalog.copy(apps = emptyList(), popularAppIds = emptyList())

        assertFailsWith<IllegalArgumentException> { publishCatalog(invalid, target) }
        assertFalse(Files.exists(target))

        publishCatalog(catalog, target)
        val previousBytes = Files.readAllBytes(target)

        assertFailsWith<IllegalArgumentException> { publishCatalog(invalid, target) }
        assertContentEquals(previousBytes, Files.readAllBytes(target))
    }

    @Test
    fun `publication caps each category and keeps editorial picks`() {
        val tools = (1..MAX_APPS_PER_CATEGORY).map { number ->
            app.copy(packageName = "org.example.tools$number")
        }
        val featured = app.copy(packageName = "org.example.zzz")
        val game = app.copy(packageName = "org.example.game", categoryId = "games")
        val target = directory.resolve("catalog.json")

        val candidate = catalog.copy(
            apps = tools + featured + game,
            popularAppIds = listOf(featured.packageName),
        )
        publishCatalog(candidate, target)

        val published = Json.decodeFromString<CatalogDto>(Files.readString(target))
        assertEquals(MAX_APPS_PER_CATEGORY, published.apps.count { it.categoryId == "tools" })
        assertEquals(listOf(game), published.apps.filter { it.categoryId == "games" })
        assertEquals(listOf(featured), published.apps.filter { it.packageName == featured.packageName })
        assertEquals(listOf(featured.packageName), published.popularAppIds)
        assertEquals(catalog.categories, published.categories)
    }
}

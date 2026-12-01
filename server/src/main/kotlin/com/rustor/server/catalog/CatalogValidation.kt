package com.rustor.server.catalog

internal val requiredCategories = setOf(
    CategoryDto("finance", "Финансы"),
    CategoryDto("tools", "Инструменты"),
    CategoryDto("games", "Игры"),
    CategoryDto("government", "Государственные"),
    CategoryDto("transport", "Транспорт"),
)

internal fun validateCatalogStructure(catalog: CatalogDto) {
    require(catalog.apps.isNotEmpty()) {
        "Cannot publish an empty catalog"
    }

    require(catalog.categories.size == requiredCategories.size && catalog.categories.toSet() == requiredCategories) {
        "Expected exactly the five RusTor categories with their published IDs and titles"
    }

    val categoryIds = catalog.categories.map { it.id }.toSet()
    val packageNames = mutableSetOf<String>()

    for (app in catalog.apps) {
        validateApp(app)
        require(packageNames.add(app.packageName)) { "Duplicate packageName: ${app.packageName}" }
        require(app.categoryId in categoryIds) {
            "Unknown category '${app.categoryId}' for ${app.packageName}"
        }
    }

    val popularIds = mutableSetOf<String>()
    for (packageName in catalog.popularAppIds) {
        require(packageName in packageNames) { "Unknown popular package: $packageName" }
        require(popularIds.add(packageName)) { "Duplicate popular package: $packageName" }
    }
}

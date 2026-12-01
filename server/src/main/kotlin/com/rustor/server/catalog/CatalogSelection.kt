package com.rustor.server.catalog

internal const val MAX_APPS_PER_CATEGORY = 100

internal fun selectCatalogForPublication(catalog: CatalogDto): CatalogDto {
    validateCatalogStructure(catalog)

    val popularOrder = catalog.popularAppIds
        .withIndex()
        .associate { (position, packageName) -> packageName to position }

    val priority = compareBy<AppDto> { popularOrder[it.packageName] ?: Int.MAX_VALUE }
        .thenBy { it.packageName }

    val selectedPackages = catalog.apps
        .groupBy { it.categoryId }
        .values
        .flatMap { apps -> apps.sortedWith(priority).take(MAX_APPS_PER_CATEGORY) }
        .map { it.packageName }
        .toSet()

    return catalog.copy(
        apps = catalog.apps.filter { it.packageName in selectedPackages },
        popularAppIds = catalog.popularAppIds.filter { it in selectedPackages },
    )
}

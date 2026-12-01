package com.rustor.server.fdroid

internal data class CatalogCandidate(
    val packageName: String,
    val name: String?,
    val developer: String?,
    val categoryId: String?,
    val summary: String?,
    val description: String?,
    val iconUrl: String?,
    val screenshots: List<String>,
    val apkUrl: String?,
    val ageRating: String? = null,
)

internal fun FdroidIndex.Package.toCandidate(packageName: String, rules: List<CategoryRule>): CatalogCandidate {
    val resources = assets()

    return CatalogCandidate(
        packageName = packageName,
        name = selectLocalizedText(metadata.name),
        developer = metadata.authorName?.trim()?.takeIf { it.isNotEmpty() },
        categoryId = matchCategory(metadata.categories, rules),
        summary = selectLocalizedText(metadata.summary),
        description = selectLocalizedText(metadata.description),
        iconUrl = resources.iconUrl,
        screenshots = resources.screenshots,
        apkUrl = resources.apkUrl,
    )
}

internal fun CatalogCandidate.missingFields(): List<String> = buildList {
    if (packageName.isBlank()) add("packageName")
    if (name.isNullOrBlank()) add("name")
    if (developer.isNullOrBlank()) add("developer")
    if (categoryId.isNullOrBlank()) add("categoryId")
    if (ageRating.isNullOrBlank()) add("ageRating")
    if (summary.isNullOrBlank()) add("summary")
    if (description.isNullOrBlank()) add("description")
    if (iconUrl.isNullOrBlank()) add("iconUrl")
    if (screenshots.isEmpty()) add("screenshots")
    if (apkUrl.isNullOrBlank()) add("apkUrl")
}

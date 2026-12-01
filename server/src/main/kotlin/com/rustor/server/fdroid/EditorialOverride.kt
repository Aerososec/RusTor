package com.rustor.server.fdroid

import com.rustor.server.catalog.AppDto
import com.rustor.server.catalog.allowedAgeRatings
import com.rustor.server.catalog.requiredCategories
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI

@Serializable
internal data class EditorialOverride(
    val sourceUrl: String,
    val categoryId: String? = null,
    val ageRating: String? = null,
    val developer: String? = null,
    val developerSourceUrl: String? = null,
)

internal fun loadEditorialOverrides(): Map<String, EditorialOverride> {
    val resource = requireNotNull(
        EditorialOverride::class.java.getResourceAsStream("/editorial-overrides.json"),
    ) { "Missing editorial-overrides.json" }

    val overrides = resource.bufferedReader(Charsets.UTF_8).use {
        Json.decodeFromString<Map<String, EditorialOverride>>(it.readText())
    }

    val categoryIds = requiredCategories.map { it.id }.toSet()
    for ((packageName, entry) in overrides) {
        require(packageName.isNotBlank()) { "Blank packageName in editorial overrides" }
        require(entry.categoryId != null || entry.ageRating != null || entry.developer != null) {
            "$packageName: editorial override has no fields"
        }
        require((entry.developer == null) == (entry.developerSourceUrl == null)) {
            "$packageName: developer and developerSourceUrl must be specified together"
        }
        if (entry.developer != null) {
            require(entry.developer.isNotBlank()) { "$packageName: blank editorial developer" }
            val developerSource = URI.create(requireNotNull(entry.developerSourceUrl))
            require(
                developerSource.scheme.equals("https", ignoreCase = true) && !developerSource.host.isNullOrBlank(),
            ) {
                "$packageName: developerSourceUrl must be an absolute HTTPS URL"
            }
        }
        require(entry.categoryId == null || entry.categoryId in categoryIds) {
            "$packageName: unknown editorial category '${entry.categoryId}'"
        }
        require(entry.ageRating == null || entry.ageRating in allowedAgeRatings) {
            "$packageName: unsupported editorial ageRating '${entry.ageRating}'"
        }
        val source = URI.create(entry.sourceUrl)
        require(source.scheme.equals("https", ignoreCase = true) && !source.host.isNullOrBlank()) {
            "$packageName: sourceUrl must be an absolute HTTPS URL"
        }
    }

    return overrides
}

internal fun CatalogCandidate.applyEditorialOverride(entry: EditorialOverride?): CatalogCandidate {
    if (entry == null) return this

    return copy(
        categoryId = entry.categoryId ?: categoryId,
        ageRating = entry.ageRating ?: ageRating,
        developer = entry.developer?.trim() ?: developer,
    )
}

internal fun CatalogCandidate.toAppDtoOrNull(): AppDto? {
    if (missingFields().isNotEmpty()) return null

    return AppDto(
        packageName = packageName,
        name = requireNotNull(name),
        developer = requireNotNull(developer),
        categoryId = requireNotNull(categoryId),
        ageRating = requireNotNull(ageRating),
        iconUrl = requireNotNull(iconUrl),
        summary = requireNotNull(summary),
        description = requireNotNull(description),
        screenshots = screenshots,
        apkUrl = requireNotNull(apkUrl),
    )
}

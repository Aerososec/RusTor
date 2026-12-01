package com.rustor.server.fdroid

import com.rustor.server.catalog.requiredCategories
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class CategoryRule(val categoryId: String, val sourceCategories: List<String>)

internal fun loadCategoryRules(): List<CategoryRule> {
    val resource = requireNotNull(
        CategoryRule::class.java.getResourceAsStream("/fdroid-category-rules.json"),
    ) { "Missing fdroid-category-rules.json" }

    val rules = resource.bufferedReader(Charsets.UTF_8).use {
        Json.decodeFromString<List<CategoryRule>>(it.readText())
    }

    val knownIds = requiredCategories.map { it.id }.toSet()
    for (rule in rules) {
        require(rule.categoryId in knownIds) { "Unknown RusTor category: ${rule.categoryId}" }
        require(rule.sourceCategories.isNotEmpty() && rule.sourceCategories.none { it.isBlank() }) {
            "Empty F-Droid category in rule for ${rule.categoryId}"
        }
    }
    return rules
}

internal fun matchCategory(sourceCategories: List<String>, rules: List<CategoryRule>): String? =
    rules.firstOrNull { rule ->
        rule.sourceCategories.any { it in sourceCategories }
    }?.categoryId

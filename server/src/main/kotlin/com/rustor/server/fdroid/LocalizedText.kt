package com.rustor.server.fdroid

internal fun selectLocalizedText(translations: Map<String, String>?): String? =
    selectLocalizedValue(translations.orEmpty().filterValues { it.isNotBlank() })?.trim()

internal fun <T> selectLocalizedValue(values: Map<String, T>): T? {
    val available = values.toSortedMap()
    for (language in listOf("ru", "en")) {
        val exact = available.entries.firstOrNull { it.key.equals(language, ignoreCase = true) }
        if (exact != null) return exact.value

        val regional = available.entries.firstOrNull {
            it.key.startsWith("$language-", ignoreCase = true)
        }
        if (regional != null) return regional.value
    }

    return null
}

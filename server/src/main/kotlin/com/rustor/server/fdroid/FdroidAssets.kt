package com.rustor.server.fdroid

import java.net.URI

internal data class FdroidAssets(val iconUrl: String?, val screenshots: List<String>, val apkUrl: String?)

internal fun FdroidIndex.Package.assets(): FdroidAssets {
    val icons = metadata.icon.orEmpty().mapValues { resourceUrl(it.value.name) }.filterValues { it != null }
    val screens = metadata.screenshots?.phone.orEmpty()
        .mapValues { (_, files) -> files.mapNotNull { resourceUrl(it.name) } }
        .filterValues { it.isNotEmpty() }
    val apk = versions.values.asSequence()
        .filter { it.file.name.endsWith(".apk", ignoreCase = true) }
        .sortedWith(compareByDescending<FdroidIndex.Version> { it.manifest.versionCode }.thenBy { it.file.name })
        .firstNotNullOfOrNull { resourceUrl(it.file.name) }
    return FdroidAssets(selectLocalizedValue(icons), selectLocalizedValue(screens).orEmpty(), apk)
}

private fun resourceUrl(name: String): String? {
    val path = name.removePrefix("/")
    if (path.isBlank() || path.contains('\\') || path.contains("://")) return null
    if (path.split('/').any { it.isEmpty() || it == "." || it == ".." }) return null
    return REPOSITORY_URL + URI(null, null, "/$path", null).toASCIIString()
}

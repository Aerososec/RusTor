package com.rustor.server.catalog

import java.net.URI
import java.net.URISyntaxException

internal val allowedAgeRatings = setOf("0+", "6+", "8+", "12+", "16+", "18+")

internal fun validateApp(app: AppDto) {
    require(app.packageName.isNotBlank()) { "App has a blank packageName" }
    require(app.name.isNotBlank()) { "${app.packageName}: blank name" }
    require(app.developer.isNotBlank()) { "${app.packageName}: blank developer" }
    require(app.summary.isNotBlank()) { "${app.packageName}: blank summary" }
    require(app.description.isNotBlank()) { "${app.packageName}: blank description" }
    require(app.ageRating in allowedAgeRatings) {
        "${app.packageName}: unsupported ageRating '${app.ageRating}'"
    }
    require(app.screenshots.isNotEmpty()) { "${app.packageName}: missing screenshots" }

    requireHttpsUrl(app.iconUrl, "${app.packageName}: iconUrl")
    app.apkUrl?.let { url ->
        requireHttpsUrl(url, "${app.packageName}: apkUrl")
    }

    app.screenshots.forEachIndexed { index, url ->
        requireHttpsUrl(url, "${app.packageName}: screenshots[$index]")
    }
}

private fun requireHttpsUrl(value: String, field: String) {
    val uri = try {
        URI(value)
    } catch (exception: URISyntaxException) {
        throw IllegalArgumentException("$field contains an invalid URI", exception)
    }

    require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
        "$field must be an absolute HTTPS URL with a host"
    }
}

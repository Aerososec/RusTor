package com.rustor.server.fdroid

import kotlinx.serialization.Serializable

@Serializable
internal data class FdroidMetadata(
    val name: Map<String, String>? = null,
    val summary: Map<String, String>? = null,
    val description: Map<String, String>? = null,
    val authorName: String? = null,
    val categories: List<String> = emptyList(),
    val icon: Map<String, FdroidIndex.File>? = null,
    val screenshots: Screenshots? = null,
) {
    @Serializable
    data class Screenshots(val phone: Map<String, List<FdroidIndex.File>>? = null)
}

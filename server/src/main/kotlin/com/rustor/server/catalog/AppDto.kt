package com.rustor.server.catalog

import kotlinx.serialization.Serializable

@Serializable
data class AppDto(
    val packageName: String,
    val name: String,
    val developer: String,
    val categoryId: String,
    val ageRating: String,
    val iconUrl: String,
    val summary: String,
    val description: String,
    val screenshots: List<String>,
    val apkUrl: String?,
)

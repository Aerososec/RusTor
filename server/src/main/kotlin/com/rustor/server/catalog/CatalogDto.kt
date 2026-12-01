package com.rustor.server.catalog

import kotlinx.serialization.Serializable

@Serializable
data class CatalogDto(val categories: List<CategoryDto>, val apps: List<AppDto>, val popularAppIds: List<String>)

package com.rustor.server.catalog

import kotlinx.serialization.Serializable

@Serializable
data class CategoryDto(val id: String, val title: String)

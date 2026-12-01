package com.rustor.data.catalog.network

import com.rustor.data.catalog.dto.CatalogDto
import retrofit2.http.GET

internal interface CatalogApi {

    @GET("api/v1/catalog")
    suspend fun getCatalog(): CatalogDto
}

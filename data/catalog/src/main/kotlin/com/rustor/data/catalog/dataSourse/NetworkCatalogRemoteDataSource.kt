package com.rustor.data.catalog.dataSourse

import com.rustor.data.catalog.dto.CatalogDto
import com.rustor.data.catalog.network.CatalogApi
import javax.inject.Inject

internal class NetworkCatalogRemoteDataSource @Inject constructor(private val api: CatalogApi) :
    CatalogRemoteDataSource {

    override suspend fun fetchCatalog(): CatalogDto = api.getCatalog()
}

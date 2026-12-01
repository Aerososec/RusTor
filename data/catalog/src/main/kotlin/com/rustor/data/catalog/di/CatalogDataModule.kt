package com.rustor.data.catalog.di

import com.rustor.core.domain.repository.CatalogRepository
import com.rustor.data.catalog.BuildConfig
import com.rustor.data.catalog.dataSourse.CatalogRemoteDataSource
import com.rustor.data.catalog.dataSourse.NetworkCatalogRemoteDataSource
import com.rustor.data.catalog.network.CatalogApi
import com.rustor.data.catalog.repository.CatalogRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import javax.inject.Singleton
import kotlin.random.Random

@Module
@InstallIn(SingletonComponent::class)
internal abstract class CatalogDataModule {

    @Binds
    abstract fun bindCatalogRepository(impl: CatalogRepositoryImpl): CatalogRepository

    @Binds
    abstract fun bindRemoteDataSource(impl: NetworkCatalogRemoteDataSource): CatalogRemoteDataSource

    companion object {

        @Provides
        fun provideRandom(): Random = Random.Default

        @Provides
        @Singleton
        fun provideJson(): Json = Json {
            ignoreUnknownKeys = true
        }

        @Provides
        @Singleton
        fun provideCatalogApi(json: Json): CatalogApi = Retrofit.Builder()
            .baseUrl(BuildConfig.CATALOG_BASE_URL)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(CatalogApi::class.java)
    }
}

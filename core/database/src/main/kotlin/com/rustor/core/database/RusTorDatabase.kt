package com.rustor.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.rustor.core.database.converter.ScreenshotsConverter
import com.rustor.core.database.dao.ApkDownloadDao
import com.rustor.core.database.dao.CatalogDao
import com.rustor.core.database.entity.ApkDownloadEntity
import com.rustor.core.database.entity.AppEntity
import com.rustor.core.database.entity.CategoryEntity
import com.rustor.core.database.entity.PopularAppEntity

@Database(
    entities = [
        AppEntity::class,
        CategoryEntity::class,
        PopularAppEntity::class,
        ApkDownloadEntity::class,
    ],
    version = 3,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
    ],
    exportSchema = true,
)
@TypeConverters(ScreenshotsConverter::class)
abstract class RusTorDatabase : RoomDatabase() {
    abstract fun catalogDao(): CatalogDao

    abstract fun apkDownloadDao(): ApkDownloadDao
}

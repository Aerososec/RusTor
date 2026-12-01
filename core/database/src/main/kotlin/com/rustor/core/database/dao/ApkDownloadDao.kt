package com.rustor.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.rustor.core.database.entity.ApkDownloadEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ApkDownloadDao {
    @Query("SELECT * FROM apk_downloads WHERE package_name = :packageName")
    fun observe(packageName: String): Flow<ApkDownloadEntity?>

    @Query("SELECT * FROM apk_downloads WHERE package_name = :packageName")
    suspend fun get(packageName: String): ApkDownloadEntity?

    @Query("SELECT * FROM apk_downloads")
    suspend fun getAll(): List<ApkDownloadEntity>

    @Upsert
    suspend fun save(download: ApkDownloadEntity)

    @Query(
        """
        DELETE FROM apk_downloads
        WHERE package_name = :packageName AND attempt_id = :attemptId
        """,
    )
    suspend fun deleteAttempt(packageName: String, attemptId: String)
}

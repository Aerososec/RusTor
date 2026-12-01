package com.rustor.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "apk_downloads")
data class ApkDownloadEntity(
    @PrimaryKey
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "attempt_id")
    val attemptId: String,
    @ColumnInfo(name = "apk_url")
    val apkUrl: String,
    val phase: ApkDownloadPhase,
    @ColumnInfo(name = "downloaded_bytes")
    val downloadedBytes: Long = 0,
    @ColumnInfo(name = "total_bytes")
    val totalBytes: Long? = null,
)

enum class ApkDownloadPhase {
    DOWNLOADING,
    DOWNLOADED,
    TRANSFER_FAILED,
    HTTP_FAILED,
    INVALID_APK,
    INTERRUPTED,
}

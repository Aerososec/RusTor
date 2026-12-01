package com.rustor.core.model

sealed interface ApkDownload {
    data object Idle : ApkDownload

    data object AnotherDownloadActive : ApkDownload

    data class Downloading(val attemptId: String, val downloadedBytes: Long, val totalBytes: Long?) : ApkDownload

    data object Downloaded : ApkDownload

    data class Failed(val reason: ApkDownloadError) : ApkDownload
}

enum class ApkDownloadError {
    START,
    TRANSFER,
    HTTP,
    INVALID_APK,
    INTERRUPTED,
    STORAGE,
}

package com.rustor.feature.appdetails.ui

sealed interface AppDetailsIntent {
    data object Refresh : AppDetailsIntent

    data object StartDownload : AppDetailsIntent

    data class CancelDownload(val attemptId: String) : AppDetailsIntent

    data object InstallPackage : AppDetailsIntent

    data object UninstallPackage : AppDetailsIntent

    data object ContinuePackageOperation : AppDetailsIntent
}

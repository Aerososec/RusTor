package com.rustor.feature.appdetails.ui

import com.rustor.core.common.error.UiError
import com.rustor.core.model.ApkDownload
import com.rustor.core.model.App
import com.rustor.core.model.DevicePackageState

sealed interface AppDetailsUiState {
    data object Loading : AppDetailsUiState

    data object NotFound : AppDetailsUiState

    data class Error(val error: UiError) : AppDetailsUiState

    data class Content(
        val app: App,
        val isRefreshing: Boolean,
        val download: ApkDownload = ApkDownload.Idle,
        val devicePackage: DevicePackageState = DevicePackageState(),
    ) : AppDetailsUiState
}

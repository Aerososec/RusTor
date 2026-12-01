package com.rustor.feature.appdetails.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.rustor.core.model.ApkDownload
import com.rustor.core.model.ApkDownloadError
import com.rustor.core.model.DevicePackageState
import com.rustor.core.model.PackageAction
import com.rustor.core.model.PackageInstallation
import com.rustor.core.model.PackageProblem
import com.rustor.core.ui.components.button.RusTorButton
import com.rustor.core.ui.theme.RusTorTheme
import com.rustor.feature.appdetails.R
import com.rustor.feature.appdetails.ui.AppDetailsIntent

@Composable
internal fun ApkDownloadControls(
    download: ApkDownload,
    devicePackage: DevicePackageState,
    hasApk: Boolean,
    onIntent: (AppDetailsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(RusTorTheme.spacing.sm),
    ) {
        devicePackage.problem?.let { problem ->
            Text(stringResource(problem.messageRes()))
        }

        when {
            devicePackage.pending != null -> {
                val message = when (devicePackage.pending) {
                    PackageAction.UNINSTALL -> R.string.package_uninstall_pending
                    else -> R.string.package_install_pending
                }
                Text(stringResource(message))
                RusTorButton(
                    text = stringResource(R.string.package_continue),
                    onClick = { onIntent(AppDetailsIntent.ContinuePackageOperation) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            devicePackage.installation == PackageInstallation.INSTALLED_BY_RUSTOR -> {
                Text(stringResource(R.string.package_installed))
                RusTorButton(
                    text = stringResource(R.string.package_uninstall),
                    onClick = { onIntent(AppDetailsIntent.UninstallPackage) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            devicePackage.installation == PackageInstallation.INSTALLED_ELSEWHERE ->
                DisabledButton(R.string.package_installed)

            else -> DownloadControls(
                download = download,
                hasApk = hasApk,
                onIntent = onIntent,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun PackageProblem.messageRes(): Int = when (this) {
    PackageProblem.SOURCE_ACCESS -> R.string.package_source_denied
    PackageProblem.APK_UNAVAILABLE -> R.string.package_apk_missing
    PackageProblem.INTERRUPTED -> R.string.package_interrupted
    PackageProblem.BLOCKED -> R.string.package_blocked
    PackageProblem.INCOMPATIBLE -> R.string.package_incompatible
    PackageProblem.CONFLICT -> R.string.package_conflict
    PackageProblem.STORAGE -> R.string.package_storage_error
    PackageProblem.UNKNOWN -> R.string.package_unknown_error
}

@Composable
private fun DownloadControls(
    download: ApkDownload,
    hasApk: Boolean,
    onIntent: (AppDetailsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(RusTorTheme.spacing.sm),
    ) {
        when (download) {
            is ApkDownload.Downloading -> {
                val total = download.totalBytes
                if (total != null && total > 0) {
                    val fraction = (download.downloadedBytes.toDouble() / total)
                        .coerceIn(0.0, 1.0)
                        .toFloat()

                    Text(stringResource(R.string.apk_progress, (fraction * MAX_PERCENT).toInt()))
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(stringResource(R.string.apk_downloading))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                RusTorButton(
                    text = stringResource(R.string.apk_cancel),
                    onClick = { onIntent(AppDetailsIntent.CancelDownload(download.attemptId)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            ApkDownload.Downloaded -> RusTorButton(
                text = stringResource(R.string.rustor_install),
                onClick = { onIntent(AppDetailsIntent.InstallPackage) },
                modifier = Modifier.fillMaxWidth(),
            )

            ApkDownload.AnotherDownloadActive -> DisabledButton(
                if (hasApk) R.string.apk_other_active else R.string.apk_unavailable,
            )

            ApkDownload.Idle -> StartButton(hasApk, R.string.apk_fetch, onIntent)

            is ApkDownload.Failed -> {
                Text(stringResource(download.reason.messageRes()))
                StartButton(hasApk, R.string.app_details_retry, onIntent)
            }
        }
    }
}

@Composable
private fun StartButton(hasApk: Boolean, label: Int, onIntent: (AppDetailsIntent) -> Unit) {
    RusTorButton(
        text = stringResource(if (hasApk) label else R.string.apk_unavailable),
        enabled = hasApk,
        onClick = { onIntent(AppDetailsIntent.StartDownload) },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun DisabledButton(label: Int) {
    RusTorButton(
        text = stringResource(label),
        enabled = false,
        onClick = {},
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun ApkDownloadError.messageRes(): Int = when (this) {
    ApkDownloadError.START -> R.string.apk_error_start
    ApkDownloadError.TRANSFER -> R.string.apk_error_transfer
    ApkDownloadError.HTTP -> R.string.apk_error_http
    ApkDownloadError.INVALID_APK -> R.string.apk_error_invalid
    ApkDownloadError.INTERRUPTED -> R.string.apk_error_interrupted
    ApkDownloadError.STORAGE -> R.string.apk_error_storage
}

private const val MAX_PERCENT = 100

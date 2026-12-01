package com.rustor.core.domain.repository

import com.rustor.core.model.ApkDownload
import com.rustor.core.model.App
import com.rustor.core.model.AppId
import kotlinx.coroutines.flow.Flow

interface ApkDownloadsRepository {
    fun observe(appId: AppId): Flow<ApkDownload>

    fun start(app: App)

    fun cancel(attemptId: String)
}

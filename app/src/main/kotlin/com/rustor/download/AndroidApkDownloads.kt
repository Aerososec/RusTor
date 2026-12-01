package com.rustor.download

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.rustor.core.database.entity.ApkDownloadEntity
import com.rustor.core.database.entity.ApkDownloadPhase
import com.rustor.core.domain.repository.ApkDownloadsRepository
import com.rustor.core.model.ApkDownload
import com.rustor.core.model.ApkDownloadError
import com.rustor.core.model.App
import com.rustor.core.model.AppId
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

internal class ActiveDownload(val packageName: String, val title: String, val attemptId: String, val call: Call) {
    @Volatile
    var cancelledByUser: Boolean = false
        private set

    fun cancelByUser() {
        cancelledByUser = true
        call.cancel()
    }
}

@Singleton
internal class AndroidApkDownloads @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: ApkDownloadStore,
) : ApkDownloadsRepository {

    private val client = OkHttpClient.Builder()
        .followSslRedirects(false)
        .build()

    private val active = MutableStateFlow<ActiveDownload?>(null)
    private val localError = MutableStateFlow<Pair<String, ApkDownloadError>?>(null)

    override fun observe(appId: AppId): Flow<ApkDownload> {
        val packageName = appId.value

        return combine(store.observe(packageName), active, localError) { row, work, error ->
            when {
                error?.first == packageName -> ApkDownload.Failed(error.second)

                work?.packageName == packageName && row?.attemptId != work.attemptId ->
                    ApkDownload.Downloading(work.attemptId, 0, null)

                row?.phase == ApkDownloadPhase.DOWNLOADED -> ApkDownload.Downloaded

                work != null && work.packageName != packageName ->
                    ApkDownload.AnotherDownloadActive

                else -> row.toState()
            }
        }.distinctUntilChanged().catch { error ->
            Log.e(TAG, "Cannot observe APK download", error)
            emit(ApkDownload.Failed(ApkDownloadError.STORAGE))
        }
    }

    override fun start(app: App) {
        val rawUrl = app.apkUrl ?: return
        val url = rawUrl.toHttpUrlOrNull()

        if (url == null || !url.isHttps) {
            localError.value = app.id.value to ApkDownloadError.START
            return
        }

        val request = Request.Builder().url(url).build()
        val work = ActiveDownload(
            packageName = app.id.value,
            title = app.name,
            attemptId = UUID.randomUUID().toString(),
            call = client.newCall(request),
        )

        if (!active.compareAndSet(null, work)) return
        localError.value = null

        val intent = Intent(context, ApkDownloadService::class.java)
            .putExtra(EXTRA_ATTEMPT_ID, work.attemptId)

        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (error: IllegalStateException) {
            reportFailure(work, ApkDownloadError.START, error)
            release(work)
        } catch (error: SecurityException) {
            reportFailure(work, ApkDownloadError.START, error)
            release(work)
        }
    }

    override fun cancel(attemptId: String) {
        active.value
            ?.takeIf { it.attemptId == attemptId }
            ?.cancelByUser()
    }

    fun findActive(attemptId: String?): ActiveDownload? = active.value?.takeIf { it.attemptId == attemptId }

    fun reportFailure(work: ActiveDownload, reason: ApkDownloadError, error: Throwable) {
        Log.e(TAG, "APK download failed for ${work.packageName}", error)
        localError.value = work.packageName to reason
    }

    fun release(work: ActiveDownload) {
        active.compareAndSet(work, null)
    }

    private fun ApkDownloadEntity?.toState(): ApkDownload = when (this?.phase) {
        null -> ApkDownload.Idle

        ApkDownloadPhase.DOWNLOADING -> ApkDownload.Downloading(
            attemptId = attemptId,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
        )

        ApkDownloadPhase.DOWNLOADED -> ApkDownload.Downloaded

        ApkDownloadPhase.TRANSFER_FAILED -> ApkDownload.Failed(ApkDownloadError.TRANSFER)

        ApkDownloadPhase.HTTP_FAILED -> ApkDownload.Failed(ApkDownloadError.HTTP)

        ApkDownloadPhase.INVALID_APK -> ApkDownload.Failed(ApkDownloadError.INVALID_APK)

        ApkDownloadPhase.INTERRUPTED -> ApkDownload.Failed(ApkDownloadError.INTERRUPTED)
    }

    companion object {
        const val EXTRA_ATTEMPT_ID = "com.rustor.download.ATTEMPT_ID"
        private const val TAG = "RusTorApkDownload"
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ApkDownloadsModule {
    @Binds
    abstract fun bindApkDownloads(impl: AndroidApkDownloads): ApkDownloadsRepository
}

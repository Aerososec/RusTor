package com.rustor.download

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.database.SQLException
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.rustor.R
import com.rustor.core.model.ApkDownloadError
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ApkDownloadService : Service() {

    @Inject internal lateinit var downloads: AndroidApkDownloads

    @Inject internal lateinit var store: ApkDownloadStore

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ownedWork: ActiveDownload? = null
    private var latestStartId = 0

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.apk_download_channel),
            NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        val token = intent?.getStringExtra(AndroidApkDownloads.EXTRA_ATTEMPT_ID)
        val work = downloads.findActive(token)

        if (work == null) {
            if (ownedWork == null) stopSelfResult(startId)
            return START_NOT_STICKY
        }

        if (ownedWork === work) return START_NOT_STICKY
        ownedWork = work

        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }

        val startError = try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification(work.title, null),
                serviceType,
            )
            null
        } catch (error: IllegalStateException) {
            error
        } catch (error: SecurityException) {
            error
        } catch (error: IllegalArgumentException) {
            error
        }

        if (startError != null) {
            downloads.reportFailure(work, ApkDownloadError.START, startError)
            finishWork(work)
            return START_NOT_STICKY
        }

        scope.launch {
            try {
                store.download(work) { progress ->
                    updateNotification(work.title, progress)
                }
            } catch (error: SQLException) {
                downloads.reportFailure(work, ApkDownloadError.STORAGE, error)
            } finally {
                finishWork(work)
            }
        }

        return START_NOT_STICKY
    }

    private fun finishWork(work: ActiveDownload) {
        if (ownedWork !== work) return
        ownedWork = null
        downloads.release(work)

        if (stopSelfResult(latestStartId)) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    private fun notification(title: String, progress: Int?): Notification = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle(getString(R.string.apk_download_title, title))
        .setContentText(
            if (progress == null) {
                getString(R.string.apk_download_in_progress)
            } else {
                getString(R.string.apk_download_percent, progress)
            },
        )
        .setProgress(MAX_PERCENT, progress ?: 0, progress == null)
        .setOnlyAlertOnce(true)
        .setOngoing(true)
        .build()

    private fun updateNotification(title: String, progress: Int?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, notification(title, progress))
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        ownedWork?.call?.cancel()
        scope.cancel()
        stopSelf()
    }

    override fun onDestroy() {
        ownedWork?.call?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private companion object {
        const val CHANNEL_ID = "apk_downloads"
        const val NOTIFICATION_ID = 1001
        const val MAX_PERCENT = 100
    }
}

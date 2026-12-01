package com.rustor.download

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.rustor.core.common.dispatchers.IoDispatcher
import com.rustor.core.database.dao.ApkDownloadDao
import com.rustor.core.database.entity.ApkDownloadEntity
import com.rustor.core.database.entity.ApkDownloadPhase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class ApkDownloadStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: ApkDownloadDao,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    private val directory = File(context.noBackupFilesDir, "apk-downloads")
    private val recoveryMutex = Mutex()
    private var recovered = false

    fun observe(packageName: String): Flow<ApkDownloadEntity?> = flow {
        recoverOnce()
        emitAll(dao.observe(packageName))
    }.flowOn(io)

    suspend fun apkForInstallation(packageName: String): File? = withContext(io) {
        recoverOnce()

        val row = dao.get(packageName)
        if (row == null || row.phase != ApkDownloadPhase.DOWNLOADED) {
            return@withContext null
        }

        val file = fileFor(row.attemptId)
        val valid = file.isFile &&
            file.length() == row.downloadedBytes &&
            archivePackageName(file) == packageName

        if (valid) {
            file
        } else {
            dao.save(row.copy(phase = ApkDownloadPhase.INVALID_APK))
            deleteIfPresent(file)
            null
        }
    }

    suspend fun download(work: ActiveDownload, onProgress: (Int?) -> Unit) = withContext(io) {
        recoverOnce()

        val previous = dao.get(work.packageName)
        if (previous?.phase == ApkDownloadPhase.DOWNLOADED &&
            fileFor(previous.attemptId).isFile
        ) {
            return@withContext
        }

        val initial = ApkDownloadEntity(
            packageName = work.packageName,
            attemptId = work.attemptId,
            apkUrl = work.call.request().url.toString(),
            phase = ApkDownloadPhase.DOWNLOADING,
        )
        val file = fileFor(work.attemptId)
        var keepFile = false

        try {
            dao.save(initial)

            val result = try {
                transfer(work, initial, file, onProgress)
            } catch (error: IOException) {
                Log.w(TAG, "Cannot complete APK transfer for ${work.packageName}", error)
                val phase = if (work.call.isCanceled()) {
                    ApkDownloadPhase.INTERRUPTED
                } else {
                    ApkDownloadPhase.TRANSFER_FAILED
                }
                initial.copy(phase = phase)
            }

            currentCoroutineContext().ensureActive()

            withContext(NonCancellable) {
                if (work.cancelledByUser) {
                    dao.deleteAttempt(work.packageName, work.attemptId)
                } else {
                    dao.save(result)
                    keepFile = result.phase == ApkDownloadPhase.DOWNLOADED
                }
            }
        } catch (error: CancellationException) {
            withContext(NonCancellable) {
                if (work.cancelledByUser) {
                    dao.deleteAttempt(work.packageName, work.attemptId)
                } else {
                    dao.save(initial.copy(phase = ApkDownloadPhase.INTERRUPTED))
                }
            }
            throw error
        } finally {
            if (!keepFile) deleteIfPresent(file)
        }
    }

    private suspend fun transfer(
        work: ActiveDownload,
        initial: ApkDownloadEntity,
        file: File,
        onProgress: (Int?) -> Unit,
    ): ApkDownloadEntity {
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Cannot create APK directory")
        }

        return work.call.execute().use { response ->
            if (response.code != HTTP_OK) {
                return@use initial.copy(phase = ApkDownloadPhase.HTTP_FAILED)
            }

            val body = response.body ?: throw IOException("Missing response body")
            val total = body.contentLength().takeIf { it > 0 }

            val received = writeBodyToFile(body, file) { downloadedBytes ->
                dao.save(
                    initial.copy(
                        downloadedBytes = downloadedBytes,
                        totalBytes = total,
                    ),
                )
                onProgress(total?.let { percent(downloadedBytes, it) })
            }

            verifyDownloadedSize(received, total)

            val phase = if (archivePackageName(file) == work.packageName) {
                ApkDownloadPhase.DOWNLOADED
            } else {
                ApkDownloadPhase.INVALID_APK
            }

            initial.copy(
                phase = phase,
                downloadedBytes = received,
                totalBytes = total,
            )
        }
    }

    private suspend fun writeBodyToFile(body: ResponseBody, file: File, onProgress: suspend (Long) -> Unit): Long {
        val input = body.byteStream()
        val buffer = ByteArray(BUFFER_SIZE)
        var received = 0L
        var lastUpdate = SystemClock.elapsedRealtime()

        file.outputStream().buffered().use { output ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break

                output.write(buffer, 0, count)
                received += count

                val now = SystemClock.elapsedRealtime()
                if (now - lastUpdate >= UPDATE_INTERVAL_MS) {
                    onProgress(received)
                    lastUpdate = now
                }
            }
        }

        return received
    }

    private fun verifyDownloadedSize(received: Long, total: Long?) {
        if (received == 0L || (total != null && received != total)) {
            throw IOException("Incomplete APK response")
        }
    }

    private suspend fun recoverOnce() = recoveryMutex.withLock {
        if (recovered) return@withLock

        val retainedFiles = mutableSetOf<String>()

        for (row in dao.getAll()) {
            val file = fileFor(row.attemptId)
            when (row.phase) {
                ApkDownloadPhase.DOWNLOADING ->
                    dao.save(row.copy(phase = ApkDownloadPhase.INTERRUPTED))

                ApkDownloadPhase.DOWNLOADED -> {
                    if (file.isFile && file.length() == row.downloadedBytes) {
                        retainedFiles += file.name
                    } else {
                        dao.save(row.copy(phase = ApkDownloadPhase.INTERRUPTED))
                    }
                }

                else -> Unit
            }
        }

        directory.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in retainedFiles) deleteIfPresent(file)
        }
        recovered = true
    }

    @Suppress("DEPRECATION")
    private fun archivePackageName(file: File): String? {
        val manager = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getPackageArchiveInfo(
                file.absolutePath,
                PackageManager.PackageInfoFlags.of(0),
            )
        } else {
            manager.getPackageArchiveInfo(file.absolutePath, 0)
        }
        return info?.packageName
    }

    private fun fileFor(attemptId: String): File = File(directory, "$attemptId.apk")

    private fun deleteIfPresent(file: File) {
        if (file.exists() && !file.delete()) {
            Log.w(TAG, "Cannot delete ${file.name}")
        }
    }

    private fun percent(received: Long, total: Long): Int =
        (received.toDouble() / total * MAX_PERCENT).toInt().coerceIn(0, MAX_PERCENT)

    private companion object {
        const val TAG = "RusTorApkStore"
        const val HTTP_OK = 200
        const val BUFFER_SIZE = 64 * 1024
        const val UPDATE_INTERVAL_MS = 750L
        const val MAX_PERCENT = 100
    }
}

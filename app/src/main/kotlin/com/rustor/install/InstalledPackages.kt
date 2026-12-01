package com.rustor.install

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.rustor.core.model.PackageInstallation
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject

internal class InstalledPackages @Inject constructor(@ApplicationContext private val context: Context) {
    @Suppress("DEPRECATION")
    fun read(packageName: String): PackageInstallation {
        val manager = context.packageManager

        return try {
            val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.getInstallSourceInfo(packageName).installingPackageName
            } else {
                manager.getPackageInfo(packageName, 0)
                manager.getInstallerPackageName(packageName)
            }

            if (installer == context.packageName) {
                PackageInstallation.INSTALLED_BY_RUSTOR
            } else {
                PackageInstallation.INSTALLED_ELSEWHERE
            }
        } catch (_: PackageManager.NameNotFoundException) {
            PackageInstallation.ABSENT
        } catch (_: IllegalArgumentException) {
            // На старом API пакет мог исчезнуть между двумя запросами.
            PackageInstallation.ABSENT
        }
    }

    fun changes(packageName: String): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.data?.schemeSpecificPart == packageName) {
                    trySend(Unit)
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }

        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )

        trySend(Unit)
        awaitClose { context.unregisterReceiver(receiver) }
    }
}

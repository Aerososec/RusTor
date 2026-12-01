package com.rustor.install

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rustor.core.common.dispatchers.IoDispatcher
import com.rustor.core.domain.repository.PackageOperationsRepository
import com.rustor.core.model.AppId
import com.rustor.core.model.DevicePackageState
import com.rustor.core.model.PackageAction
import com.rustor.core.model.PackageInstallation
import com.rustor.core.model.PackageProblem
import com.rustor.download.ApkDownloadStore
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.solrudev.ackpine.installer.InstallFailure
import ru.solrudev.ackpine.installer.PackageInstaller
import ru.solrudev.ackpine.installer.getSession
import ru.solrudev.ackpine.installer.parameters.InstallParameters
import ru.solrudev.ackpine.session.Failure
import ru.solrudev.ackpine.session.Session
import ru.solrudev.ackpine.session.await
import ru.solrudev.ackpine.session.parameters.Confirmation
import ru.solrudev.ackpine.uninstaller.PackageUninstaller
import ru.solrudev.ackpine.uninstaller.UninstallFailure
import ru.solrudev.ackpine.uninstaller.getSession
import ru.solrudev.ackpine.uninstaller.parameters.UninstallParameters
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private val Context.operationPreferences by preferencesDataStore(
    name = "package_operations",
)

private data class PendingSession(val action: PackageAction, val id: UUID)

private fun sessionKey(packageName: String, action: PackageAction) = stringPreferencesKey("${action.name}/$packageName")

private fun Preferences.pending(packageName: String): PendingSession? =
    PackageAction.entries.firstNotNullOfOrNull { action ->
        this[sessionKey(packageName, action)]?.let { value ->
            PendingSession(action, UUID.fromString(value))
        }
    }

@Singleton
internal class AndroidPackageOperations @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloads: ApkDownloadStore,
    private val installed: InstalledPackages,
    @IoDispatcher private val io: CoroutineDispatcher,
) : PackageOperationsRepository {

    private val installer = PackageInstaller.getInstance(context)
    private val uninstaller = PackageUninstaller.getInstance(context)
    private val preferences = context.operationPreferences

    private val scope = CoroutineScope(SupervisorJob() + io)
    private val gate = Mutex()
    private val watched = ConcurrentHashMap.newKeySet<UUID>()
    private val problems = MutableStateFlow<Map<String, PackageProblem>>(emptyMap())

    override fun observe(appId: AppId): Flow<DevicePackageState> {
        val name = appId.value
        val pending = preferences.data
            .map { it.pending(name) }
            .distinctUntilChanged()
            .onEach { ticket ->
                if (ticket != null) watch(name, ticket)
            }

        return combine(pending, installed.changes(name), problems) { ticket, _, errors ->
            DevicePackageState(
                installation = installed.read(name),
                pending = ticket?.action,
                problem = errors[name],
            )
        }.distinctUntilChanged().flowOn(io).catch { error ->
            Log.e(TAG, "Cannot observe package $name", error)
            emit(DevicePackageState(problem = PackageProblem.STORAGE))
        }
    }

    override fun start(appId: AppId, action: PackageAction) {
        val name = appId.value

        runFor(name) {
            gate.withLock {
                if (preferences.data.first().pending(name) != null) return@withLock

                setProblem(name, null)
                val session = createSession(name, action) ?: return@withLock
                val ticket = PendingSession(action, session.id)

                // await() запускает сессию. Сначала сохраняем её идентификатор.
                var saved = false
                try {
                    preferences.edit { it[sessionKey(name, action)] = session.id.toString() }
                    saved = true
                } finally {
                    if (!saved) session.cancel()
                }

                watch(name, ticket, session)
            }
        }
    }

    private suspend fun createSession(name: String, action: PackageAction): Session<*>? {
        val installation = installed.read(name)

        return when (action) {
            PackageAction.INSTALL -> {
                if (installation != PackageInstallation.ABSENT) return null
                createInstallSession(name)
            }

            PackageAction.UNINSTALL -> {
                if (installation != PackageInstallation.INSTALLED_BY_RUSTOR) return null

                val parameters = UninstallParameters.Builder(name)
                    .setConfirmation(Confirmation.IMMEDIATE)
                    .build()
                uninstaller.createSession(parameters)
            }
        }
    }

    private suspend fun createInstallSession(name: String): Session<*>? {
        if (!context.packageManager.canRequestPackageInstalls()) {
            setProblem(name, PackageProblem.SOURCE_ACCESS)
            return null
        }

        val file = downloads.apkForInstallation(name)
        if (file == null) {
            setProblem(name, PackageProblem.APK_UNAVAILABLE)
            return null
        }

        val parameters = InstallParameters.Builder(Uri.fromFile(file))
            .setConfirmation(Confirmation.IMMEDIATE)
            .build()

        return installer.createSession(parameters)
    }

    override fun continuePending(appId: AppId) {
        val name = appId.value
        runFor(name) {
            val ticket = preferences.data.first().pending(name) ?: return@runFor
            val session = findSession(ticket)

            if (session != null && ticket.id in watched) {
                // Повторный явный клик из видимой карточки, например после возврата.
                session.commit()
            }

            watch(name, ticket, session)
        }
    }

    private suspend fun findSession(ticket: PendingSession): Session<*>? = when (ticket.action) {
        PackageAction.INSTALL -> installer.getSession(ticket.id)
        PackageAction.UNINSTALL -> uninstaller.getSession(ticket.id)
    }

    private fun watch(name: String, ticket: PendingSession, knownSession: Session<*>? = null) {
        if (!watched.add(ticket.id)) return

        runFor(name) {
            try {
                val session = knownSession ?: findSession(ticket)
                val problem = if (session == null) {
                    missingSessionResult(name, ticket.action)
                } else {
                    awaitResult(session)
                }

                gate.withLock {
                    val key = sessionKey(name, ticket.action)
                    if (preferences.data.first()[key] == ticket.id.toString()) {
                        setProblem(name, problem)
                        preferences.edit { it.remove(key) }
                    }
                }
            } finally {
                watched.remove(ticket.id)
            }
        }
    }

    private fun missingSessionResult(name: String, action: PackageAction): PackageProblem? {
        val actual = installed.read(name)
        val reached = when (action) {
            PackageAction.INSTALL -> actual == PackageInstallation.INSTALLED_BY_RUSTOR
            PackageAction.UNINSTALL -> actual == PackageInstallation.ABSENT
        }
        return if (reached) null else PackageProblem.INTERRUPTED
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun awaitResult(session: Session<*>): PackageProblem? = try {
        when (val result = session.await()) {
            Session.State.Succeeded -> null
            is Session.State.Failed -> classifyFailure(result.failure)
        }
    } catch (error: CancellationException) {
        currentCoroutineContext().ensureActive()
        Log.d(TAG, "Package session ${session.id} was cancelled", error)
        PackageProblem.INTERRUPTED
    } catch (error: Exception) {
        Log.e(TAG, "Package session ${session.id} failed", error)
        classifyException(error)
    }

    private fun classifyFailure(failure: Failure): PackageProblem = when (failure) {
        is InstallFailure.Aborted, is UninstallFailure.Aborted -> PackageProblem.INTERRUPTED
        is InstallFailure.Blocked -> PackageProblem.BLOCKED
        is InstallFailure.Conflict -> PackageProblem.CONFLICT
        is InstallFailure.Incompatible, is InstallFailure.Invalid -> PackageProblem.INCOMPATIBLE
        is InstallFailure.Storage -> PackageProblem.STORAGE
        else -> PackageProblem.UNKNOWN
    }

    private fun classifyException(error: Exception): PackageProblem = when (error) {
        is SecurityException -> PackageProblem.BLOCKED
        is IOException -> PackageProblem.STORAGE
        else -> PackageProblem.UNKNOWN
    }

    private fun setProblem(name: String, problem: PackageProblem?) {
        problems.update { current ->
            if (problem == null) current - name else current + (name to problem)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun runFor(name: String, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e(TAG, "Package operation failed for $name", error)
                setProblem(name, classifyException(error))
            }
        }
    }

    private companion object {
        const val TAG = "RusTorPackages"
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class PackageOperationsModule {
    @Binds
    abstract fun bindPackageOperations(impl: AndroidPackageOperations): PackageOperationsRepository
}

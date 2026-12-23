package com.swordfish.lemuroid.app.shared.library

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.swordfish.lemuroid.app.mobile.shared.NotificationsManager
import com.swordfish.lemuroid.app.utils.android.createSyncForegroundInfo
import com.swordfish.lemuroid.lib.core.CoreDownload
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.injection.AndroidWorkerInjection
import com.swordfish.lemuroid.lib.injection.WorkerKey
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import dagger.Binds
import dagger.android.AndroidInjector
import dagger.multibindings.IntoMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import timber.log.Timber
import javax.inject.Inject

class CoreUpdateWork(context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {
    @Inject
    lateinit var retrogradeDatabase: RetrogradeDatabase

    @Inject
    lateinit var coreUpdater: CoreUpdater

    @Inject
    lateinit var coresSelection: CoresSelection

    @Inject
    lateinit var directoriesManager: DirectoriesManager

    override suspend fun doWork(): Result {
        AndroidWorkerInjection.inject(this)

        Timber.i("Starting core update/install work")

        val notificationsManager = NotificationsManager(applicationContext)

        val foregroundInfo =
            createSyncForegroundInfo(
                NotificationsManager.CORE_INSTALL_NOTIFICATION_ID,
                notificationsManager.installingCoresNotification(),
            )

        setForegroundAsync(foregroundInfo)

        return try {
            val dbCores =
                retrogradeDatabase.gameDao().selectSystems()
                    .asFlow()
                    .map { GameSystem.findById(it) }
                    .map { coresSelection.getCoreConfigForSystem(it) }
                    .filter { CoresSelection.isCoreConfigSupportedOnDevice(it) }
                    .map { it.coreID }
                    .toList()

            val selectedRemoteCores =
                GameSystem.all()
                    .filter { CoresSelection.supportedCoreConfigs(it).size > 1 }
                    .map { it to coresSelection.getCoreConfigForSystem(it) }
                    .filter { (_, config) -> CoresSelection.isCoreConfigSupportedOnDevice(config) }
                    .filter { (system, config) ->
                        config.coreID.remoteRepoZipPath != null &&
                            (
                                coresSelection.hasExplicitSelection(system) ||
                                    CoreUpdater.findDownloadedLibrary(directoriesManager, config.coreID) != null
                            )
                    }
                    .map { (_, config) -> config.coreID }

            val cores = (dbCores + selectedRemoteCores).distinct()

            coreUpdater.downloadCores(applicationContext, cores) { download ->
                setForegroundAsync(
                    createSyncForegroundInfo(
                        NotificationsManager.CORE_INSTALL_NOTIFICATION_ID,
                        notificationsManager.installingCoresNotification(download),
                    ),
                )
                setProgress(download.toProgressData())
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Timber.e(e, "Core update work failed with exception: ${e.message}")
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val PROGRESS_CORE_NAME = "core_name"
        private const val PROGRESS_POSITION = "position"
        private const val PROGRESS_TOTAL = "total"

        private fun CoreDownload.toProgressData(): Data =
            workDataOf(
                PROGRESS_CORE_NAME to coreName,
                PROGRESS_POSITION to position,
                PROGRESS_TOTAL to total,
            )

        fun readDownload(workInfo: WorkInfo): CoreDownload? =
            workInfo.progress.getString(PROGRESS_CORE_NAME)?.let {
                CoreDownload(
                    coreName = it,
                    position = workInfo.progress.getInt(PROGRESS_POSITION, 1),
                    total = workInfo.progress.getInt(PROGRESS_TOTAL, 1),
                )
            }
    }

    @dagger.Module(subcomponents = [Subcomponent::class])
    abstract class Module {
        @Binds
        @IntoMap
        @WorkerKey(CoreUpdateWork::class)
        abstract fun bindMyWorkerFactory(builder: Subcomponent.Builder): AndroidInjector.Factory<out ListenableWorker>
    }

    @dagger.Subcomponent
    interface Subcomponent : AndroidInjector<CoreUpdateWork> {
        @dagger.Subcomponent.Builder
        abstract class Builder : AndroidInjector.Builder<CoreUpdateWork>()
    }
}

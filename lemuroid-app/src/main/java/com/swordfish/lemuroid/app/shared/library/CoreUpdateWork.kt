package com.swordfish.lemuroid.app.shared.library

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.swordfish.lemuroid.app.mobile.shared.NotificationsManager
import com.swordfish.lemuroid.app.tv.shared.TVHelper
import com.swordfish.lemuroid.app.utils.android.createSyncForegroundInfo
import com.swordfish.lemuroid.lib.core.CoreDownload
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.injection.AndroidWorkerInjection
import com.swordfish.lemuroid.lib.injection.WorkerKey
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.findByName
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

        val isTV = TVHelper.isTV(applicationContext)
        val requestedNames = inputData.getStringArray(INPUT_CORE_NAMES)
        if (!isTV && requestedNames.isNullOrEmpty()) {
            Timber.i("Skipping core update work on phone without requested core list")
            return Result.success()
        }

        Timber.i("Starting core update/install work (isTV=%s)", isTV)

        val notificationsManager = NotificationsManager(applicationContext)

        val foregroundInfo =
            createSyncForegroundInfo(
                NotificationsManager.CORE_INSTALL_NOTIFICATION_ID,
                notificationsManager.installingCoresNotification(),
            )

        setForegroundAsync(foregroundInfo)

        return try {
            val cores =
                if (!requestedNames.isNullOrEmpty()) {
                    requestedNames.mapNotNull { findByName(it) }.distinct()
                } else {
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
                                coresSelection.hasExplicitSelection(system) ||
                                    CoreUpdater.findDownloadedLibrary(directoriesManager, config.coreID) != null
                            }
                            .map { (_, config) -> config.coreID }

                    (dbCores + selectedRemoteCores).distinct()
                }

            if (cores.isEmpty()) {
                return Result.success()
            }

            var lastNotifiedKey: Pair<String, Int>? = null
            val result =
                coreUpdater.downloadCores(applicationContext, cores) { download ->
                    val key = download.coreName to download.position
                    if (key != lastNotifiedKey) {
                        lastNotifiedKey = key
                        setForegroundAsync(
                            createSyncForegroundInfo(
                                NotificationsManager.CORE_INSTALL_NOTIFICATION_ID,
                                notificationsManager.installingCoresNotification(download),
                            ),
                        )
                    }
                    setProgress(download.toProgressData())
                }

            if (result.hasFailures) {
                val failureData =
                    workDataOf(
                        OUTPUT_FAILED_CORES to result.failures.map { it.coreID.coreName }.toTypedArray(),
                        OUTPUT_FAILED_ERRORS to result.failures.map { it.error.name }.toTypedArray(),
                    )
                if (isTV && runAttemptCount < 3) {
                    Result.retry()
                } else if (isTV) {
                    Result.failure(failureData)
                } else {
                    Result.success(failureData)
                }
            } else {
                Result.success()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Timber.e(e, "Core update work failed with exception: ${e.message}")
            if (isTV && runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val INPUT_CORE_NAMES = "core_names"
        const val OUTPUT_FAILED_CORES = "failed_cores"
        const val OUTPUT_FAILED_ERRORS = "failed_errors"
        private const val PROGRESS_CORE_NAME = "core_name"
        private const val PROGRESS_POSITION = "position"
        private const val PROGRESS_TOTAL = "total"
        private const val PROGRESS_PERCENT = "percent"

        fun createInputData(coreIDs: List<CoreID>): Data =
            workDataOf(
                INPUT_CORE_NAMES to coreIDs.map { it.coreName }.toTypedArray(),
            )

        private fun CoreDownload.toProgressData(): Data =
            workDataOf(
                PROGRESS_CORE_NAME to coreName,
                PROGRESS_POSITION to position,
                PROGRESS_TOTAL to total,
                PROGRESS_PERCENT to percent,
            )

        fun readDownload(workInfo: WorkInfo): CoreDownload? =
            workInfo.progress.getString(PROGRESS_CORE_NAME)?.let {
                CoreDownload(
                    coreName = it,
                    position = workInfo.progress.getInt(PROGRESS_POSITION, 1),
                    total = workInfo.progress.getInt(PROGRESS_TOTAL, 1),
                    percent = workInfo.progress.getInt(PROGRESS_PERCENT, -1),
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

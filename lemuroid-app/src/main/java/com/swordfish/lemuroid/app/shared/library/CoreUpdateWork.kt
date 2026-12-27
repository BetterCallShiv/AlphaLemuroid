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
import com.swordfish.lemuroid.lib.injection.AndroidWorkerInjection
import com.swordfish.lemuroid.lib.injection.WorkerKey
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.findByName
import dagger.Binds
import dagger.android.AndroidInjector
import dagger.multibindings.IntoMap
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import javax.inject.Inject

class CoreUpdateWork(context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {
    @Inject
    lateinit var coreUpdater: CoreUpdater

    override suspend fun doWork(): Result {
        AndroidWorkerInjection.inject(this)

        val requestedNames = inputData.getStringArray(INPUT_CORE_NAMES)
        if (requestedNames.isNullOrEmpty()) {
            Timber.i("Skipping core update work without requested core list")
            return Result.success()
        }

        Timber.i("Starting core update/install work (cores=%d)", requestedNames.size)

        val notificationsManager = NotificationsManager(applicationContext)

        val foregroundInfo =
            createSyncForegroundInfo(
                NotificationsManager.CORE_INSTALL_NOTIFICATION_ID,
                notificationsManager.installingCoresNotification(),
            )

        setForegroundAsync(foregroundInfo)

        return try {
            val cores = requestedNames.mapNotNull { findByName(it) }.distinct()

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
                Result.success(failureData)
            } else {
                Result.success()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Timber.e(e, "Core update work failed with exception: ${e.message}")
            Result.failure()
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

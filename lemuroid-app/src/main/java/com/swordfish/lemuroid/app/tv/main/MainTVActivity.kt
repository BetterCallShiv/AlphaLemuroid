package com.swordfish.lemuroid.app.tv.main

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.MissingCoresDialogState
import com.swordfish.lemuroid.app.mobile.feature.shortcuts.ShortcutsGenerator
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.resolveAppColorScheme
import com.swordfish.lemuroid.app.shared.GameInteractor
import com.swordfish.lemuroid.app.shared.game.BaseGameActivity
import com.swordfish.lemuroid.app.shared.game.GameLauncher
import com.swordfish.lemuroid.app.shared.game.GameProcessLock
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.app.shared.main.BusyActivity
import com.swordfish.lemuroid.app.shared.main.GameLaunchTaskHandler
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsManager
import com.swordfish.lemuroid.app.tv.channel.ChannelUpdateWork
import com.swordfish.lemuroid.app.tv.favorites.TVFavoritesFragment
import com.swordfish.lemuroid.app.tv.games.TVGamesFragment
import com.swordfish.lemuroid.app.tv.home.TVHomeFragment
import com.swordfish.lemuroid.app.tv.search.TVSearchFragment
import com.swordfish.lemuroid.app.tv.shared.BaseTVActivity
import com.swordfish.lemuroid.app.tv.shared.TVDialogHelper
import com.swordfish.lemuroid.app.tv.shared.TVHelper
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.coroutines.safeCollect
import com.swordfish.lemuroid.common.coroutines.safeLaunch
import com.swordfish.lemuroid.common.kotlin.NTuple3
import com.swordfish.lemuroid.lib.core.CoreDownloadFailure
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.injection.PerActivity
import com.swordfish.lemuroid.lib.injection.PerFragment
import com.swordfish.lemuroid.lib.library.covers.CustomCoverManager
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import dagger.Provides
import dagger.android.ContributesAndroidInjector
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

@OptIn(DelicateCoroutinesApi::class)
class MainTVActivity : BaseTVActivity(), BusyActivity {
    @Inject
    lateinit var gameLaunchTaskHandler: GameLaunchTaskHandler

    @Inject
    lateinit var gameInteractor: GameInteractor

    @Inject
    lateinit var retrogradeDb: RetrogradeDatabase

    @Inject
    lateinit var coresSelection: CoresSelection

    @Inject
    lateinit var coreUpdater: CoreUpdater

    @Inject
    lateinit var directoriesManager: DirectoriesManager

    var mainViewModel: MainTVViewModel? = null

    private var storageDeniedDialog: AlertDialog? = null
    private var activeCorePromptDialog: AlertDialog? = null
    private var activeCorePromptKey: Any? = null
    private var selectedMissingCoreNames: Set<String>? = null

    private val appSettingsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (!hasLegacyPermissions()) {
                showStorageDeniedDialog()
            }
        }

    private val legacyPermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val readGranted =
                permissions[Manifest.permission.READ_EXTERNAL_STORAGE] == true ||
                    ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                    ) == PackageManager.PERMISSION_GRANTED
            if (!readGranted) {
                if (shouldShowRequestPermissionRationale(Manifest.permission.READ_EXTERNAL_STORAGE)) {
                    finish()
                } else {
                    showStorageDeniedDialog()
                }
            } else if (ExternalStorageHelper.consumePermissionTransitionRequiringRescan(this)) {
                LibraryIndexScheduler.scheduleLibrarySync(applicationContext)
            }
        }

    override fun activity(): Activity = this

    override fun isBusy(): Boolean = mainViewModel?.inProgress?.value ?: false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tv_main)

        val factory =
            MainTVViewModel.Factory(
                applicationContext,
                retrogradeDb,
                coresSelection,
                coreUpdater,
                directoriesManager,
            )
        mainViewModel = ViewModelProvider(this, factory)[MainTVViewModel::class.java]

        val loadingProgress = findViewById<View>(R.id.tv_loading)
        val loadingStatus = findViewById<TextView>(R.id.tv_loading_status)
        styleLoadingStatusPill(loadingStatus)

        launchOnState(Lifecycle.State.CREATED) {
            mainViewModel?.inProgress?.safeCollect {
                loadingProgress.isVisible = it
            }
        }

        launchOnState(Lifecycle.State.STARTED) {
            mainViewModel?.libraryStep?.safeCollect { step ->
                when (step) {
                    is PendingOperationsMonitor.LibraryStep.DownloadingCore -> {
                        val dl = step.download
                        val base =
                            getString(
                                R.string.core_download_progress,
                                dl.coreName,
                                dl.position,
                                dl.total,
                            )
                        loadingStatus.text =
                            if (dl.percent in 0..100) {
                                "$base · ${getString(R.string.core_download_progress_percent, dl.percent)}"
                            } else {
                                base
                            }
                        loadingStatus.isVisible = true
                    }
                    else -> {
                        loadingStatus.isVisible = false
                    }
                }
            }
        }

        launchOnState(Lifecycle.State.RESUMED) {
            val vm = mainViewModel ?: return@launchOnState
            combine(
                vm.missingCoresDialogState,
                vm.coreDownloadFailures,
                GameLauncher.launchDialogOpen,
                ::NTuple3,
            ).safeCollect { (missingState, failures, launchDialogOpen) ->
                renderCorePromptDialogs(missingState, failures, launchDialogOpen)
            }
        }

        ensureLegacyStoragePermissionsIfNeeded()
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        when (requestCode) {
            BaseGameActivity.REQUEST_PLAY_GAME -> {
                val isRestart = data?.extras?.getBoolean(BaseGameActivity.PLAY_GAME_RESULT_RESTART) == true
                val exitApp = data?.extras?.getBoolean(BaseGameActivity.PLAY_GAME_RESULT_EXIT_APP) == true
                GlobalScope.safeLaunch {
                    runCatching {
                        gameLaunchTaskHandler.handleGameFinish(false, this@MainTVActivity, resultCode, data)
                        ChannelUpdateWork.enqueue(applicationContext)
                    }.onFailure { Timber.e(it, "Failed to handle game finish") }
                    if (exitApp) {
                        withContext(Dispatchers.Main) {
                            finishAndRemoveTask()
                        }
                    } else if (isRestart) {
                        val game = data?.extras?.getSerializable(BaseGameActivity.PLAY_GAME_RESULT_GAME) as? Game
                        val loadSave = data?.extras?.getBoolean(BaseGameActivity.PLAY_GAME_RESULT_LOAD_SAVE) == true
                        if (game != null) {
                            GameProcessLock.waitForProcessExit(applicationContext)
                            withContext(Dispatchers.Main) {
                                if (loadSave) {
                                    gameInteractor.onGamePlay(game)
                                } else {
                                    gameInteractor.onGameRestart(game)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (storageDeniedDialog != null && hasLegacyPermissions()) {
            dismissStorageDeniedDialog()
        }
        mainViewModel?.refreshOnResume()
        RetroAchievementsManager.sendWaitingUnlocks(this)
        if (ExternalStorageHelper.consumePermissionTransitionRequiringRescan(this)) {
            LibraryIndexScheduler.scheduleLibrarySync(applicationContext)
        }
    }

    override fun onPause() {
        dismissActiveCorePromptDialog()
        super.onPause()
    }

    override fun onDestroy() {
        dismissActiveCorePromptDialog()
        dismissStorageDeniedDialog()
        super.onDestroy()
    }

    private fun styleLoadingStatusPill(view: TextView) {
        val scheme = resolveAppColorScheme(this)
        val radius =
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                8f,
                resources.displayMetrics,
            )
        view.setTextColor(scheme.onSurface.toArgb())
        view.background =
            GradientDrawable().apply {
                cornerRadius = radius
                setColor(scheme.surfaceContainerHigh.toArgb())
            }
    }

    private fun renderCorePromptDialogs(
        missingState: MissingCoresDialogState,
        failures: List<CoreDownloadFailure>,
        launchDialogOpen: Boolean,
    ) {
        if (isFinishing || isDestroyed || launchDialogOpen || storageDeniedDialog?.isShowing == true) {
            dismissActiveCorePromptDialog()
            return
        }

        val vm = mainViewModel ?: return
        val showMissing = missingState.visible && missingState.missingCores.isNotEmpty()
        val showFailures = !showMissing && failures.isNotEmpty()

        when {
            showMissing -> {
                val promptKey = missingState.missingCores to missingState.manifestError
                if (activeCorePromptKey == promptKey && activeCorePromptDialog?.isShowing == true) {
                    return
                }
                dismissActiveCorePromptDialog()
                val defaultNames = missingState.missingCores.map { it.coreID.coreName }.toSet()
                val preservedSelection =
                    selectedMissingCoreNames?.intersect(defaultNames) ?: defaultNames
                selectedMissingCoreNames = preservedSelection
                activeCorePromptDialog =
                    TVDialogHelper.showMissingCoresDialog(
                        activity = this,
                        missingCores = missingState.missingCores,
                        manifestError = missingState.manifestError,
                        initialSelectedCoreNames = preservedSelection,
                        onSelectionChanged = { selectedMissingCoreNames = it },
                        onDownload = { selected, unselected ->
                            selectedMissingCoreNames = null
                            activeCorePromptDialog = null
                            activeCorePromptKey = null
                            vm.onMissingCoresDownload(selected, unselected)
                        },
                        onLater = {
                            selectedMissingCoreNames = null
                            activeCorePromptDialog = null
                            activeCorePromptKey = null
                            vm.onMissingCoresLater()
                        },
                        onRetryManifest = { vm.retryMissingCoresManifest() },
                    )
                activeCorePromptKey = promptKey
            }
            showFailures -> {
                if (activeCorePromptKey == failures && activeCorePromptDialog?.isShowing == true) {
                    return
                }
                dismissActiveCorePromptDialog()
                activeCorePromptDialog =
                    TVDialogHelper.showCoreDownloadFailuresDialog(
                        activity = this,
                        failures = failures,
                        onRetry = { coreIDs ->
                            activeCorePromptDialog = null
                            activeCorePromptKey = null
                            vm.onRetryFailedCoreDownloads(coreIDs)
                        },
                        onDismiss = {
                            activeCorePromptDialog = null
                            activeCorePromptKey = null
                            vm.onDismissCoreDownloadFailures()
                        },
                    )
                activeCorePromptKey = failures
            }
            else -> {
                selectedMissingCoreNames = null
                dismissActiveCorePromptDialog()
            }
        }
    }

    private fun dismissActiveCorePromptDialog() {
        activeCorePromptDialog?.let { dialog ->
            runCatching {
                if (dialog.isShowing) {
                    dialog.dismiss()
                }
            }
        }
        activeCorePromptDialog = null
        activeCorePromptKey = null
    }

    private fun showStorageDeniedDialog() {
        if (storageDeniedDialog?.isShowing == true) return
        storageDeniedDialog =
            TVDialogHelper.showConfirmDialog(
                activity = this,
                title = getString(R.string.tv_storage_denied_title),
                message = getString(R.string.tv_storage_denied_message),
                positiveLabel = getString(R.string.tv_storage_denied_open_settings),
                negativeLabel = getString(R.string.close),
                onConfirm = {
                    TVDialogHelper.openAppDetailsSettings(this) { intent ->
                        appSettingsLauncher.launch(intent)
                    }
                },
                onCancel = { finish() },
            )
    }

    private fun dismissStorageDeniedDialog() {
        storageDeniedDialog?.dismiss()
        storageDeniedDialog = null
    }

    private fun ensureLegacyStoragePermissionsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ||
            TVHelper.isSAFSupported(this) ||
            hasLegacyPermissions()
        ) {
            return
        }

        legacyPermissionsLauncher.launch(
            arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ),
        )
    }

    private fun hasLegacyPermissions(): Boolean {
        val readGranted =
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        val writeGranted =
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        return readGranted && writeGranted
    }

    @dagger.Module
    abstract class Module {
        @PerFragment
        @ContributesAndroidInjector(modules = [TVHomeFragment.Module::class])
        abstract fun tvHomeFragment(): TVHomeFragment

        @PerFragment
        @ContributesAndroidInjector(modules = [TVGamesFragment.Module::class])
        abstract fun tvGamesFragment(): TVGamesFragment

        @PerFragment
        @ContributesAndroidInjector(modules = [TVSearchFragment.Module::class])
        abstract fun tvSearchFragment(): TVSearchFragment

        @PerFragment
        @ContributesAndroidInjector(modules = [TVFavoritesFragment.Module::class])
        abstract fun tvFavoritesFragment(): TVFavoritesFragment

        @dagger.Module
        companion object {
            @Provides
            @PerActivity
            @JvmStatic
            fun gameInteractor(
                activity: MainTVActivity,
                retrogradeDb: RetrogradeDatabase,
                shortcutsGenerator: ShortcutsGenerator,
                gameLauncher: GameLauncher,
                customCoverManager: CustomCoverManager,
            ) = GameInteractor(activity, retrogradeDb, true, shortcutsGenerator, gameLauncher, customCoverManager)
        }
    }
}

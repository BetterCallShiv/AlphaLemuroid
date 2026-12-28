package com.swordfish.lemuroid.app.tv.settings

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.SystemClock
import android.provider.DocumentsContract
import android.view.InputDevice
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import androidx.leanback.preference.LeanbackPreferenceFragmentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import androidx.preference.SeekBarPreference
import androidx.preference.SwitchPreference
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.library.LibraryIndexScheduler
import com.swordfish.lemuroid.app.shared.library.PendingOperationsMonitor
import com.swordfish.lemuroid.app.shared.settings.DisplayFilterCatalog
import com.swordfish.lemuroid.app.shared.settings.HDModeQuality
import com.swordfish.lemuroid.app.shared.settings.SaveSyncPreferences
import com.swordfish.lemuroid.app.shared.settings.SettingsInteractor
import com.swordfish.lemuroid.app.shared.settings.StorageFrameworkPickerLauncher
import com.swordfish.lemuroid.app.tv.folderpicker.TVFolderPickerActivity
import com.swordfish.lemuroid.app.tv.shared.TVDialogHelper
import com.swordfish.lemuroid.app.tv.shared.TVHelper
import com.swordfish.lemuroid.app.utils.android.getGLSLVersion
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.coroutines.safeCollect
import com.swordfish.lemuroid.common.kotlin.NTuple2
import com.swordfish.lemuroid.common.kotlin.NTuple3
import com.swordfish.lemuroid.common.kotlin.NTuple5
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.LemuroidLibrary
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.savesync.SaveSyncManager
import com.swordfish.lemuroid.lib.storage.DataFolderMigrationManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.local.ExternalStorageHelper
import dagger.android.support.AndroidSupportInjection
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

class TVSettingsFragment : LeanbackPreferenceFragmentCompat() {
    @Inject
    lateinit var settingsInteractor: SettingsInteractor

    @Inject
    lateinit var biosPreferences: BiosPreferences

    @Inject
    lateinit var gamePadPreferencesHelper: GamePadPreferencesHelper

    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    @Inject
    lateinit var coresSelectionPreferences: CoresSelectionPreferences

    @Inject
    lateinit var saveSyncManager: SaveSyncManager

    @Inject
    lateinit var directoriesManager: DirectoriesManager

    @Inject
    lateinit var dataFolderMigrationManager: DataFolderMigrationManager

    @Inject
    lateinit var lemuroidLibrary: LemuroidLibrary

    @Inject
    lateinit var coresSelection: CoresSelection

    @Inject
    lateinit var coreUpdater: CoreUpdater

    lateinit var saveSyncPreferences: SaveSyncPreferences

    private lateinit var settingsViewModel: SettingsViewModel
    private var coresSelectionViewModel: CoresSelectionViewModel? = null

    private val dataFolderDialogController = TVDataFolderDialogController()
    private var transientDialog: AlertDialog? = null

    private val dynamicRomFolderPrefs = mutableListOf<Preference>()
    private val romFolderUriByPrefKey = mutableMapOf<String, Pair<String, String>>()
    private var lastRenderedRomFolders: List<String>? = null
    private var currentScanInProgress: Boolean = false
    private var currentDataRootStatus: DirectoriesManager.DataRootStatus =
        DirectoriesManager.DataRootStatus.DEFAULT

    private var safRomPickerLaunchedAtMs: Long = 0L
    private var safDataPickerLaunchedAtMs: Long = 0L
    private var allFilesSettingsLaunchedAtMs: Long = 0L

    private val allFilesSettingsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            val elapsed = SystemClock.elapsedRealtime() - allFilesSettingsLaunchedAtMs
            val hadLaunchTimestamp = allFilesSettingsLaunchedAtMs > 0L
            allFilesSettingsLaunchedAtMs = 0L

            settingsViewModel.updatePermissions()
            val ctx = context ?: return@registerForActivityResult
            if (hadLaunchTimestamp &&
                elapsed < IMMEDIATE_CANCEL_THRESHOLD_MS &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                !ExternalStorageHelper.hasAllFilesAccess(ctx)
            ) {
                showAllFilesUnavailableDialog()
            }
        }

    private val legacyStoragePermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            if (permissions.values.all { it }) {
                settingsViewModel.updatePermissions()
            } else {
                val ctx = context ?: return@registerForActivityResult
                TVDialogHelper.openAppDetailsSettings(ctx) { intent ->
                    allFilesSettingsLauncher.launch(intent)
                }
            }
        }

    private val safRomFolderLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val elapsed = SystemClock.elapsedRealtime() - safRomPickerLaunchedAtMs
            val hadLaunchTimestamp = safRomPickerLaunchedAtMs > 0L
            safRomPickerLaunchedAtMs = 0L

            if (result.resultCode == Activity.RESULT_OK) {
                val uri = result.data?.data
                if (uri != null) {
                    val ctx = context ?: return@registerForActivityResult
                    takePersistableUriPermission(ctx, uri)
                    StorageFrameworkPickerLauncher.addFolder(ctx, uri.toString())
                }
                return@registerForActivityResult
            }

            if (result.resultCode == Activity.RESULT_CANCELED &&
                result.data == null &&
                hadLaunchTimestamp &&
                elapsed < IMMEDIATE_CANCEL_THRESHOLD_MS
            ) {
                launchLegacyRomFolderPickerOrPromptPermission()
            }
        }

    private val tvRomFolderLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val path = result.data?.getStringExtra(TVFolderPickerActivity.RESULT_DIRECTORY_PATH)
                val ctx = context
                if (!path.isNullOrBlank() && ctx != null) {
                    val resolved = runCatching { File(path).canonicalFile }.getOrElse { File(path) }
                    StorageFrameworkPickerLauncher.addFolder(ctx, Uri.fromFile(resolved).toString())
                }
            }
        }

    private val safDataFolderLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val elapsed = SystemClock.elapsedRealtime() - safDataPickerLaunchedAtMs
            val hadLaunchTimestamp = safDataPickerLaunchedAtMs > 0L
            safDataPickerLaunchedAtMs = 0L

            if (result.resultCode == Activity.RESULT_OK) {
                val uri = result.data?.data
                if (uri != null) {
                    settingsViewModel.onChangeDataFolderPicked(uri)
                }
                return@registerForActivityResult
            }

            if (result.resultCode == Activity.RESULT_CANCELED &&
                result.data == null &&
                hadLaunchTimestamp &&
                elapsed < IMMEDIATE_CANCEL_THRESHOLD_MS
            ) {
                launchTVDataFolderPicker()
            }
        }

    private val tvDataFolderLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val path = result.data?.getStringExtra(TVFolderPickerActivity.RESULT_DIRECTORY_PATH)
                if (!path.isNullOrBlank()) {
                    val resolved = runCatching { File(path).canonicalFile }.getOrElse { File(path) }
                    settingsViewModel.onChangeDataFolderPicked(Uri.fromFile(resolved))
                }
            }
        }

    override fun onAttach(context: Context) {
        AndroidSupportInjection.inject(this)

        saveSyncPreferences = SaveSyncPreferences(saveSyncManager)

        super.onAttach(context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val factory =
            SettingsViewModel.Factory(
                requireContext().applicationContext,
                settingsInteractor,
                saveSyncManager,
                directoriesManager,
                dataFolderMigrationManager,
                lemuroidLibrary,
            )
        settingsViewModel = ViewModelProvider(requireActivity(), factory)[SettingsViewModel::class.java]
        super.onCreate(savedInstanceState)
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)

        launchOnState(Lifecycle.State.CREATED) {
            val gamePadStatus =
                combine(
                    inputDeviceManager.getGamePadsObservable(),
                    inputDeviceManager.getEnabledInputsObservable(),
                    ::NTuple2,
                )

            gamePadStatus
                .distinctUntilChanged()
                .collect { (pads, enabledPads) -> addGamePadBindingsScreen(pads, enabledPads) }
        }

        launchOnState(Lifecycle.State.RESUMED) {
            inputDeviceManager.getEnabledInputsObservable()
                .distinctUntilChanged()
                .collect { refreshGamePadBindingsScreen(it) }
        }

        launchOnState(Lifecycle.State.RESUMED) {
            getSaveSyncScreen()?.let { screen ->
                PendingOperationsMonitor(requireContext())
                    .anySaveOperationInProgress()
                    .safeCollect { syncInProgress ->
                        saveSyncPreferences.updatePreferences(screen, syncInProgress)
                    }
            }
        }

        if (isStorageSubScreen()) {
            launchOnState(Lifecycle.State.STARTED) {
                combine(
                    settingsViewModel.uiState,
                    settingsViewModel.indexingInProgress,
                    settingsViewModel.anyBackgroundOperationInProgress,
                    settingsViewModel.directoryScanInProgress,
                    settingsViewModel.dataFolderUiState,
                    ::NTuple5,
                ).safeCollect { (state, indexingInProgress, anyOpInProgress, scanInProgress, dataFolderState) ->
                    updateStorageSubScreenPreferences(
                        state = state,
                        indexingInProgress = indexingInProgress,
                        anyOpInProgress = anyOpInProgress,
                        scanInProgress = scanInProgress,
                        dataFolderState = dataFolderState,
                    )
                }
            }

            launchOnState(Lifecycle.State.STARTED) {
                settingsViewModel.dataFolderUiState.safeCollect { dataFolderState ->
                    val hostActivity = activity ?: return@safeCollect
                    val successMessage = dataFolderState.successMessage
                    if (!successMessage.isNullOrBlank()) {
                        Toast.makeText(hostActivity, successMessage, Toast.LENGTH_SHORT).show()
                        settingsViewModel.consumeSuccessMessage()
                    }
                    dataFolderDialogController.render(
                        activity = hostActivity,
                        uiState = dataFolderState,
                        internalRomsPath = directoriesManager.getInternalRomsDirectory().absolutePath,
                        callbacks =
                            TVDataFolderDialogController.Callbacks(
                                onGrantAllFilesAccess = {
                                    settingsViewModel.dismissAllFilesDialog()
                                    requestAllFilesAccess()
                                },
                                onDismissAllFilesDialog = {
                                    settingsViewModel.dismissAllFilesDialog()
                                },
                                onConfirmMove = { resolution ->
                                    settingsViewModel.confirmPendingMigration(resolution)
                                },
                                onConfirmUnreachableSwitch = {
                                    settingsViewModel.confirmUnreachableSwitch()
                                },
                                onCancelPendingMigration = {
                                    settingsViewModel.cancelPendingMigration()
                                },
                                onCancelRunningMigration = {
                                    settingsViewModel.cancelRunningMigration()
                                },
                                onDismissError = {
                                    settingsViewModel.dismissError()
                                },
                            ),
                    )
                }
            }
        } else if (isCoreManagerSubScreen()) {
            val coreManagerVm = getOrCreateCoresSelectionViewModel()
            launchOnState(Lifecycle.State.STARTED) {
                combine(
                    coreManagerVm.getSelectedCores(),
                    coreManagerVm.updatesState,
                    coreManagerVm.indexingInProgress,
                    ::NTuple3,
                ).safeCollect { (selectedCores, updatesState, indexingInProgress) ->
                    getCoresSelectionScreen()?.let { screen ->
                        val appContext = requireContext().applicationContext
                        coresSelectionPreferences.updatePreferences(
                            preferenceScreen = screen,
                            selectedCores = selectedCores,
                            updatesState = updatesState,
                            indexingInProgress = indexingInProgress,
                            supportsInAppUpdates = coreManagerVm.supportsInAppUpdates,
                            callbacks =
                                CoresSelectionPreferences.Callbacks(
                                    onCheckForUpdates = { coreManagerVm.checkForUpdates() },
                                    onUpdateAll = { coreManagerVm.updateAll() },
                                    onUpdateCore = { coreManagerVm.updateCore(it) },
                                    onDownloadRemoteCore = { coreManagerVm.downloadRemoteCore(it, appContext) },
                                    onRevertCore = { coreManagerVm.revertBundledCore(it) },
                                    onDeleteCore = { coreManagerVm.deleteRemoteCore(it) },
                                    onChangeCore = { system, config ->
                                        coreManagerVm.changeCore(system, config, appContext)
                                    },
                                ),
                            recyclerView = listView,
                        )
                    }
                }
            }
        } else if (arguments?.getString(ARG_PREFERENCE_ROOT) == null) {
            launchOnState(Lifecycle.State.STARTED) {
                combine(
                    settingsViewModel.uiState,
                    settingsViewModel.directoryScanInProgress,
                    ::NTuple2,
                ).safeCollect { (state, scanInProgress) ->
                    updateRootStorageSummary(state, scanInProgress)
                }
            }
        }
    }

    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        preferenceManager.preferenceDataStore =
            SharedPreferencesHelper.getSharedPreferencesDataStore(requireContext())
        setPreferencesFromResource(R.xml.tv_settings, rootKey)

        findPreference<SeekBarPreference>(getString(R.string.pref_key_hd_mode_quality))?.summaryProvider =
            Preference.SummaryProvider<SeekBarPreference> { preference ->
                val tierLabel = getString(HDModeQuality.parse(preference.value).labelResId())
                "${getString(R.string.settings_description_hd_quality)} ($tierLabel)"
            }

        findPreference<SwitchPreference>(getString(R.string.pref_key_vita_exit_warning))?.isVisible =
            CoresSelection.supportedCoreConfigs(GameSystem.findById(SystemID.PSVITA.dbname)).isNotEmpty()

        bindGameplayPreferences()

        val isGles3 = requireContext().getGLSLVersion() >= 3
        if (!isGles3) {
            findPreference<SwitchPreference>(getString(R.string.pref_key_motion_blur_mix_frames))?.apply {
                isEnabled = false
                summary = getString(R.string.shader_filter_gles2_note)
            }
            findPreference<SwitchPreference>(getString(R.string.pref_key_cas_sharpening))?.apply {
                isEnabled = false
                summary = getString(R.string.shader_filter_cas_gles2_note)
            }
            findPreference<ListPreference>(getString(R.string.pref_key_shader_filter))?.let { pref ->
                DisplayFilterCatalog.applyDeviceFilter(pref, false)
            }
        }

        getBiosInfoPreferenceScreen()?.let {
            biosPreferences.addBiosPreferences(it)
        }

        getAdvancedSettingsPreferenceScreen()?.let {
            AdvancedSettingsPreferences.updateCachePreferences(it)
        }

        getSaveSyncScreen()?.let {
            if (saveSyncManager.isSupported()) {
                saveSyncPreferences.addSaveSyncPreferences(it)
            }
            it.isVisible = saveSyncManager.isSupported()
        }
    }

    override fun onResume() {
        super.onResume()
        settingsViewModel.updatePermissions()
        syncGameplayPreferences()
        if (isCoreManagerSubScreen()) {
            coresSelectionViewModel?.refreshGameRunningState()
        }
        refreshSaveSyncScreen()
    }

    override fun onDestroyView() {
        dataFolderDialogController.dismiss()
        coresSelectionPreferences.dismissDialogs()
        dismissTransientDialog()
        super.onDestroyView()
    }

    private fun bindGameplayPreferences() {
        val ctx = context ?: return
        val prefs = SharedPreferencesHelper.getSharedPreferences(ctx)
        val ffKey = getString(R.string.pref_key_fast_forward_speed)
        val rewindSpeedKey = getString(R.string.pref_key_rewind_speed)
        val rewindBufferKey = getString(R.string.pref_key_rewind_buffer_mb)

        findPreference<ListPreference>(ffKey)?.setOnPreferenceChangeListener { _, newValue ->
            val speed = (newValue as? String)?.toIntOrNull()?.coerceIn(2, 10) ?: 2
            prefs.edit().putInt(ffKey, speed).apply()
            true
        }

        findPreference<ListPreference>(rewindSpeedKey)?.setOnPreferenceChangeListener { _, newValue ->
            val speed = (newValue as? String)?.toIntOrNull()?.coerceIn(1, 3) ?: 1
            prefs.edit().putString(rewindSpeedKey, speed.toString()).apply()
            true
        }

        findPreference<ListPreference>(rewindBufferKey)?.setOnPreferenceChangeListener { _, newValue ->
            val bufferMb = (newValue as? String)?.toIntOrNull()?.coerceIn(32, 256) ?: 64
            prefs.edit().putString(rewindBufferKey, bufferMb.toString()).apply()
            true
        }

        syncGameplayPreferences()
    }

    private fun syncGameplayPreferences() {
        val ctx = context ?: return
        val prefs = SharedPreferencesHelper.getSharedPreferences(ctx)

        val ffKey = getString(R.string.pref_key_fast_forward_speed)
        findPreference<ListPreference>(ffKey)?.let { pref ->
            val stored = readIntOrStringInt(prefs, ffKey, 2)
            val resolved =
                if (stored in FAST_FORWARD_SPEED_OPTIONS) {
                    stored
                } else {
                    FAST_FORWARD_SPEED_OPTIONS.minByOrNull { kotlin.math.abs(it - stored) } ?: 2
                }
            pref.value = resolved.toString()
        }

        val rewindSpeedKey = getString(R.string.pref_key_rewind_speed)
        findPreference<ListPreference>(rewindSpeedKey)?.let { pref ->
            val stored = readIntOrStringInt(prefs, rewindSpeedKey, 1).coerceIn(1, 3)
            pref.value = stored.toString()
        }

        val rewindBufferKey = getString(R.string.pref_key_rewind_buffer_mb)
        findPreference<ListPreference>(rewindBufferKey)?.let { pref ->
            val stored = readIntOrStringInt(prefs, rewindBufferKey, 64)
            val resolved =
                if (stored in REWIND_BUFFER_OPTIONS) {
                    stored
                } else {
                    REWIND_BUFFER_OPTIONS.minByOrNull { kotlin.math.abs(it - stored) } ?: 64
                }
            pref.value = resolved.toString()
        }
    }

    private fun readIntOrStringInt(
        prefs: android.content.SharedPreferences,
        key: String,
        defaultValue: Int,
    ): Int {
        if (!prefs.contains(key)) return defaultValue
        val asInt = runCatching { prefs.getInt(key, Int.MIN_VALUE) }.getOrNull()
        if (asInt != null && asInt != Int.MIN_VALUE) return asInt
        val asStr = runCatching { prefs.getString(key, null) }.getOrNull()?.toIntOrNull()
        return asStr ?: defaultValue
    }

    private fun isStorageSubScreen(): Boolean {
        return arguments?.getString(ARG_PREFERENCE_ROOT) == getString(R.string.pref_key_open_storage_settings)
    }

    private fun isCoreManagerSubScreen(): Boolean {
        return arguments?.getString(ARG_PREFERENCE_ROOT) == getString(R.string.pref_key_open_cores_selection)
    }

    private fun getOrCreateCoresSelectionViewModel(): CoresSelectionViewModel {
        return coresSelectionViewModel ?: run {
            val factory =
                CoresSelectionViewModel.Factory(
                    requireContext().applicationContext,
                    coresSelection,
                    coreUpdater,
                    directoriesManager,
                )
            ViewModelProvider(requireActivity(), factory)[CoresSelectionViewModel::class.java]
                .also { coresSelectionViewModel = it }
        }
    }

    private fun getStoragePreferenceScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_open_storage_settings))
    }

    private fun getGamePadPreferenceScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_open_gamepad_settings))
    }

    private fun getSaveSyncScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_open_save_sync_settings))
    }

    private fun getCoresSelectionScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_open_cores_selection))
    }

    private fun getBiosInfoPreferenceScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_display_bios_info))
    }

    private fun getAdvancedSettingsPreferenceScreen(): PreferenceScreen? {
        return findPreference(resources.getString(R.string.pref_key_advanced_settings))
    }

    private fun updateRootStorageSummary(
        state: SettingsViewModel.State,
        scanInProgress: Boolean,
    ) {
        val screen = getStoragePreferenceScreen() ?: return
        val hasWarning =
            state.dataRootStatus == DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS ||
                state.dataRootStatus == DirectoriesManager.DataRootStatus.CUSTOM_UNAVAILABLE
        val folderCount = state.currentDirectories.size
        screen.summary =
            when {
                hasWarning -> getString(R.string.settings_hub_summary_storage_warning)
                scanInProgress -> getString(R.string.settings_hub_summary_storage_rescanning)
                folderCount == 0 && state.customDataFolderPath == null ->
                    getString(R.string.settings_hub_summary_storage_no_folders)
                state.customDataFolderPath != null ->
                    getString(R.string.settings_hub_summary_storage_folders_custom, folderCount)
                else ->
                    getString(R.string.settings_hub_summary_storage_folders_default, folderCount)
            }
    }

    private fun updateStorageSubScreenPreferences(
        state: SettingsViewModel.State,
        indexingInProgress: Boolean,
        anyOpInProgress: Boolean,
        scanInProgress: Boolean,
        dataFolderState: SettingsViewModel.DataFolderUiState,
    ) {
        val context = context ?: return
        currentScanInProgress = scanInProgress
        currentDataRootStatus = state.dataRootStatus

        val sortedFolders = state.currentDirectories.sortedBy { formatFolderPath(it).lowercase() }
        val romCategory = findPreference<PreferenceCategory>(getString(R.string.pref_key_tv_rom_folders_category))
        if (romCategory != null && lastRenderedRomFolders != sortedFolders) {
            for (i in romCategory.preferenceCount - 1 downTo 0) {
                val pref = romCategory.getPreference(i)
                if (pref.key?.startsWith(ROM_FOLDER_PREF_KEY_PREFIX) == true) {
                    romCategory.removePreference(pref)
                }
            }
            dynamicRomFolderPrefs.clear()
            romFolderUriByPrefKey.clear()

            sortedFolders.forEachIndexed { index, folderUri ->
                val formattedPath = formatFolderPath(folderUri)
                val displayName = resolveFolderDisplayName(context, folderUri, formattedPath)
                val prefKey = "$ROM_FOLDER_PREF_KEY_PREFIX$index"
                val folderPref =
                    Preference(context).apply {
                        key = prefKey
                        title = displayName
                        summary = formattedPath
                        order = index
                        isIconSpaceReserved = false
                        isEnabled = !indexingInProgress
                    }
                romCategory.addPreference(folderPref)
                dynamicRomFolderPrefs.add(folderPref)
                romFolderUriByPrefKey[prefKey] = folderUri to displayName
            }
            lastRenderedRomFolders = sortedFolders
        } else {
            dynamicRomFolderPrefs.forEach { it.isEnabled = !indexingInProgress }
        }

        findPreference<Preference>(getString(R.string.pref_key_tv_add_rom_folder))?.apply {
            isEnabled = !indexingInProgress
            summary = if (sortedFolders.isEmpty()) getString(R.string.no_rom_folders) else null
        }

        findPreference<Preference>(getString(R.string.pref_key_tv_all_files_access))?.apply {
            isEnabled = !indexingInProgress
            summary =
                when {
                    state.hasAllFilesAccess ->
                        getString(R.string.settings_description_all_files_access_granted)
                    !TVHelper.hasManageAllFilesAccessScreen(context) ->
                        getString(R.string.tv_all_files_unavailable_summary)
                    else ->
                        getString(R.string.home_all_files_message)
                }
        }

        findPreference<Preference>(getString(R.string.pref_key_rescan))?.apply {
            title = getString(if (scanInProgress) R.string.stop else R.string.rescan)
            isEnabled = scanInProgress || !indexingInProgress
        }

        val activePath = state.customDataFolderPath
        val dataFolderStatusSummary =
            when (state.dataRootStatus) {
                DirectoriesManager.DataRootStatus.DEFAULT ->
                    "${getString(R.string.settings_data_folder_default)} — ${getString(R.string.settings_data_folder_description)}"
                DirectoriesManager.DataRootStatus.CUSTOM_ACCESSIBLE ->
                    activePath ?: getString(R.string.settings_data_folder_default)
                DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS ->
                    getString(R.string.settings_data_folder_status_missing_permission, activePath.orEmpty())
                DirectoriesManager.DataRootStatus.CUSTOM_UNAVAILABLE ->
                    getString(R.string.settings_data_folder_status_unavailable, activePath.orEmpty())
            }

        findPreference<Preference>(getString(R.string.pref_key_tv_data_folder_status))?.apply {
            summary = dataFolderStatusSummary
        }

        val isDataFolderBusy = anyOpInProgress || dataFolderState.isInspecting || dataFolderState.isMigrating
        findPreference<Preference>(getString(R.string.pref_key_tv_change_data_folder))?.apply {
            isEnabled = !isDataFolderBusy
        }
        findPreference<Preference>(getString(R.string.pref_key_tv_reset_data_folder))?.apply {
            isVisible = activePath != null
            isEnabled = !isDataFolderBusy
        }
    }

    private fun addGamePadBindingsScreen(
        gamePads: List<InputDevice>,
        enabledGamePads: List<InputDevice>,
    ) {
        lifecycleScope.launch {
            getGamePadPreferenceScreen()?.let {
                it.removeAll()
                gamePadPreferencesHelper.addGamePadsPreferencesToScreen(
                    it.context,
                    it,
                    gamePads,
                    enabledGamePads,
                )
            }
        }
    }

    private fun refreshGamePadBindingsScreen(enabledGamePads: List<InputDevice>) {
        lifecycleScope.launch {
            getGamePadPreferenceScreen()?.let {
                gamePadPreferencesHelper.refreshGamePadsPreferencesToScreen(it, enabledGamePads)
            }
        }
    }

    private fun refreshSaveSyncScreen() {
        getSaveSyncScreen()?.let {
            saveSyncPreferences.updatePreferences(it, false)
        }
    }

    override fun onPreferenceTreeClick(preference: Preference): Boolean {
        if (saveSyncPreferences.onPreferenceTreeClick(activity, preference)) {
            return true
        }
        if (isCoreManagerSubScreen() && coresSelectionPreferences.onPreferenceTreeClick(activity, preference)) {
            return true
        }

        val key = preference.key
        if (key != null && key.startsWith(ROM_FOLDER_PREF_KEY_PREFIX)) {
            romFolderUriByPrefKey[key]?.let { (folderUri, displayName) ->
                showRemoveRomFolderDialog(folderUri, displayName)
                return true
            }
        }

        when (key) {
            getString(R.string.pref_key_tv_add_rom_folder) -> {
                handleAddRomFolderClick()
                return true
            }
            getString(R.string.pref_key_tv_all_files_access) -> {
                requestAllFilesAccess()
                return true
            }
            getString(R.string.pref_key_rescan) -> {
                val appContext = requireContext().applicationContext
                if (currentScanInProgress) {
                    LibraryIndexScheduler.cancelLibrarySync(appContext)
                } else {
                    LibraryIndexScheduler.scheduleLibrarySync(appContext)
                }
                return true
            }
            getString(R.string.pref_key_tv_data_folder_status) -> {
                if (currentDataRootStatus == DirectoriesManager.DataRootStatus.CUSTOM_MISSING_ALL_FILES_ACCESS) {
                    requestAllFilesAccess()
                    return true
                }
            }
            getString(R.string.pref_key_tv_change_data_folder) -> {
                handleChangeDataFolderClick()
                return true
            }
            getString(R.string.pref_key_tv_reset_data_folder) -> {
                settingsViewModel.requestResetDataFolderToDefault()
                return true
            }
            getString(R.string.pref_key_reset_gamepad_bindings) -> {
                lifecycleScope.launch {
                    handleResetGamePadBindings()
                }
                return true
            }
            getString(R.string.pref_key_reset_settings) -> {
                handleResetSettings()
                return true
            }
        }
        return super.onPreferenceTreeClick(preference)
    }

    private fun requestAllFilesAccess() {
        val ctx = context ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            allFilesSettingsLaunchedAtMs = SystemClock.elapsedRealtime()
            val launched =
                TVDialogHelper.openAllFilesAccessSettings(ctx) { intent ->
                    allFilesSettingsLauncher.launch(intent)
                }
            if (!launched) {
                allFilesSettingsLaunchedAtMs = 0L
                if (ExternalStorageHelper.hasAllFilesAccess(ctx)) {
                    Toast.makeText(
                        ctx,
                        R.string.settings_description_all_files_access_granted,
                        Toast.LENGTH_SHORT,
                    ).show()
                } else {
                    showAllFilesUnavailableDialog()
                }
            }
        } else if (ExternalStorageHelper.hasAllFilesAccess(ctx)) {
            TVDialogHelper.openAppDetailsSettings(ctx) { intent ->
                allFilesSettingsLauncher.launch(intent)
            }
        } else {
            legacyStoragePermissionsLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ),
            )
        }
    }

    private fun showAllFilesUnavailableDialog() {
        val hostActivity = activity ?: return
        dismissTransientDialog()
        transientDialog =
            TVDialogHelper.showAllFilesAccessUnavailableDialog(
                activity = hostActivity,
                internalRomsPath = directoriesManager.getInternalRomsDirectory().absolutePath,
            )
    }

    private fun handleAddRomFolderClick() {
        val ctx = context ?: return
        if (TVHelper.canLaunchSAFPicker(ctx)) {
            safRomPickerLaunchedAtMs = SystemClock.elapsedRealtime()
            val launched =
                runCatching {
                    safRomFolderLauncher.launch(TVHelper.createOpenDocumentTreeIntent())
                    true
                }.getOrDefault(false)
            if (launched) return
            safRomPickerLaunchedAtMs = 0L
        }
        launchLegacyRomFolderPickerOrPromptPermission()
    }

    private fun launchLegacyRomFolderPickerOrPromptPermission() {
        val ctx = context ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !ExternalStorageHelper.hasAllFilesAccess(ctx)) {
            val hostActivity = activity ?: return
            if (!TVHelper.hasManageAllFilesAccessScreen(ctx)) {
                showAllFilesUnavailableDialog()
                return
            }
            dismissTransientDialog()
            transientDialog =
                TVDialogHelper.showRomFolderAllFilesRequiredDialog(
                    activity = hostActivity,
                    onGrantPermission = { requestAllFilesAccess() },
                )
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && !ExternalStorageHelper.hasReadExternalStorage(ctx)) {
            requestAllFilesAccess()
            return
        }
        tvRomFolderLauncher.launch(TVFolderPickerActivity.createIntent(ctx))
    }

    private fun handleChangeDataFolderClick() {
        val ctx = context ?: return
        if (!ExternalStorageHelper.hasAllFilesAccess(ctx)) {
            settingsViewModel.requestAllFilesDialog()
            return
        }
        if (TVHelper.canLaunchSAFPicker(ctx)) {
            safDataPickerLaunchedAtMs = SystemClock.elapsedRealtime()
            val launched =
                runCatching {
                    safDataFolderLauncher.launch(TVHelper.createOpenDocumentTreeIntent())
                    true
                }.getOrDefault(false)
            if (launched) return
            safDataPickerLaunchedAtMs = 0L
        }
        launchTVDataFolderPicker()
    }

    private fun launchTVDataFolderPicker() {
        val ctx = context ?: return
        tvDataFolderLauncher.launch(
            TVFolderPickerActivity.createIntent(
                context = ctx,
                title = getString(R.string.settings_data_folder_change),
            ),
        )
    }

    private fun showRemoveRomFolderDialog(
        folderUri: String,
        displayName: String,
    ) {
        val hostActivity = activity ?: return
        dismissTransientDialog()
        transientDialog =
            TVDialogHelper.showConfirmDialog(
                activity = hostActivity,
                title = getString(R.string.remove_rom_folder_title),
                message = getString(R.string.remove_rom_folder_message, displayName),
                positiveLabel = getString(R.string.remove_rom_folder_confirm),
                negativeLabel = getString(R.string.cancel),
                defaultFocusPositive = false,
                destructivePositive = true,
                onConfirm = { settingsViewModel.removeFolder(folderUri) },
            )
    }

    private fun dismissTransientDialog() {
        transientDialog?.let { dialog ->
            runCatching {
                if (dialog.isShowing) {
                    dialog.dismiss()
                }
            }
        }
        transientDialog = null
    }

    private fun takePersistableUriPermission(
        context: Context,
        uri: Uri,
    ) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }.onFailure {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
    }

    private fun formatFolderPath(folderUri: String): String {
        return runCatching {
            val uri = Uri.parse(folderUri)
            when {
                uri.scheme.equals("file", ignoreCase = true) -> uri.path ?: folderUri
                uri.scheme.equals("content", ignoreCase = true) -> {
                    val docId = DocumentsContract.getTreeDocumentId(uri)
                    val colonIdx = docId.indexOf(':')
                    if (colonIdx >= 0) {
                        val vol = docId.substring(0, colonIdx)
                        val rel = docId.substring(colonIdx + 1)
                        when {
                            vol.equals("primary", ignoreCase = true) -> rel.ifEmpty { vol }
                            rel.isEmpty() -> vol
                            else -> "$vol/$rel"
                        }
                    } else {
                        docId
                    }
                }
                else -> folderUri
            }
        }.getOrDefault(folderUri)
    }

    private fun resolveFolderDisplayName(
        context: Context,
        folderUri: String,
        formattedPath: String,
    ): String {
        val uri = runCatching { Uri.parse(folderUri) }.getOrNull()
        if (uri != null && uri.scheme.equals("content", ignoreCase = true)) {
            runCatching { DocumentFile.fromTreeUri(context, uri)?.name }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { return it }
        }
        val primaryRoot =
            runCatching { Environment.getExternalStorageDirectory().canonicalPath }.getOrNull()
        val pathCanonical =
            runCatching { File(formattedPath).canonicalPath }.getOrElse { formattedPath }
        if (formattedPath.equals("primary", ignoreCase = true) ||
            (primaryRoot != null && pathCanonical == primaryRoot)
        ) {
            return context.getString(R.string.tv_folder_storage_primary)
        }
        val lastSegment = formattedPath.trimEnd('/').substringAfterLast('/')
        return lastSegment.ifBlank { formattedPath }
    }

    private suspend fun handleResetGamePadBindings() {
        inputDeviceManager.resetAllBindings()
        refreshGamePadBindingsScreen(inputDeviceManager.getGamePadsObservable().first())
    }

    private fun handleResetSettings() {
        settingsInteractor.resetAllSettings()
        activity?.finish()
    }

    companion object {
        private const val ROM_FOLDER_PREF_KEY_PREFIX = "tv_rom_folder_item_"
        private const val IMMEDIATE_CANCEL_THRESHOLD_MS = 200L
        private val FAST_FORWARD_SPEED_OPTIONS = listOf(2, 3, 4, 5, 8, 10)
        private val REWIND_BUFFER_OPTIONS = listOf(32, 64, 128, 256)
    }

    @dagger.Module
    class Module
}

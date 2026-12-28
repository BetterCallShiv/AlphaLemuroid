package com.swordfish.lemuroid.app.tv.gamemenu

import android.app.AlertDialog
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.leanback.preference.LeanbackPreferenceFragmentCompat
import androidx.lifecycle.Lifecycle
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.isVulkanSelectedForScope
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.rendererOptionLocksForCore
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.activeRendererLabel
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOption
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOptionsPreferenceHelper
import com.swordfish.lemuroid.app.shared.coreoptions.HardcoreOptions
import com.swordfish.lemuroid.app.shared.coreoptions.LemuroidCoreOption
import com.swordfish.lemuroid.app.shared.coreoptions.RendererOnlyOptions
import com.swordfish.lemuroid.app.shared.gamemenu.GameMenuHelper
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.OverscanCropConfig
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState
import com.swordfish.lemuroid.app.tv.shared.TVDialogHelper
import com.swordfish.lemuroid.common.coroutines.launchOnState
import com.swordfish.lemuroid.common.coroutines.safeCollect
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.VitaInstallation
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.saves.StatesManager
import com.swordfish.lemuroid.lib.saves.StatesPreviewManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class TVGameMenuFragment(
    private val statesManager: StatesManager,
    private val statesPreviewManager: StatesPreviewManager,
    private val inputDeviceManager: InputDeviceManager,
    private val game: Game,
    private val systemCoreConfig: SystemCoreConfig,
    private val statesSupported: Boolean,
    private val coreOptions: Array<LemuroidCoreOption>,
    private val advancedCoreOptions: Array<LemuroidCoreOption>,
    private val allCoreOptions: Array<CoreOption> = emptyArray(),
    private val numDisks: Int,
    private val currentDisk: Int,
    private val audioEnabled: Boolean,
    private val fastForwardEnabled: Boolean,
    private val fastForwardSupported: Boolean,
    private val fastForwardSpeed: Int = 2,
    private val rewindSupported: Boolean = false,
    private val rewindEnabled: Boolean = false,
    private val rewindSpeed: Int = 1,
    private val rewindMode: String = "hold",
    private val hdMode: Boolean,
    private val screenFilter: String,
    private val casSharpening: Boolean = false,
    private val showFps: Boolean = false,
    private val aspectRatioMode: String = "original",
    private val overscanCrop: OverscanCropConfig = OverscanCropConfig(),
    private val vulkanSession: Boolean = false,
    private val activeGpuDriverName: String? = null,
    private val activeGpuDriverKey: String = VulkanDeviceState.SYSTEM_DRIVER_KEY,
) : LeanbackPreferenceFragmentCompat() {
    private var localCoreOptionsScope: SettingsScope = SettingsScope.GAME
    private var lastConnectedGamePads: Int = 0
    private var vitaInstalled: Boolean = false
    private var lastRenderedCoreRevision: Int = -1
    private var hasPopulatedCoreOptions: Boolean = false
    private var resetConfirmDialog: AlertDialog? = null

    private val rootPreferenceKey: String?
        get() = arguments?.getString(ARG_PREFERENCE_ROOT)

    private var coreOptionsScope: SettingsScope
        get() = (activity as? TVGameMenuActivity)?.coreOptionsScope ?: localCoreOptionsScope
        set(value) {
            localCoreOptionsScope = value
            (activity as? TVGameMenuActivity)?.coreOptionsScope = value
        }

    private val systemDefaultMap: Map<String, String> by lazy {
        systemCoreConfig.defaultSettings.associate { it.key to it.value }
    }

    private val coreOptionPrefListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
            if (changedKey != null &&
                (changedKey.startsWith("cv_") || changedKey.startsWith(ControllerConfigsManager.CONTROLLER_PREFIX))
            ) {
                (activity as? TVGameMenuActivity)?.let { it.coreOptionsRevision++ }
                if (isAdded && view != null) {
                    updateVisibleCoreOptionLocksInPlace()
                }
            }
        }

    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        preferenceManager.preferenceDataStore =
            SharedPreferencesHelper.getSharedPreferencesDataStore(requireContext())
        setPreferencesFromResource(R.xml.tv_game_settings, rootKey)
        if (rootKey == GameMenuHelper.SECTION_ALL_CORE_OPTIONS) {
            preferenceScreen.title = getString(R.string.core_settings_all_options_title, allCoreOptions.size)
        }
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)

        when (rootPreferenceKey) {
            null -> {
                GameMenuHelper.setupAudioOption(preferenceScreen, audioEnabled)
                GameMenuHelper.setupFastForwardOption(
                    screen = preferenceScreen,
                    fastForwardEnabled = fastForwardEnabled,
                    fastForwardSupported = fastForwardSupported,
                    fastForwardSpeed = fastForwardSpeed,
                    game = game,
                )
                GameMenuHelper.setupDisplayOptions(
                    activity = activity,
                    screen = preferenceScreen,
                    hdMode = hdMode,
                    screenFilter = screenFilter,
                    casSharpening = casSharpening,
                    showFps = showFps,
                    aspectRatioMode = aspectRatioMode,
                    overscanCrop = overscanCrop,
                    game = game,
                    systemCoreConfig = systemCoreConfig,
                    activeGpuDriverKey = activeGpuDriverKey,
                    fastForwardSupported = fastForwardSupported,
                    fastForwardSpeed = fastForwardSpeed,
                    rewindSupported = rewindSupported,
                    rewindEnabled = rewindEnabled,
                    rewindSpeed = rewindSpeed,
                    rewindMode = rewindMode,
                )
                GameMenuHelper.setupSaveOption(preferenceScreen, systemCoreConfig, statesSupported)
                if (numDisks > 1) {
                    GameMenuHelper.setupChangeDiskOption(activity, preferenceScreen, currentDisk, numDisks)
                }
            }
            GameMenuHelper.SECTION_SAVE_GAME,
            GameMenuHelper.SECTION_LOAD_GAME,
            -> {
                launchOnState(Lifecycle.State.CREATED) {
                    initializeLoadAndSave()
                }
            }
            GameMenuHelper.SECTION_CORE_OPTIONS -> {
                launchOnState(Lifecycle.State.CREATED) {
                    initializeControllers()
                }
            }
            GameMenuHelper.SECTION_ALL_CORE_OPTIONS -> {
                launchOnState(Lifecycle.State.CREATED) {
                    initializeAllCoreOptions()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (rootPreferenceKey == GameMenuHelper.SECTION_CORE_OPTIONS ||
            rootPreferenceKey == GameMenuHelper.SECTION_ALL_CORE_OPTIONS
        ) {
            SharedPreferencesHelper.getSharedPreferences(requireContext())
                .registerOnSharedPreferenceChangeListener(coreOptionPrefListener)
        }
    }

    override fun onResume() {
        super.onResume()
        if (rootPreferenceKey == GameMenuHelper.SECTION_CORE_OPTIONS && hasPopulatedCoreOptions) {
            val currentRev = (activity as? TVGameMenuActivity)?.coreOptionsRevision ?: 0
            if (currentRev != lastRenderedCoreRevision) {
                setupCoreOptions(lastConnectedGamePads)
            }
        }
    }

    override fun onStop() {
        if (rootPreferenceKey == GameMenuHelper.SECTION_CORE_OPTIONS ||
            rootPreferenceKey == GameMenuHelper.SECTION_ALL_CORE_OPTIONS
        ) {
            SharedPreferencesHelper.getSharedPreferences(requireContext())
                .unregisterOnSharedPreferenceChangeListener(coreOptionPrefListener)
        }
        super.onStop()
    }

    override fun onDestroyView() {
        dismissResetConfirmDialog()
        super.onDestroyView()
    }

    private suspend fun initializeControllers() {
        vitaInstalled = readVitaInstalled()
        inputDeviceManager.getGamePadsObservable()
            .safeCollect { setupCoreOptions(it.size) }
    }

    private suspend fun initializeAllCoreOptions() {
        vitaInstalled = readVitaInstalled()
        setupAllCoreOptions()
    }

    private suspend fun readVitaInstalled(): Boolean {
        if (!VitaInstallation.isVita(game)) return false
        val context = requireContext().applicationContext
        return withContext(Dispatchers.IO) {
            runCatching {
                VitaInstallation.isInstalled(
                    DirectoriesManager(context).getSystemDirectory(),
                    VitaInstallation.readTitleId(context, game),
                )
            }.getOrDefault(false)
        }
    }

    private fun computeCoreOptionLocks(): Triple<String?, Map<String, Set<RendererOnlyOptions.Renderer>>, Set<String>> {
        val context = requireContext()
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        val coreId = systemCoreConfig.coreID
        val scope = coreOptionsScope
        val vulkanSelected =
            isVulkanSelectedForScope(
                context = context,
                prefs = prefs,
                systemId = game.systemId,
                coreId = coreId,
                gameId = game.id,
                scope = scope,
            )
        val lockedKey = VulkanCoreRegistry.lockedOptionKey(context, coreId, vulkanSelected, activeGpuDriverKey)
        val rendererLocks =
            rendererOptionLocksForCore(
                context = context,
                prefs = prefs,
                systemId = game.systemId,
                coreConfig = systemCoreConfig,
                gameId = game.id,
                scope = scope,
                curatedOptions = coreOptions.toList() + advancedCoreOptions.toList(),
                allCoreOptions = allCoreOptions.toList(),
                driverKey = activeGpuDriverKey,
            )
        val hardcoreLocks = HardcoreOptions.lockedKeys(context, coreId)
        return Triple(lockedKey, rendererLocks, hardcoreLocks)
    }

    private fun updateVisibleCoreOptionLocksInPlace() {
        val screen = preferenceScreen ?: return
        val (lockedKey, rendererLocks, hardcoreLocks) = computeCoreOptionLocks()
        val optionKeys =
            when (rootPreferenceKey) {
                GameMenuHelper.SECTION_CORE_OPTIONS ->
                    (coreOptions.toList() + advancedCoreOptions.toList()).map { option ->
                        option.getKey() to (option.getEntriesValues().toSet() == CoreOptionsPreferenceHelper.BOOLEAN_SET)
                    }
                GameMenuHelper.SECTION_ALL_CORE_OPTIONS ->
                    allCoreOptions.map { option ->
                        option.variable.key to (option.optionValues.toSet() == CoreOptionsPreferenceHelper.BOOLEAN_SET)
                    }
                else -> emptyList()
            }
        if (optionKeys.isEmpty()) return
        CoreOptionsPreferenceHelper.updateLockStatesInPlace(
            preferenceScreen = screen,
            systemID = game.systemId,
            gameId = game.id,
            scope = coreOptionsScope,
            optionKeysWithIsBoolean = optionKeys,
            lockedKey = lockedKey,
            rendererLocks = rendererLocks,
            hardcoreLocks = hardcoreLocks,
        )
    }

    private fun setupCoreOptions(connectedGamePads: Int) {
        lastConnectedGamePads = connectedGamePads
        val coreOptionsScreen =
            findPreference<PreferenceScreen>(GameMenuHelper.SECTION_CORE_OPTIONS)
                ?: return
        val context = requireContext()
        val (lockedKey, rendererLocks, hardcoreLocks) = computeCoreOptionLocks()
        val hasCurated = coreOptions.isNotEmpty() || advancedCoreOptions.isNotEmpty()
        val hasExtra = allCoreOptions.isNotEmpty()
        val hasControllers = systemCoreConfig.controllerConfigs.values.any { it.size >= 2 }

        coreOptionsScreen.removeAll()

        val rendererLabel =
            activeRendererLabel(
                context = context,
                useVulkan = vulkanSession,
                coreId = systemCoreConfig.coreID,
                activeGpuDriverName = if (vulkanSession) activeGpuDriverName else null,
                activeDriverKey = activeGpuDriverKey,
            )
        CoreOptionsPreferenceHelper.addActiveRendererBanner(
            preferenceScreen = coreOptionsScreen,
            coreDisplayName = systemCoreConfig.coreID.coreDisplayName,
            rendererLabel = rendererLabel,
        )

        CoreOptionsPreferenceHelper.addPreferences(
            preferenceScreen = coreOptionsScreen,
            systemID = game.systemId,
            baseOptions = coreOptions.toList(),
            advancedOptions = advancedCoreOptions.toList(),
            gameId = game.id,
            scope = coreOptionsScope,
            onScopeChanged = { newScope ->
                coreOptionsScope = newScope
                setupCoreOptions(lastConnectedGamePads)
            },
            onClearScope = {
                clearCurrentCoreOptionsScope(showToastRes = R.string.profile_cleared_toast)
            },
            vitaInstalled = vitaInstalled,
            hardcoreLocks = hardcoreLocks,
            lockedKey = lockedKey,
            rendererLocks = rendererLocks,
            systemDefaultMap = systemDefaultMap,
            hasAnyExtraOptions = hasExtra,
            hasControllerChoices = hasControllers,
        )

        CoreOptionsPreferenceHelper.addControllers(
            coreOptionsScreen,
            game.systemId,
            systemCoreConfig.coreID,
            connectedGamePads,
            systemCoreConfig.controllerConfigs,
            game.id,
            if (!hasCurated && !hasExtra) SettingsScope.SYSTEM else coreOptionsScope,
        )

        if (hasExtra) {
            CoreOptionsPreferenceHelper.addAllCoreOptionsEntry(
                preferenceScreen = coreOptionsScreen,
                totalExtraOptions = allCoreOptions.size,
            )
        }

        if (hasCurated || hasExtra) {
            CoreOptionsPreferenceHelper.addResetDefaultsPreference(
                preferenceScreen = coreOptionsScreen,
                onResetDefaults = { showResetCoreOptionsConfirmDialog() },
            )
        }

        hasPopulatedCoreOptions = true
        lastRenderedCoreRevision = (activity as? TVGameMenuActivity)?.coreOptionsRevision ?: 0
    }

    private fun setupAllCoreOptions() {
        val allOptionsScreen =
            findPreference<PreferenceScreen>(GameMenuHelper.SECTION_ALL_CORE_OPTIONS)
                ?: return
        val (lockedKey, rendererLocks, hardcoreLocks) = computeCoreOptionLocks()

        allOptionsScreen.removeAll()

        CoreOptionsPreferenceHelper.addRawCoreOptions(
            preferenceScreen = allOptionsScreen,
            systemID = game.systemId,
            rawOptions = allCoreOptions.toList(),
            gameId = game.id,
            scope = coreOptionsScope,
            vitaInstalled = vitaInstalled,
            hardcoreLocks = hardcoreLocks,
            lockedKey = lockedKey,
            rendererLocks = rendererLocks,
            systemDefaultMap = systemDefaultMap,
        )
    }

    private fun showResetCoreOptionsConfirmDialog() {
        val hostActivity = activity ?: return
        dismissResetConfirmDialog()
        resetConfirmDialog =
            TVDialogHelper.showConfirmDialog(
                activity = hostActivity,
                title = getString(R.string.core_settings_reset_confirm_title),
                message =
                    getString(
                        R.string.core_settings_reset_confirm_message,
                        systemCoreConfig.coreID.coreDisplayName,
                    ),
                positiveLabel = getString(R.string.ok),
                negativeLabel = getString(R.string.cancel),
                defaultFocusPositive = false,
                destructivePositive = true,
                onConfirm = {
                    clearCurrentCoreOptionsScope(showToastRes = R.string.core_settings_reset_toast)
                },
            )
    }

    private fun clearCurrentCoreOptionsScope(showToastRes: Int) {
        val ctx = context ?: return
        val prefs = SharedPreferencesHelper.getSharedPreferences(ctx)
        CoreVariablesManager.clearCustomCoreVariables(
            prefs,
            game.systemId,
            game.id,
            coreOptionsScope,
        )
        if (coreOptionsScope == SettingsScope.GAME) {
            ControllerConfigsManager.clearGameControllerConfigs(
                prefs,
                listOf(game.id),
            )
        }
        Toast.makeText(ctx, showToastRes, Toast.LENGTH_SHORT).show()
        (activity as? TVGameMenuActivity)?.let { tvActivity ->
            tvActivity.coreOptionsRevision++
            tvActivity.markResetCoreOptionsRequested()
        }
        setupCoreOptions(lastConnectedGamePads)
    }

    private fun dismissResetConfirmDialog() {
        resetConfirmDialog?.let { dialog ->
            runCatching {
                if (dialog.isShowing) {
                    dialog.dismiss()
                }
            }
        }
        resetConfirmDialog = null
    }

    private suspend fun initializeLoadAndSave() {
        val raPrefs =
            com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsPreferences(requireContext())
        val isHardcore = raPrefs.enabled && raPrefs.hardcore

        val saveScreen = findPreference<PreferenceScreen>(GameMenuHelper.SECTION_SAVE_GAME)
        val loadScreen = findPreference<PreferenceScreen>(GameMenuHelper.SECTION_LOAD_GAME)

        saveScreen?.isEnabled = statesSupported
        loadScreen?.isEnabled = statesSupported && !isHardcore

        if (!statesSupported) {
            return
        }

        val slotsInfo = statesManager.getSaveListInfo(game, systemCoreConfig.coreID)

        saveScreen?.removeAll()
        loadScreen?.removeAll()

        slotsInfo.forEach { saveInfo ->
            val index = saveInfo.slotIndex
            val bitmap =
                GameMenuHelper.getSaveStateBitmap(
                    requireContext(),
                    statesPreviewManager,
                    saveInfo,
                    game,
                    systemCoreConfig.coreID,
                    index,
                )

            if (saveScreen != null) {
                GameMenuHelper.addSavePreference(saveScreen, index, saveInfo, bitmap)
            }

            if (loadScreen != null) {
                GameMenuHelper.addLoadPreference(loadScreen, index, saveInfo, bitmap)
            }
        }
    }

    override fun onPreferenceTreeClick(preference: Preference): Boolean {
        if (GameMenuHelper.onPreferenceTreeClicked(activity, preference)) {
            return true
        }
        if (preference is PreferenceScreen && preference.preferenceCount == 0) {
            onNavigateToScreen(preference)
            return true
        }
        return super.onPreferenceTreeClick(preference)
    }

    @dagger.Module
    class Module
}

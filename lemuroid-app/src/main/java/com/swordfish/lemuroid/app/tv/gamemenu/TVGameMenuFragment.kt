package com.swordfish.lemuroid.app.tv.gamemenu

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.leanback.preference.LeanbackPreferenceFragmentCompat
import androidx.lifecycle.Lifecycle
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.GameMenuContract
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOptionsPreferenceHelper
import com.swordfish.lemuroid.app.shared.coreoptions.HardcoreOptions
import com.swordfish.lemuroid.app.shared.coreoptions.LemuroidCoreOption
import com.swordfish.lemuroid.app.shared.gamemenu.GameMenuHelper
import com.swordfish.lemuroid.app.shared.settings.OverscanCropConfig
import com.swordfish.lemuroid.app.shared.settings.ControllerConfigsManager
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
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
    private val numDisks: Int,
    private val currentDisk: Int,
    private val audioEnabled: Boolean,
    private val fastForwardEnabled: Boolean,
    private val fastForwardSupported: Boolean,
    private val hdMode: Boolean,
    private val screenFilter: String,
    private val casSharpening: Boolean = false,
    private val showFps: Boolean = false,
    private val aspectRatioMode: String = "original",
    private val overscanCrop: OverscanCropConfig = OverscanCropConfig(),
) : LeanbackPreferenceFragmentCompat() {
    private var coreOptionsScope: SettingsScope = SettingsScope.GAME
    private var lastConnectedGamePads: Int = 0
    private var vitaInstalled: Boolean = false

    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        preferenceManager.preferenceDataStore =
            SharedPreferencesHelper.getSharedPreferencesDataStore(requireContext())
        setPreferencesFromResource(R.xml.tv_game_settings, rootKey)
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)

        GameMenuHelper.setupAudioOption(preferenceScreen, audioEnabled)
        GameMenuHelper.setupFastForwardOption(preferenceScreen, fastForwardEnabled, fastForwardSupported)
        GameMenuHelper.setupDisplayOptions(
            activity,
            preferenceScreen,
            hdMode,
            screenFilter,
            casSharpening,
            showFps,
            aspectRatioMode,
            overscanCrop,
            game,
        )
        GameMenuHelper.setupSaveOption(preferenceScreen, systemCoreConfig, statesSupported)

        if (numDisks > 1) {
            GameMenuHelper.setupChangeDiskOption(activity, preferenceScreen, currentDisk, numDisks)
        }

        launchOnState(Lifecycle.State.CREATED) {
            initializeLoadAndSave()
        }

        launchOnState(Lifecycle.State.CREATED) {
            initializeControllers()
        }
    }

    private suspend fun initializeControllers() {
        vitaInstalled = readVitaInstalled()
        inputDeviceManager.getGamePadsObservable()
            .safeCollect { setupCoreOptions(it.size) }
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

    private fun setupCoreOptions(connectedGamePads: Int) {
        lastConnectedGamePads = connectedGamePads
        val coreOptionsScreen =
            findPreference<PreferenceScreen>(GameMenuHelper.SECTION_CORE_OPTIONS)
                ?: return

        coreOptionsScreen.removeAll()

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
                CoreVariablesManager.clearCustomCoreVariables(
                    SharedPreferencesHelper.getSharedPreferences(requireContext()),
                    game.systemId,
                    game.id,
                    coreOptionsScope,
                )
                if (coreOptionsScope == SettingsScope.GAME) {
                    ControllerConfigsManager.clearGameControllerConfigs(
                        SharedPreferencesHelper.getSharedPreferences(requireContext()),
                        listOf(game.id),
                    )
                }
                activity?.setResult(
                    Activity.RESULT_OK,
                    Intent().putExtra(GameMenuContract.RESULT_RESET_CORE_OPTIONS, true),
                )
                setupCoreOptions(lastConnectedGamePads)
            },
            vitaInstalled = vitaInstalled,
            hardcoreLocks = HardcoreOptions.lockedKeys(requireContext(), systemCoreConfig.coreID),
        )

        CoreOptionsPreferenceHelper.addControllers(
            coreOptionsScreen,
            game.systemId,
            systemCoreConfig.coreID,
            connectedGamePads,
            systemCoreConfig.controllerConfigs,
            game.id,
            if (coreOptions.isEmpty() && advancedCoreOptions.isEmpty()) SettingsScope.SYSTEM else coreOptionsScope,
        )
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

        val slotsInfo = statesManager.getSavedSlotsInfo(game, systemCoreConfig.coreID)

        slotsInfo.forEachIndexed { index, saveInfo ->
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
        return super.onPreferenceTreeClick(preference)
    }

    @dagger.Module
    class Module
}

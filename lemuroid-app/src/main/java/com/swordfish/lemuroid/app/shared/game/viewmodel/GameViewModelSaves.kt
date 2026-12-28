package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.content.Context
import android.os.SystemClock
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsPreferences
import com.swordfish.lemuroid.common.graphics.GraphicsUtils
import com.swordfish.lemuroid.common.graphics.takeScreenshot
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SaveStateSupportMode
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.saves.IncompatibleStateException
import com.swordfish.lemuroid.lib.saves.SaveState
import com.swordfish.lemuroid.lib.saves.SavesManager
import com.swordfish.lemuroid.lib.saves.StatesManager
import com.swordfish.lemuroid.lib.saves.StatesPreviewManager
import com.swordfish.libretrodroid.GLRetroView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import java.util.zip.CRC32
import kotlin.math.roundToInt

class GameViewModelSaves(
    private val appContext: Context,
    private val system: GameSystem,
    private val game: Game,
    private val systemCoreConfig: SystemCoreConfig,
    private val retroGameView: GameViewModelRetroGameView,
    private val settingsManager: SettingsManager,
    private val savesManager: SavesManager,
    private val statesManager: StatesManager,
    private val statesPreviewManager: StatesPreviewManager,
    private val sideEffects: GameViewModelSideEffects,
    private val onSaveStateLoaded: () -> Unit = {},
    private val onOtherCoreVersionState: () -> Unit = {},
) {
    private val keepsRefusedAutoSave =
        systemCoreConfig.coreID == CoreID.ARMSX2 || systemCoreConfig.coreID == CoreID.NANO_J2ME
    private val saveMutex = Mutex()
    private var lastPersistedSramCrc: Long? = null
    private var lastPersistedRtcCrc: Long? = null
    private var lastPersistedAutoSaveCrc: Long? = null

    @Volatile
    private var isGameInitializedForSaving: Boolean = false

    @Volatile
    private var hasRestoredInitialAutoSave: Boolean = false

    @Volatile
    private var cancelAutoSaveRestore: Boolean = false

    @Volatile
    private var autoSaveRestoreJob: Job? = null

    @Volatile
    private var hasUnsavedGameplaySession: Boolean = true

    @Volatile
    private var cachedAutoSaveEnabled: Boolean = false

    private val runtimeStatesSupported = MutableStateFlow(systemCoreConfig.statesSupported)

    @Volatile
    private var isPreviousAutoSaveUnread: Boolean = false

    @Volatile
    private var autoSaveLoadedAtMs: Long? = null

    data class SaveSnapshot(
        val sram: ByteArray,
        val autoSave: SaveState?,
        val rtc: ByteArray? = null,
    )

    private fun isHardcoreActive(): Boolean =
        RetroAchievementsPreferences(appContext).isHardcoreActiveFor(game.systemId)

    suspend fun saveSlot(index: Int) {
        if (!runtimeStatesSupported.value) {
            sideEffects.showToast(appContext.getString(R.string.game_toast_save_state_failed))
            return
        }
        if (isConsoleStarting()) {
            sideEffects.showToast(appContext.getString(R.string.game_toast_save_state_failed))
            return
        }
        cancelPendingAutoSaveRestore()
        val state = captureSaveStateLocked()
        if (state != null) {
            runCatching {
                statesManager.setSlotSave(game, state, systemCoreConfig.coreID, index)
            }.onFailure {
                Timber.e(it, "Error saving slot $index")
                sideEffects.showToast(appContext.getString(R.string.game_toast_save_state_failed))
                return
            }
            runCatching {
                takeScreenshotPreview(index)
            }
        } else {
            sideEffects.showToast(appContext.getString(R.string.game_toast_save_state_failed))
        }
    }

    suspend fun loadSlot(index: Int) {
        if (isHardcoreActive()) {
            sideEffects.showToast(appContext.getString(R.string.game_menu_disabled_in_hardcore))
            return
        }
        if (isConsoleStarting()) {
            sideEffects.showToast(appContext.getString(R.string.game_toast_load_state_failed))
            return
        }
        try {
            statesManager.getSlotSave(game, systemCoreConfig.coreID, index)?.let {
                loadStateOrExplain(it)
            }
        } catch (e: Throwable) {
            sideEffects.showToast(appContext.getString(R.string.game_toast_load_state_failed))
        }
    }

    private suspend fun loadStateOrExplain(saveState: SaveState): Boolean {
        try {
            cancelPendingAutoSaveRestore()
            if (loadSaveStateLocked(saveState)) return true
            if (isOtherCoreVersionLikely()) {
                onOtherCoreVersionState()
            } else {
                sideEffects.showToast(appContext.getString(R.string.game_toast_load_state_failed))
            }
        } catch (e: Throwable) {
            Timber.e(e, "Error loading a save state")
            if (e is IncompatibleStateException && isOtherCoreVersionLikely()) {
                onOtherCoreVersionState()
                return false
            }
            val errorMessageId =
                when (e) {
                    is IncompatibleStateException -> R.string.error_message_incompatible_state
                    else -> R.string.game_toast_load_state_failed
                }
            sideEffects.showToast(appContext.getString(errorMessageId))
        }
        return false
    }

    suspend fun markGameReadyForSaving() {
        runtimeStatesSupported.value = resolveRuntimeStatesSupported()
        cachedAutoSaveEnabled = isAutoSaveEnabled()
        isGameInitializedForSaving = true
    }

    fun areSaveStatesSupported(): Boolean = runtimeStatesSupported.value

    fun getSaveStatesSupportedFlow(): StateFlow<Boolean> = runtimeStatesSupported

    private fun isConsoleStarting(): Boolean = systemCoreConfig.coreID == CoreID.ARMSX2 && !isGameInitializedForSaving

    private fun isVulkanDeviceLost(): Boolean =
        systemCoreConfig.coreID == CoreID.ARMSX2 && retroGameView.isVulkanDeviceLost()

    private fun isAutoSaveJustLoaded(): Boolean {
        if (systemCoreConfig.coreID != CoreID.ARMSX2 || !retroGameView.isVulkanSession()) return false
        val loadedAtMs = autoSaveLoadedAtMs ?: return false
        return SystemClock.elapsedRealtime() - loadedAtMs < ARMSX2_VULKAN_SETTLE_MS
    }

    private fun isOtherCoreVersionLikely(): Boolean = keepsRefusedAutoSave && !isVulkanDeviceLost()

    private suspend fun resolveRuntimeStatesSupported(): Boolean {
        return when (systemCoreConfig.saveStateSupportMode) {
            SaveStateSupportMode.SUPPORTED -> true
            SaveStateSupportMode.UNSUPPORTED -> false
            SaveStateSupportMode.RUNTIME_PROBED ->
                withContext(Dispatchers.IO) {
                    runCatching {
                        retroGameView.retroGameView?.canSerializeState(useEmulationThread = true)
                    }.getOrNull() ?: false
                }
        }
    }

    suspend fun refreshAutoSavePreference() {
        cachedAutoSaveEnabled = isAutoSaveEnabled()
    }

    fun markGameplayActive() {
        hasUnsavedGameplaySession = true
    }

    fun captureSaveSnapshotSync(useEmulationThread: Boolean): SaveSnapshot? {
        if (!isGameInitializedForSaving) return null
        val retroGameView = retroGameView.retroGameView ?: return null
        val sramState = runCatching { retroGameView.serializeSRAM(useEmulationThread) }.getOrNull() ?: return null
        val rtcState = runCatching { retroGameView.serializeRTC(useEmulationThread) }.getOrNull()?.takeIf { it.isNotEmpty() }
        val includeAutoSave =
            cachedAutoSaveEnabled &&
                systemCoreConfig.autoSaveSupported &&
                systemCoreConfig.backgroundAutoSaveSupported &&
                !isHardcoreActive()
        val autoSaveState =
            if (includeAutoSave) {
                runCatching {
                    getCurrentSaveState(
                        useEmulationThread = useEmulationThread,
                        preferGlThreadIfReady = !useEmulationThread,
                    )
                }.getOrNull()
            } else {
                null
            }
        return SaveSnapshot(sramState, autoSaveState, rtcState)
    }

    suspend fun captureSaveSnapshot(useEmulationThread: Boolean): SaveSnapshot? {
        if (!isGameInitializedForSaving) return null
        cachedAutoSaveEnabled = isAutoSaveEnabled()
        val retroGameView = retroGameView.retroGameView ?: return null
        val sramState =
            runCatching {
                retroGameView.serializeSRAM(useEmulationThread)
            }.onFailure {
                Timber.e(it, "Error serializing SRAM")
            }.getOrNull() ?: return null
        val rtcState =
            runCatching { retroGameView.serializeRTC(useEmulationThread) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
        val includeAutoSave =
            cachedAutoSaveEnabled &&
                systemCoreConfig.autoSaveSupported &&
                !isHardcoreActive() &&
                !isAutoSaveJustLoaded()
        val autoSaveState =
            if (includeAutoSave) {
                runCatching { getCurrentSaveState(useEmulationThread) }
                    .onFailure {
                        Timber.e(it, "Error serializing auto save state")
                    }
                    .getOrNull()
            } else {
                null
            }
        return SaveSnapshot(sramState, autoSaveState, rtcState)
    }

    suspend fun writeSaveSnapshot(
        snapshot: SaveSnapshot?,
        force: Boolean = true,
    ) {
        if (snapshot == null) return
        saveMutex.withLock {
            Timber.i(
                "GameViewModelSaves.write game=%s core=%s writingSram=%s writingRtc=%s writingAutoSave=%s",
                game.id,
                systemCoreConfig.coreID,
                snapshot.sram.isNotEmpty(),
                snapshot.rtc?.isNotEmpty() == true,
                snapshot.autoSave != null,
            )
            persistSramLocked(snapshot.sram, force = force)
            snapshot.rtc?.let { persistRtcLocked(it, force = force) }
            snapshot.autoSave?.let { persistAutoSaveLocked(it, force = force) }
        }
    }

    fun captureSramSnapshot(useEmulationThread: Boolean): ByteArray? {
        if (!isGameInitializedForSaving) return null
        val view = retroGameView.retroGameView ?: return null
        return runCatching { view.serializeSRAM(useEmulationThread) }.getOrNull()
    }

    private fun captureRtcSnapshot(useEmulationThread: Boolean): ByteArray? {
        if (!isGameInitializedForSaving) return null
        val view = retroGameView.retroGameView ?: return null
        return runCatching { view.serializeRTC(useEmulationThread) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    suspend fun flushSramIfChanged(useEmulationThread: Boolean = false) {
        if (!isGameInitializedForSaving) return
        val sram = captureSramSnapshot(useEmulationThread)
        val rtc = captureRtcSnapshot(useEmulationThread)
        if ((sram == null || sram.isEmpty()) && rtc == null) return
        saveMutex.withLock {
            if (sram != null && sram.isNotEmpty()) {
                persistSramLocked(sram, force = false)
            }
            if (rtc != null) {
                persistRtcLocked(rtc, force = false)
            }
        }
    }

    suspend fun flushBackgroundSave(
        preCapturedSram: ByteArray? = null,
        skipIfCleanPause: Boolean = false,
    ) {
        if (!isGameInitializedForSaving) return
        saveMutex.withLock {
            val view = retroGameView.retroGameView
            val sram = preCapturedSram ?: view?.let {
                runCatching { it.serializeSRAM(false) }.getOrNull()
            }
            if (sram != null && sram.isNotEmpty()) {
                persistSramLocked(sram, force = false)
            }

            val rtc = view?.let {
                runCatching { it.serializeRTC(false) }.getOrNull()?.takeIf { bytes -> bytes.isNotEmpty() }
            }
            if (rtc != null) {
                persistRtcLocked(rtc, force = false)
            }

            if (skipIfCleanPause && !hasUnsavedGameplaySession) {
                return
            }

            val autoSaveState =
                if (view != null && systemCoreConfig.backgroundAutoSaveSupported && isAutoSaveEnabled()) {
                    runCatching { getCurrentSaveState(false) }.getOrNull()
                } else {
                    null
                }
            if (autoSaveState != null) {
                persistAutoSaveLocked(autoSaveState, force = false)
                hasUnsavedGameplaySession = false
            }
        }
    }

    private suspend fun persistAutoSaveLocked(
        autoSave: SaveState,
        force: Boolean,
    ) {
        if (autoSave.state.isEmpty()) return
        val crc = computeCrc32(autoSave.state)
        if (!force && lastPersistedAutoSaveCrc == crc) {
            hasUnsavedGameplaySession = false
            return
        }
        if (isPreviousAutoSaveUnread) {
            val title = appContext.getString(R.string.settings_title_enable_autosave)
            if (!statesManager.copyAutoSaveToFreeSlot(game, systemCoreConfig.coreID, title)) {
                throw IOException("The previous auto save could not be kept")
            }
            isPreviousAutoSaveUnread = false
        }
        statesManager.setAutoSave(game, systemCoreConfig.coreID, autoSave)
        lastPersistedAutoSaveCrc = crc
        hasUnsavedGameplaySession = false
    }

    private suspend fun persistSramLocked(
        sram: ByteArray,
        force: Boolean,
    ) {
        lastPersistedSramCrc =
            persistMemoryIfChanged(
                data = sram,
                lastCrc = lastPersistedSramCrc,
                force = force,
                writer = { savesManager.setSaveRAM(game, it) },
            )
    }

    private suspend fun persistRtcLocked(
        rtc: ByteArray,
        force: Boolean,
    ) {
        lastPersistedRtcCrc =
            persistMemoryIfChanged(
                data = rtc,
                lastCrc = lastPersistedRtcCrc,
                force = force,
                writer = { savesManager.setRTC(game, it) },
            )
    }

    private suspend fun persistMemoryIfChanged(
        data: ByteArray,
        lastCrc: Long?,
        force: Boolean,
        writer: suspend (ByteArray) -> Boolean,
    ): Long? {
        if (data.isEmpty()) return lastCrc
        val crc = computeCrc32(data)
        if (!force && lastCrc == crc) {
            return lastCrc
        }
        // Skip creating an all-zero file on first check before the core writes memory.
        if (!force && lastCrc == null && data.all { it == 0.toByte() }) {
            return crc
        }
        return if (writer(data)) crc else lastCrc
    }

    private fun computeCrc32(data: ByteArray): Long {
        val crc = CRC32()
        crc.update(data)
        return crc.value
    }

    suspend fun cancelPendingAutoSaveRestore() {
        cancelAutoSaveRestore = true
        autoSaveRestoreJob?.cancelAndJoin()
    }

    // On some cores unserialize fails with no reason. So we need to try multiple times.
    suspend fun restoreAutoSaveAsync(saveState: SaveState) {
        // PPSSPP and Mupen64 initialize some state while rendering the first frame, so we have to wait before restoring
        // the autosave. Do not change thread here. Stick to the GL one to avoid issues with PPSSPP.
        if (!hasRestoredInitialAutoSave && keepsRefusedAutoSave) {
            isPreviousAutoSaveUnread = true
        }
        if (hasRestoredInitialAutoSave || cancelAutoSaveRestore || !isAutoSaveEnabled()) return
        hasRestoredInitialAutoSave = true

        try {
            coroutineScope {
                val job =
                    launch(start = CoroutineStart.LAZY) {
                        retroGameView.waitGLEvent<GLRetroView.GLRetroEvents.FrameRendered>()
                        if (cancelAutoSaveRestore) return@launch
                        if (systemCoreConfig.coreID == CoreID.PPSSPP && retroGameView.isVulkanSession()) {
                            delay(PPSSPP_VULKAN_WARMUP_DELAY_MS)
                            if (cancelAutoSaveRestore) return@launch
                            retroGameView.waitGLEvents<GLRetroView.GLRetroEvents.FrameRendered>(
                                PPSSPP_VULKAN_WARMUP_FRAMES,
                            )
                            if (cancelAutoSaveRestore) return@launch
                        }
                        if (restoreQuickSave(saveState)) {
                            isPreviousAutoSaveUnread = false
                            autoSaveLoadedAtMs = SystemClock.elapsedRealtime()
                        }
                    }
                autoSaveRestoreJob = job
                if (!cancelAutoSaveRestore) {
                    job.start()
                } else {
                    job.cancel()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Timber.e(e, "Error while loading auto-save")
        } finally {
            autoSaveRestoreJob = null
        }
        if (isPreviousAutoSaveUnread && !cancelAutoSaveRestore && isOtherCoreVersionLikely()) {
            Timber.w("The auto save could not be loaded, it will be kept in a slot")
            onOtherCoreVersionState()
        }
    }

    private fun getCurrentSaveState(
        useEmulationThread: Boolean = true,
        preferGlThreadIfReady: Boolean = false,
    ): SaveState? {
        if (isVulkanDeviceLost()) return null
        val retroGameView = retroGameView.retroGameView ?: return null
        val state =
            when {
                useEmulationThread -> retroGameView.serializeState(true)
                preferGlThreadIfReady -> retroGameView.serializeStateIfReady()
                else -> retroGameView.serializeState(false)
            }
        if (state.isEmpty() || isVulkanDeviceLost()) return null
        val currentDisk =
            if (system.hasMultiDiskSupport) {
                retroGameView.getCurrentDisk(useEmulationThread)
            } else {
                0
            }
        return SaveState(
            state,
            SaveState.Metadata(currentDisk, systemCoreConfig.statesVersion),
        )
    }

    private suspend fun isAutoSaveEnabled(): Boolean {
        if (isHardcoreActive()) {
            return false
        }
        return systemCoreConfig.autoSaveSupported && settingsManager.autoSave()
    }

    private suspend fun takeScreenshotPreview(index: Int) {
        val sizeInDp = StatesPreviewManager.PREVIEW_SIZE_DP
        val previewSize = GraphicsUtils.convertDpToPixel(sizeInDp, appContext).roundToInt()
        val gameView = retroGameView.retroGameView ?: return
        val cropRect =
            withContext(Dispatchers.Default) {
                runCatching { gameView.getRenderedViewport(useEmulationThread = true) }.getOrNull()
                    ?: gameView.viewport
            }
        val preview = gameView.takeScreenshot(previewSize, 3, cropViewport = cropRect)
        if (preview != null) {
            statesPreviewManager.setPreviewForSlot(game, preview, systemCoreConfig.coreID, index)
        }
    }

    private suspend fun restoreQuickSave(saveState: SaveState): Boolean {
        var times = 10

        while (!cancelAutoSaveRestore) {
            if (loadSaveStateLocked(saveState)) return true
            if (times <= 0) return false
            delay(200)
            times--
        }
        return false
    }

    suspend fun captureStateForRestart(): SaveState? {
        cancelPendingAutoSaveRestore()
        return captureSaveStateLocked()
    }

    suspend fun restoreStateAfterRestart(saveState: SaveState) {
        repeat(RESTART_RESTORE_TRIES) {
            if (runCatching { loadSaveStateLocked(saveState) }.getOrDefault(false)) return
            delay(RESTART_RESTORE_DELAY_MS)
        }
        Timber.w("The state from before the restart could not be loaded")
        sideEffects.showToast(appContext.getString(R.string.game_toast_load_state_failed))
    }

    private fun loadSaveState(saveState: SaveState): Boolean {
        val retroGameView = retroGameView.retroGameView ?: return false
        if (saveState.state.isEmpty()) return false

        if (systemCoreConfig.statesVersion != saveState.metadata.version) {
            throw IncompatibleStateException()
        }

        if (system.hasMultiDiskSupport &&
            retroGameView.getAvailableDisks() > 1 &&
            retroGameView.getCurrentDisk() != saveState.metadata.diskIndex
        ) {
            retroGameView.changeDisk(saveState.metadata.diskIndex)
        }

        val result = retroGameView.unserializeState(saveState.state)
        if (result) {
            onSaveStateLoaded()
        }
        return result
    }

    private suspend fun captureSaveStateLocked(): SaveState? =
        withContext(Dispatchers.IO) {
            saveMutex.withLock {
                runCatching { getCurrentSaveState() }.getOrNull()
            }
        }

    private suspend fun loadSaveStateLocked(saveState: SaveState): Boolean =
        withContext(Dispatchers.IO) {
            saveMutex.withLock {
                loadSaveState(saveState)
            }
        }

    suspend fun saveQuickSave() {
        if (!runtimeStatesSupported.value) {
            sideEffects.showToast(appContext.getString(R.string.game_toast_save_state_failed))
            return
        }
        if (isConsoleStarting()) {
            sideEffects.showToast(appContext.getString(R.string.game_toast_save_state_failed))
            return
        }
        cancelPendingAutoSaveRestore()
        val state = captureSaveStateLocked()
        if (state == null || state.state.isEmpty()) {
            sideEffects.showToast(appContext.getString(R.string.game_toast_save_state_failed))
            return
        }
        runCatching {
            statesManager.setSlotSave(game, state, systemCoreConfig.coreID, StatesManager.QUICK_SAVE_INDEX)
        }.onFailure {
            Timber.e(it, "Error writing the quick save")
            sideEffects.showToast(appContext.getString(R.string.game_toast_save_state_failed))
            return
        }
        sideEffects.showToast(appContext.getString(R.string.game_toast_quick_save_saved))
        runCatching {
            takeScreenshotPreview(StatesManager.QUICK_SAVE_INDEX)
        }
    }

    suspend fun loadQuickSave() {
        if (isHardcoreActive()) {
            sideEffects.showToast(appContext.getString(R.string.game_menu_disabled_in_hardcore))
            return
        }
        if (!runtimeStatesSupported.value) {
            sideEffects.showToast(appContext.getString(R.string.game_toast_load_state_failed))
            return
        }
        if (isConsoleStarting()) {
            sideEffects.showToast(appContext.getString(R.string.game_toast_load_state_failed))
            return
        }
        val state = statesManager.getSlotSave(game, systemCoreConfig.coreID, StatesManager.QUICK_SAVE_INDEX)
        if (state == null) {
            val messageId =
                if (statesManager.getQuickSaveInfo(game, systemCoreConfig.coreID).exists) {
                    R.string.game_toast_load_state_failed
                } else {
                    R.string.game_toast_quick_save_missing
                }
            sideEffects.showToast(appContext.getString(messageId))
            return
        }
        if (loadStateOrExplain(state)) {
            sideEffects.showToast(appContext.getString(R.string.game_toast_quick_save_loaded))
        }
    }

    companion object {
        private const val PPSSPP_VULKAN_WARMUP_DELAY_MS = 350L
        private const val RESTART_RESTORE_TRIES = 10
        private const val RESTART_RESTORE_DELAY_MS = 200L
        private const val PPSSPP_VULKAN_WARMUP_FRAMES = 30
        private const val ARMSX2_VULKAN_SETTLE_MS = 4_000L
    }
}

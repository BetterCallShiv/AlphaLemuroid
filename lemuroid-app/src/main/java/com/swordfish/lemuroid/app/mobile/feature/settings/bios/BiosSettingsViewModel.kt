package com.swordfish.lemuroid.app.mobile.feature.settings.bios

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.threeds.formatThreeDsImportMessage
import com.swordfish.lemuroid.app.shared.game.GameProcessLock
import com.swordfish.lemuroid.lib.bios.Bios
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.bios.Ps2Bios
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.threeds.ThreeDsNandManager
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

class BiosSettingsViewModel(
    private val biosManager: BiosManager,
    directoriesManager: DirectoriesManager,
) : ViewModel() {
    class Factory
        @Inject
        constructor(
            private val biosManager: BiosManager,
            private val directoriesManager: DirectoriesManager,
        ) : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return BiosSettingsViewModel(biosManager, directoriesManager) as T
            }
        }

    data class UiState(
        val detected: List<Bios> = emptyList(),
        val notDetected: List<Bios> = emptyList(),
        val isImporting: Boolean = false,
        val threeDsNandStatus: ThreeDsNandManager.NandStatus? = null,
        val isImportingThreeDs: Boolean = false,
    )

    private val threeDsNandManager = ThreeDsNandManager(directoriesManager)
    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        refreshBiosInfo()
    }

    fun refreshBiosInfo() {
        viewModelScope.launch {
            val info = biosManager.getBiosInfoAsync()
            val threeDsStatus = threeDsNandManager.inspectStatusAsync()
            _uiState.update { state ->
                state.copy(
                    detected = info.detected,
                    notDetected = info.notDetected,
                    threeDsNandStatus = threeDsStatus,
                )
            }
        }
    }

    fun importBiosUris(
        context: Context,
        uris: List<Uri>,
        onComplete: (BiosManager.ImportResult, List<ThreeDsNandManager.ImportResult>) -> Unit,
    ) {
        if (uris.isEmpty() || _uiState.value.isImporting || _uiState.value.isImportingThreeDs) return
        val appCtx = context.applicationContext
        viewModelScope.launch {
            withContext(NonCancellable) {
                _uiState.update { it.copy(isImporting = true) }
                val threeDsResults = mutableListOf<ThreeDsNandManager.ImportResult>()
                val importResult =
                    try {
                        val result =
                            biosManager.importBiosFromUris(appCtx, uris) { nestedArchive ->
                                val isBlocked = GameProcessLock.isHeldByAnotherProcess(appCtx)
                                if (!isBlocked || threeDsNandManager.containsSystemFiles(appCtx, nestedArchive)) {
                                    threeDsResults +=
                                        threeDsNandManager.importFromUris(
                                            context = appCtx,
                                            uris = listOf(nestedArchive),
                                            isBlockedByActiveGame = isBlocked,
                                        )
                                }
                            }
                        val info = biosManager.getBiosInfoAsync()
                        val threeDsStatus = threeDsNandManager.inspectStatusAsync()
                        _uiState.update {
                            it.copy(
                                detected = info.detected,
                                notDetected = info.notDetected,
                                threeDsNandStatus = threeDsStatus,
                                isImporting = false,
                            )
                        }
                        result
                    } catch (t: Throwable) {
                        _uiState.update { it.copy(isImporting = false) }
                        BiosManager.ImportResult(emptyList(), null)
                    }
                onComplete(importResult, threeDsResults)
            }
        }
    }

    fun importThreeDsUris(
        context: Context,
        uris: List<Uri>,
        onComplete: (ThreeDsNandManager.ImportResult) -> Unit,
    ) {
        if (uris.isEmpty()) return
        val appCtx = context.applicationContext
        runThreeDsTask(
            action = {
                threeDsNandManager.importFromUris(
                    context = appCtx,
                    uris = uris,
                    isBlockedByActiveGame = GameProcessLock.isHeldByAnotherProcess(appCtx),
                )
            },
            onComplete = onComplete,
        )
    }

    fun importThreeDsFolder(
        context: Context,
        treeUri: Uri,
        onComplete: (ThreeDsNandManager.ImportResult) -> Unit,
    ) {
        val appCtx = context.applicationContext
        runThreeDsTask(
            action = {
                threeDsNandManager.importFromFolderUri(
                    context = appCtx,
                    treeUri = treeUri,
                    isBlockedByActiveGame = GameProcessLock.isHeldByAnotherProcess(appCtx),
                )
            },
            onComplete = onComplete,
        )
    }

    fun clearThreeDsSystemFiles(
        context: Context,
        onComplete: (Boolean) -> Unit,
    ) {
        val appCtx = context.applicationContext
        runThreeDsTask(
            action = {
                threeDsNandManager.clearImportedSystemFiles(
                    isBlockedByActiveGame = GameProcessLock.isHeldByAnotherProcess(appCtx),
                )
            },
            onComplete = onComplete,
        )
    }

    private inline fun <T> runThreeDsTask(
        crossinline action: suspend () -> T,
        crossinline onComplete: (T) -> Unit,
    ) {
        if (_uiState.value.isImportingThreeDs || _uiState.value.isImporting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingThreeDs = true) }
            try {
                val result = action()
                val status = threeDsNandManager.inspectStatusAsync()
                _uiState.update {
                    it.copy(
                        threeDsNandStatus = status,
                        isImportingThreeDs = false,
                    )
                }
                onComplete(result)
            } finally {
                _uiState.update { it.copy(isImportingThreeDs = false) }
            }
        }
    }

    companion object {
        fun formatImportMessage(
            context: Context,
            result: BiosManager.ImportResult,
            threeDsResults: List<ThreeDsNandManager.ImportResult> = emptyList(),
        ): String {
            val threeDsMessages = mergeThreeDsResults(threeDsResults).map { formatThreeDsImportMessage(context, it) }
            val hasBiosMessage =
                threeDsMessages.isEmpty() || result.imported.isNotEmpty() || result.ps2Refusal != null
            val biosMessage = if (hasBiosMessage) formatBiosImportMessage(context, result) else null
            return (listOfNotNull(biosMessage) + threeDsMessages).joinToString("\n")
        }

        private fun mergeThreeDsResults(
            results: List<ThreeDsNandManager.ImportResult>,
        ): List<ThreeDsNandManager.ImportResult> {
            val successes = results.filterIsInstance<ThreeDsNandManager.ImportResult.Success>()
            val success =
                successes.lastOrNull()?.copy(
                    importedFileCount = successes.sumOf { it.importedFileCount },
                    skippedExistingSaveFiles = successes.sumOf { it.skippedExistingSaveFiles },
                )
            val problems =
                results.filter {
                    it !is ThreeDsNandManager.ImportResult.Success && it != ThreeDsNandManager.ImportResult.NoValidFiles
                }
            return listOfNotNull(success) + problems.distinct()
        }

        private fun formatBiosImportMessage(
            context: Context,
            result: BiosManager.ImportResult,
        ): String {
            val imported = result.imported
            return when (imported.size) {
                0 ->
                    context.getString(
                        result.ps2Refusal?.let { ps2RefusalText(it) } ?: R.string.settings_bios_import_none_found,
                    )
                1 -> context.getString(R.string.settings_bios_import_success_single, imported.first().description)
                else -> context.getString(R.string.settings_bios_import_success_multiple, imported.size)
            }
        }

        fun formatPs2ImportProblem(
            context: Context,
            result: BiosManager.ImportResult,
        ): String {
            val refusal = result.ps2Refusal.takeIf { result.imported.isEmpty() }
            return context.getString(refusal?.let { ps2RefusalText(it) } ?: R.string.ps2_bios_not_found)
        }

        private fun ps2RefusalText(refusal: Ps2Bios.Refusal): Int {
            return when (refusal) {
                Ps2Bios.Refusal.PS1 -> R.string.ps2_bios_refused_ps1
                Ps2Bios.Refusal.PS3 -> R.string.ps2_bios_refused_ps3
                Ps2Bios.Refusal.ARCADE -> R.string.ps2_bios_refused_arcade
                Ps2Bios.Refusal.DAMAGED -> R.string.ps2_bios_refused_damaged
            }
        }
    }
}

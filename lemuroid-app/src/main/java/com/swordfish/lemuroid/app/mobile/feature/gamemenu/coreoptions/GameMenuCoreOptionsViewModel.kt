package com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.swordfish.lemuroid.app.mobile.feature.settings.threeds.ThreeDsUiState
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.threeds.ThreeDsConfigManager
import com.swordfish.lemuroid.lib.threeds.ThreeDsNandManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GameMenuCoreOptionsViewModel(
    application: Application,
    val inputDeviceManager: InputDeviceManager,
) : ViewModel() {
    class Factory(
        val application: Application,
        val inputDeviceManager: InputDeviceManager,
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GameMenuCoreOptionsViewModel(application, inputDeviceManager) as T
        }
    }

    private val appContext = application.applicationContext
    private val directoriesManager = DirectoriesManager(appContext)
    private val threeDsConfigManager = ThreeDsConfigManager(directoriesManager)
    private val threeDsNandManager = ThreeDsNandManager(directoriesManager)

    private val _threeDsUiState = MutableStateFlow(ThreeDsUiState())
    val threeDsUiState: StateFlow<ThreeDsUiState> = _threeDsUiState.asStateFlow()

    val connectedGamePads = inputDeviceManager.getGamePadsObservable().map { it.size }

    fun loadThreeDsState(coreID: CoreID) {
        viewModelScope.launch {
            val (nickname, nand) =
                withContext(Dispatchers.IO) {
                    threeDsConfigManager.readNickname(coreID) to threeDsNandManager.inspectStatus()
                }
            _threeDsUiState.update {
                it.copy(
                    nicknameState = nickname,
                    nandStatus = nand,
                )
            }
        }
    }

    fun saveThreeDsNickname(
        rawNickname: String,
        coreID: CoreID,
        onComplete: (ThreeDsConfigManager.SaveResult) -> Unit,
    ) = runThreeDsTask(
        coreID = coreID,
        action = {
            withContext(Dispatchers.IO) {
                threeDsConfigManager.writeNickname(rawNickname, coreID)
            }
        },
        onComplete = onComplete,
    )

    fun importThreeDsUris(
        uris: List<Uri>,
        coreID: CoreID,
        onComplete: (ThreeDsNandManager.ImportResult) -> Unit,
    ) {
        if (uris.isEmpty()) return
        runThreeDsTask(
            coreID = coreID,
            action = {
                threeDsNandManager.importFromUris(
                    context = appContext,
                    uris = uris,
                    isBlockedByActiveGame = false,
                )
            },
            onComplete = onComplete,
        )
    }

    fun importThreeDsFolder(
        treeUri: Uri,
        coreID: CoreID,
        onComplete: (ThreeDsNandManager.ImportResult) -> Unit,
    ) = runThreeDsTask(
        coreID = coreID,
        action = {
            threeDsNandManager.importFromFolderUri(
                context = appContext,
                treeUri = treeUri,
                isBlockedByActiveGame = false,
            )
        },
        onComplete = onComplete,
    )

    fun clearThreeDsSystemFiles(
        coreID: CoreID,
        onComplete: (Boolean) -> Unit,
    ) = runThreeDsTask(
        coreID = coreID,
        action = {
            threeDsNandManager.clearImportedSystemFiles(
                isBlockedByActiveGame = false,
            )
        },
        onComplete = onComplete,
    )

    private inline fun <T> runThreeDsTask(
        coreID: CoreID,
        crossinline action: suspend () -> T,
        crossinline onComplete: (T) -> Unit,
    ) {
        if (_threeDsUiState.value.isUpdatingFiles) return
        viewModelScope.launch {
            _threeDsUiState.update { it.copy(isUpdatingFiles = true) }
            try {
                val result = action()
                val (nickname, nand) =
                    withContext(Dispatchers.IO) {
                        threeDsConfigManager.readNickname(coreID) to threeDsNandManager.inspectStatus()
                    }
                _threeDsUiState.update {
                    it.copy(
                        nicknameState = nickname,
                        nandStatus = nand,
                        isUpdatingFiles = false,
                    )
                }
                onComplete(result)
            } finally {
                _threeDsUiState.update { it.copy(isUpdatingFiles = false) }
            }
        }
    }
}

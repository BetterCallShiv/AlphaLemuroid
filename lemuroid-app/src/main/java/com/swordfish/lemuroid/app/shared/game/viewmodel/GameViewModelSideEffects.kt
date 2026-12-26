package com.swordfish.lemuroid.app.shared.game.viewmodel

import android.widget.Toast
import androidx.annotation.StringRes
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.touchinput.radial.sensors.TiltConfiguration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GameViewModelSideEffects(private val scope: CoroutineScope) {
    sealed interface UiEffect {
        data class ShowMenu(
            val currentTiltConfiguration: TiltConfiguration,
            val tiltConfigurations: List<TiltConfiguration>,
        ) : UiEffect

        data class ShowToast(
            val message: String,
            val length: Int = Toast.LENGTH_SHORT,
        ) : UiEffect

        data class SuccessfulFinish(val exitApp: Boolean = false) : UiEffect

        data class RequestQuit(val exitApp: Boolean) : UiEffect

        data object ResetGame : UiEffect

        data object ToggleAudioMute : UiEffect

        data class FailureFinish(
            val message: String,
            val isMissingBios: Boolean = false,
            val vulkanBlockedCore: CoreID? = null,
            val customGpuDriverId: String? = null,
            val customGpuDriverName: String? = null,
            val killProcess: Boolean = false,
        ) : UiEffect

        data object VulkanFallbackRestart : UiEffect

        data class VulkanRestartPrompt(
            @StringRes val messageRes: Int,
        ) : UiEffect

        data class ReloadGame(
            val loadSave: Boolean,
        ) : UiEffect

        data class VulkanFailureFinish(
            val message: String,
            val killProcess: Boolean,
            val vulkanBlockedCore: CoreID? = null,
            val customGpuDriverId: String? = null,
            val customGpuDriverName: String? = null,
        ) : UiEffect

        data object LoadQuickSave : UiEffect

        data object SaveQuickSave : UiEffect

        data object ToggleFastForward : UiEffect

        data object ShowFastForwardSpeedDialog : UiEffect

        data object ShowRewindSpeedDialog : UiEffect

        data class RewindInput(val pressed: Boolean) : UiEffect

        data object CaptureScreenshot : UiEffect
    }

    private val uiEffects = Channel<UiEffect>(Channel.BUFFERED)

    fun getUiEffects(): Flow<UiEffect> {
        return uiEffects.receiveAsFlow()
    }

    fun showToast(
        message: String,
        length: Int = Toast.LENGTH_SHORT,
    ) {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.ShowToast(message, length))
            }
        }
    }

    fun showMenu(
        tilt: GameViewModelTilt,
        inputs: GameViewModelInput,
    ) {
        scope.launch {
            val currentTiltConfiguration = tilt.getTiltConfiguration().firstOrNull() ?: return@launch
            val tiltConfigurations = inputs.getAllTiltConfigurations()

            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.ShowMenu(currentTiltConfiguration, tiltConfigurations))
            }
        }
    }

    fun loadQuickSave() {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.LoadQuickSave)
            }
        }
    }

    fun requestSuccessfulFinish(exitApp: Boolean = false) {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.SuccessfulFinish(exitApp))
            }
        }
    }

    fun requestQuit(exitApp: Boolean) {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.RequestQuit(exitApp))
            }
        }
    }

    fun requestReset() {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.ResetGame)
            }
        }
    }

    fun toggleAudioMute() {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.ToggleAudioMute)
            }
        }
    }

    fun requestFailureFinish(
        message: String,
        isMissingBios: Boolean = false,
        vulkanBlockedCore: CoreID? = null,
        customGpuDriverId: String? = null,
        customGpuDriverName: String? = null,
        killProcess: Boolean = false,
    ) {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(
                    UiEffect.FailureFinish(
                        message = message,
                        isMissingBios = isMissingBios,
                        vulkanBlockedCore = vulkanBlockedCore,
                        customGpuDriverId = customGpuDriverId,
                        customGpuDriverName = customGpuDriverName,
                        killProcess = killProcess,
                    ),
                )
            }
        }
    }

    fun requestVulkanFallbackRestart() {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.VulkanFallbackRestart)
            }
        }
    }

    fun requestVulkanRestartPrompt(
        @StringRes messageRes: Int,
    ) {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.VulkanRestartPrompt(messageRes))
            }
        }
    }

    fun requestReloadGame(loadSave: Boolean) {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.ReloadGame(loadSave))
            }
        }
    }

    fun requestVulkanFailureFinish(
        message: String,
        killProcess: Boolean,
        vulkanBlockedCore: CoreID? = null,
        customGpuDriverId: String? = null,
        customGpuDriverName: String? = null,
    ) {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(
                    UiEffect.VulkanFailureFinish(
                        message = message,
                        killProcess = killProcess,
                        vulkanBlockedCore = vulkanBlockedCore,
                        customGpuDriverId = customGpuDriverId,
                        customGpuDriverName = customGpuDriverName,
                    ),
                )
            }
        }
    }

    fun saveQuickSave() {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.SaveQuickSave)
            }
        }
    }

    fun toggleFastForward() {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.ToggleFastForward)
            }
        }
    }

    fun showFastForwardSpeedDialog() {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.ShowFastForwardSpeedDialog)
            }
        }
    }

    fun showRewindSpeedDialog() {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.ShowRewindSpeedDialog)
            }
        }
    }

    fun sendRewindInput(pressed: Boolean) {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.RewindInput(pressed))
            }
        }
    }

    fun captureScreenshot() {
        scope.launch {
            withContext(Dispatchers.Main) {
                uiEffects.send(UiEffect.CaptureScreenshot)
            }
        }
    }
}

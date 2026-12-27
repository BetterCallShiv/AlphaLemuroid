package com.swordfish.lemuroid.app.tv.gamemenu

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.Fragment
import com.swordfish.lemuroid.app.shared.GameMenuContract
import com.swordfish.lemuroid.app.shared.coreoptions.CoreOption
import com.swordfish.lemuroid.app.shared.coreoptions.LemuroidCoreOption
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.app.shared.settings.OverscanCropConfig
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState
import com.swordfish.lemuroid.app.tv.shared.TVBaseSettingsActivity
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.saves.StatesManager
import com.swordfish.lemuroid.lib.saves.StatesPreviewManager
import java.security.InvalidParameterException
import javax.inject.Inject

class TVGameMenuActivity : TVBaseSettingsActivity() {
    @Inject
    lateinit var statesManager: StatesManager

    @Inject
    lateinit var statesPreviewManager: StatesPreviewManager

    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    var coreOptionsScope: SettingsScope = SettingsScope.GAME
    var coreOptionsRevision: Int = 0
    var resetCoreOptionsRequested: Boolean = false

    fun markResetCoreOptionsRequested() {
        resetCoreOptionsRequested = true
        setResult(
            Activity.RESULT_OK,
            Intent().putExtra(GameMenuContract.RESULT_RESET_CORE_OPTIONS, true),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            val game =
                intent.extras?.getSerializable(GameMenuContract.EXTRA_GAME) as Game?
                    ?: throw InvalidParameterException("Missing EXTRA_GAME")

            val core =
                intent.extras?.getSerializable(
                    GameMenuContract.EXTRA_SYSTEM_CORE_CONFIG,
                ) as SystemCoreConfig?
                    ?: throw InvalidParameterException("Missing EXTRA_SYSTEM_CORE_CONFIG")

            val options =
                (intent.extras?.getSerializable(GameMenuContract.EXTRA_CORE_OPTIONS) as? Array<*>)
                    ?.filterIsInstance<LemuroidCoreOption>()
                    ?.toTypedArray()
                    ?: throw InvalidParameterException("Missing EXTRA_CORE_OPTIONS")

            val advancedOptions =
                (intent.extras?.getSerializable(GameMenuContract.EXTRA_ADVANCED_CORE_OPTIONS) as? Array<*>)
                    ?.filterIsInstance<LemuroidCoreOption>()
                    ?.toTypedArray()
                    ?: throw InvalidParameterException("Missing EXTRA_ADVANCED_CORE_OPTIONS")

            val allCoreOptions =
                (intent.extras?.getSerializable(GameMenuContract.EXTRA_ALL_CORE_OPTIONS) as? Array<*>)
                    ?.filterIsInstance<CoreOption>()
                    ?.toTypedArray()
                    ?: emptyArray()

            val numDisks =
                intent.extras?.getInt(GameMenuContract.EXTRA_DISKS)
                    ?: throw InvalidParameterException("Missing EXTRA_DISKS")

            val currentDisk =
                intent.extras?.getInt(GameMenuContract.EXTRA_CURRENT_DISK)
                    ?: throw InvalidParameterException("Missing EXTRA_CURRENT_DISK")

            val audioEnabled =
                intent.extras?.getBoolean(GameMenuContract.EXTRA_AUDIO_ENABLED)
                    ?: throw InvalidParameterException("Missing EXTRA_AUDIO_ENABLED")

            val fastForwardEnabled =
                intent.extras?.getBoolean(GameMenuContract.EXTRA_FAST_FORWARD)
                    ?: throw InvalidParameterException("Missing EXTRA_FAST_FORWARD")

            val fastForwardSupported =
                intent.extras?.getBoolean(GameMenuContract.EXTRA_FAST_FORWARD_SUPPORTED)
                    ?: throw InvalidParameterException("Missing EXTRA_FAST_FORWARD_SUPPORTED")

            val fastForwardSpeed =
                intent.extras?.getInt(GameMenuContract.EXTRA_FAST_FORWARD_SPEED, 2) ?: 2

            val rewindSupported =
                intent.extras?.getBoolean(GameMenuContract.EXTRA_REWIND_SUPPORTED, false) ?: false

            val rewindEnabled =
                intent.extras?.getBoolean(GameMenuContract.EXTRA_REWIND_ENABLED, false) ?: false

            val rewindSpeed =
                intent.extras?.getInt(GameMenuContract.EXTRA_REWIND_SPEED, 1) ?: 1

            val rewindMode =
                intent.extras?.getString(GameMenuContract.EXTRA_REWIND_MODE) ?: "hold"

            val statesSupported =
                intent.extras?.getBoolean(
                    GameMenuContract.EXTRA_STATES_SUPPORTED,
                    core.statesSupported,
                ) ?: core.statesSupported

            val hdMode = intent.extras?.getBoolean(GameMenuContract.EXTRA_HD_MODE, false) ?: false
            val screenFilter = intent.extras?.getString(GameMenuContract.EXTRA_SCREEN_FILTER) ?: "auto"
            val casSharpening = intent.extras?.getBoolean(GameMenuContract.EXTRA_CAS_SHARPENING, false) ?: false
            val showFps = intent.extras?.getBoolean(GameMenuContract.EXTRA_SHOW_FPS, false) ?: false
            val aspectRatioMode = intent.extras?.getString(GameMenuContract.EXTRA_ASPECT_RATIO_MODE) ?: "original"
            val overscanCrop =
                OverscanCropConfig.parse(
                    intent.extras?.getString(GameMenuContract.EXTRA_OVERSCAN_CROP),
                )
            val vulkanSession =
                intent.extras?.getBoolean(GameMenuContract.EXTRA_VULKAN_SESSION, false) ?: false
            val activeGpuDriverName =
                intent.extras?.getString(GameMenuContract.EXTRA_ACTIVE_GPU_DRIVER_NAME)
            val activeGpuDriverKey =
                intent.extras?.getString(GameMenuContract.EXTRA_ACTIVE_GPU_DRIVER_KEY)
                    ?: VulkanDeviceState.SYSTEM_DRIVER_KEY

            val fragment =
                TVGameMenuFragmentWrapper(
                    statesManager,
                    statesPreviewManager,
                    inputDeviceManager,
                    game,
                    core,
                    statesSupported,
                    options,
                    advancedOptions,
                    allCoreOptions,
                    numDisks,
                    currentDisk,
                    audioEnabled,
                    fastForwardEnabled,
                    fastForwardSupported,
                    fastForwardSpeed,
                    rewindSupported,
                    rewindEnabled,
                    rewindSpeed,
                    rewindMode,
                    hdMode,
                    screenFilter,
                    casSharpening,
                    showFps,
                    aspectRatioMode,
                    overscanCrop,
                    vulkanSession,
                    activeGpuDriverName,
                    activeGpuDriverKey,
                )
            supportFragmentManager.beginTransaction().replace(android.R.id.content, fragment)
                .commit()
        }
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    class TVGameMenuFragmentWrapper(
        private val statesManager: StatesManager,
        private val statesPreviewManager: StatesPreviewManager,
        private val inputDeviceManager: InputDeviceManager,
        private val game: Game,
        private val systemCoreConfig: SystemCoreConfig,
        private val statesSupported: Boolean,
        private val coreOptions: Array<LemuroidCoreOption>,
        private val advancedCoreOptions: Array<LemuroidCoreOption>,
        private val allCoreOptions: Array<CoreOption>,
        private val numDisks: Int,
        private val currentDisk: Int,
        private val audioEnabled: Boolean,
        private val fastForwardEnabled: Boolean,
        private val fastForwardSupported: Boolean,
        private val fastForwardSpeed: Int,
        private val rewindSupported: Boolean,
        private val rewindEnabled: Boolean,
        private val rewindSpeed: Int,
        private val rewindMode: String,
        private val hdMode: Boolean,
        private val screenFilter: String,
        private val casSharpening: Boolean,
        private val showFps: Boolean,
        private val aspectRatioMode: String,
        private val overscanCrop: OverscanCropConfig,
        private val vulkanSession: Boolean,
        private val activeGpuDriverName: String?,
        private val activeGpuDriverKey: String,
    ) : BaseSettingsFragmentWrapper() {
        override fun createFragment(): Fragment {
            return TVGameMenuFragment(
                statesManager,
                statesPreviewManager,
                inputDeviceManager,
                game,
                systemCoreConfig,
                statesSupported,
                coreOptions,
                advancedCoreOptions,
                allCoreOptions,
                numDisks,
                currentDisk,
                audioEnabled,
                fastForwardEnabled,
                fastForwardSupported,
                fastForwardSpeed,
                rewindSupported,
                rewindEnabled,
                rewindSpeed,
                rewindMode,
                hdMode,
                screenFilter,
                casSharpening,
                showFps,
                aspectRatioMode,
                overscanCrop,
                vulkanSession,
                activeGpuDriverName,
                activeGpuDriverKey,
            )
        }
    }
}

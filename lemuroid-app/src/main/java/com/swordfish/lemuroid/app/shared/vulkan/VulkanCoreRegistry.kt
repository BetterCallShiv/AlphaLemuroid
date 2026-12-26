package com.swordfish.lemuroid.app.shared.vulkan

import android.content.Context
import android.os.Build
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.libretrodroid.VulkanSupportInfo

object VulkanCoreRegistry {
    private const val VULKAN_1_1 = (1 shl 22) or (1 shl 12)

    class DeviceFeatures(
        val effectiveApiVersion: Int,
        val storage8: Boolean,
        val storage16: Boolean,
        val externalMemoryHost: Boolean,
    ) {
        companion object {
            fun from(info: VulkanSupportInfo): DeviceFeatures =
                DeviceFeatures(
                    effectiveApiVersion = info.effectiveApiVersion,
                    storage8 = info.storage8,
                    storage16 = info.storage16,
                    externalMemoryHost = info.externalMemoryHost,
                )
        }
    }

    private class ControlledOption(
        val key: String,
        val vulkanValue: String,
        val openGlValue: String,
        val lockedOnOpenGl: Boolean,
        val openGlValues: Set<String>? = null,
        val lockedForSession: Boolean = false,
    )

    private class Entry(
        val enabled: Boolean,
        val option: ControlledOption?,
        val restartOnlyKeys: Set<String> = emptySet(),
        val alwaysRestartOnlyKeys: Set<String> = emptySet(),
        val requirement: ((DeviceFeatures) -> Boolean)? = null,
        val defaultVulkan: Boolean = false,
        val vulkanOnly: Boolean = false,
        val minSdk: Int = 0,
        val offersVulkanRetry: Boolean = false,
    )

    private val entries: Map<CoreID, Entry> =
        mapOf(
            CoreID.PPSSPP to
                Entry(
                    enabled = true,
                    option = ControlledOption("ppsspp_backend", "vulkan", "opengl", lockedOnOpenGl = true),
                    restartOnlyKeys = setOf("ppsspp_internal_resolution"),
                ),
            CoreID.SWANSTATION to
                Entry(
                    enabled = true,
                    option = ControlledOption("swanstation_GPU_Renderer", "Vulkan", "OpenGL", lockedOnOpenGl = false),
                ),
            CoreID.FLYCAST to Entry(enabled = true, option = null),
            CoreID.DOLPHIN to
                Entry(
                    enabled = true,
                    option = null,
                    alwaysRestartOnlyKeys = setOf("dolphin_efb_scale"),
                ),
            CoreID.VITA3K to
                Entry(
                    enabled = true,
                    option = null,
                    requirement = { features -> features.effectiveApiVersion >= VULKAN_1_1 },
                    defaultVulkan = true,
                    vulkanOnly = true,
                ),
            CoreID.ARMSX2 to
                Entry(
                    enabled = true,
                    option =
                        ControlledOption(
                            "armsx2_renderer",
                            "Vulkan",
                            "OpenGL",
                            lockedOnOpenGl = true,
                            openGlValues = setOf("OpenGL"),
                        ),
                    requirement = { features -> features.effectiveApiVersion >= VULKAN_1_1 },
                    defaultVulkan = true,
                    minSdk = Build.VERSION_CODES.P,
                    offersVulkanRetry = true,
                ),
            CoreID.AZAHAR to
                Entry(
                    enabled = true,
                    option =
                        ControlledOption(
                            "citra_graphics_api",
                            "Vulkan",
                            "OpenGL",
                            lockedOnOpenGl = false,
                            openGlValues = setOf("OpenGL", "Software"),
                            lockedForSession = true,
                        ),
                    defaultVulkan = true,
                ),
            CoreID.MUPEN64_PLUS_NEXT to
                Entry(
                    enabled = true,
                    option = ControlledOption("mupen64plus-rdp-plugin", "parallel", "gliden64", lockedOnOpenGl = false),
                    restartOnlyKeys =
                        setOf(
                            "mupen64plus-parallel-rdp-upscaling",
                            "mupen64plus-parallel-rdp-super-sampled-read-back",
                            "mupen64plus-parallel-rdp-super-sampled-read-back-dither",
                        ),
                    requirement = { features ->
                        features.effectiveApiVersion >= VULKAN_1_1 &&
                            features.storage8 &&
                            features.storage16 &&
                            features.externalMemoryHost
                    },
                ),
        )

    fun isEnabled(coreId: CoreID): Boolean = entries[coreId]?.enabled == true

    fun isVulkanOnly(coreId: CoreID?): Boolean = coreId != null && entries[coreId]?.vulkanOnly == true

    fun offersVulkanRetry(coreId: CoreID): Boolean = entries[coreId]?.offersVulkanRetry == true

    fun canRunOnDevice(
        context: Context,
        coreId: CoreID,
    ): Boolean {
        if (Build.VERSION.SDK_INT < (entries[coreId]?.minSdk ?: 0)) return false
        if (!isVulkanOnly(coreId)) return true
        return worksWithAnyDriver(context) { driverKey ->
            isSettingVisible(context, coreId, driverKey) &&
                VulkanDeviceState.cachedProbeAvailable(context, driverKey) != false
        }
    }

    private fun worksWithAnyDriver(
        context: Context,
        works: (String) -> Boolean,
    ): Boolean = works(VulkanDeviceState.SYSTEM_DRIVER_KEY) || GpuDriverSupport.installedDriverKeys(context).any(works)

    fun isApiChoiceVisible(
        context: Context,
        coreId: CoreID?,
        driverKey: String,
    ): Boolean = !isVulkanOnly(coreId) && isSettingVisible(context, coreId, driverKey)

    fun restartOnlyKeys(coreId: CoreID): Set<String> = entries[coreId]?.restartOnlyKeys ?: emptySet()

    fun alwaysRestartOnlyKeys(coreId: CoreID): Set<String> = entries[coreId]?.alwaysRestartOnlyKeys ?: emptySet()

    fun defaultGraphicsApi(
        context: Context,
        coreId: CoreID?,
        driverKey: String,
    ): String {
        if (coreId == null || entries[coreId]?.defaultVulkan != true) return GameProfileConfig.GRAPHICS_API_OPENGL
        if (isVulkanOnly(coreId)) return GameProfileConfig.GRAPHICS_API_VULKAN
        if (!isSettingVisible(context, coreId, driverKey)) return GameProfileConfig.GRAPHICS_API_OPENGL
        val systemDriverFailed =
            driverKey == VulkanDeviceState.SYSTEM_DRIVER_KEY && VulkanDeviceState.cachedProbeAvailable(context) == false
        return if (systemDriverFailed) GameProfileConfig.GRAPHICS_API_OPENGL else GameProfileConfig.GRAPHICS_API_VULKAN
    }

    fun sessionLockedKeys(coreId: CoreID): Set<String> {
        val option = entries[coreId]?.option ?: return emptySet()
        return if (option.lockedForSession) setOf(option.key) else emptySet()
    }

    fun hasEnabledCore(): Boolean = entries.values.any { it.enabled }

    fun isSettingVisible(
        context: Context,
        coreId: CoreID?,
    ): Boolean =
        (coreId == null || isEnabled(coreId)) &&
            worksWithAnyDriver(context) { isSettingVisible(context, coreId, it) }

    fun isSettingVisible(
        context: Context,
        coreId: CoreID?,
        driverKey: String,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        if (driverKey == VulkanDeviceState.SYSTEM_DRIVER_KEY && VulkanDeviceState.isVulkanDisabled(context)) return false
        if (coreId == null) return hasEnabledCore()
        if (!isEnabled(coreId)) return false
        val requirement = entries[coreId]?.requirement ?: return true
        val features = VulkanDeviceState.cachedProbeFeatures(context, driverKey) ?: return true
        return requirement(features)
    }

    fun supports(
        coreId: CoreID,
        info: VulkanSupportInfo,
    ): Boolean {
        if (!isEnabled(coreId) || !info.available) return false
        val requirement = entries[coreId]?.requirement ?: return true
        return requirement(DeviceFeatures.from(info))
    }

    fun lockedOptionKey(
        context: Context,
        coreId: CoreID,
        vulkanSelected: Boolean,
        driverKey: String,
    ): String? {
        if (!isSettingVisible(context, coreId, driverKey)) return null
        val option = entries[coreId]?.option ?: return null
        return if (vulkanSelected || option.lockedOnOpenGl) option.key else null
    }

    fun applyOptionOverrides(
        context: Context,
        coreId: CoreID,
        useVulkan: Boolean,
        variables: Map<String, String>,
        driverKey: String,
    ): Map<String, String> {
        val option = entries[coreId]?.option ?: return variables
        if (useVulkan && !isSettingVisible(context, coreId, driverKey)) return variables
        val value =
            when {
                useVulkan -> option.vulkanValue
                variables[option.key] == option.vulkanValue -> option.openGlValue
                option.openGlValues != null && variables[option.key] !in option.openGlValues -> option.openGlValue
                else -> return variables
            }
        return variables + (option.key to value)
    }
}

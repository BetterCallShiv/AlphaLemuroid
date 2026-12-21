package com.swordfish.lemuroid.app.shared.vulkan

import android.content.Context
import android.os.Build
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.VulkanSupportInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

object VulkanApiResolver {
    suspend fun shouldUseVulkan(
        context: Context,
        coreId: CoreID,
        graphicsApi: String,
        coreLibraryPath: String?,
    ): Boolean {
        val reason = withContext(Dispatchers.IO) { firstFailingReason(context, coreId, graphicsApi, coreLibraryPath) }
        if (reason != null) {
            Timber.i("Graphics API for $coreId: OpenGL ($reason)")
            return false
        }
        Timber.i("Graphics API for $coreId: Vulkan")
        return true
    }

    private fun firstFailingReason(
        context: Context,
        coreId: CoreID,
        graphicsApi: String,
        coreLibraryPath: String?,
    ): String? {
        if (graphicsApi != GameProfileConfig.GRAPHICS_API_VULKAN && !VulkanCoreRegistry.isVulkanOnly(coreId)) {
            return "setting is $graphicsApi"
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return "SDK ${Build.VERSION.SDK_INT} is below 28"
        if (!VulkanCoreRegistry.isEnabled(coreId)) return "core not enabled in the Vulkan registry"
        if (VulkanDeviceState.isVulkanDisabled(context)) return "Vulkan disabled on this device"

        if (VulkanDeviceState.hasProbeCrashed(context)) return "Vulkan probe crashed earlier on this device"
        if (!VulkanDeviceState.beginProbe(context)) return "Vulkan probe crashed earlier on this device"
        AppLoggingManager.ensureNativeLoggingConfigured(context)
        val probe = runCatching { LibretroDroid.queryVulkanSupport() }.getOrNull()
        VulkanDeviceState.endProbe(context)
        if (probe == null) {
            VulkanDeviceState.storeProbe(context, false, "probe failed", null, null)
            return "probe failed"
        }
        logProbe(probe)
        VulkanDeviceState.storeProbe(
            context,
            probe.available,
            probe.failureReason,
            probe.driverVersion,
            VulkanCoreRegistry.DeviceFeatures.from(probe),
            vendorId = probe.vendorId,
            deviceName = probe.deviceName,
        )
        if (!probe.available) return "probe: ${probe.failureReason}"

        if (!VulkanCoreRegistry.supports(coreId, probe)) return "core requirements not met by this device"
        val coreIdentity = VulkanDeviceState.coreIdentity(coreLibraryPath, context)
        if (VulkanDeviceState.checkBlockForLaunch(context, coreId, probe.driverVersion, coreIdentity)) {
            return "Vulkan blocked for this core"
        }
        if (VulkanDeviceState.previousLaunchCrashed(context, coreId)) {
            val reason = VulkanDeviceState.BLOCK_REASON_CRASH
            VulkanDeviceState.block(context, coreId, reason, probe.driverVersion, coreIdentity)
            return "previous Vulkan launch crashed"
        }
        VulkanDeviceState.markLaunchPending(context, coreId)
        return null
    }

    private fun logProbe(probe: VulkanSupportInfo) {
        Timber.i(
            "Vulkan probe: available=${probe.available} reason=${probe.failureReason} " +
                "device=${probe.deviceName} api=${VulkanSupportInfo.versionName(probe.effectiveApiVersion)} " +
                "storage8=${probe.storage8} storage16=${probe.storage16} externalMemoryHost=${probe.externalMemoryHost}",
        )
    }
}

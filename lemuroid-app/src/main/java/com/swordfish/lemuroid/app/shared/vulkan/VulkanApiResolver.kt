package com.swordfish.lemuroid.app.shared.vulkan

import android.content.Context
import android.os.Build
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.lemuroid.lib.vulkan.GpuDriverManager
import com.swordfish.lemuroid.lib.vulkan.GpuDriverTestStatus
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.VulkanSupportInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread

data class VulkanResolutionResult(
    val useVulkan: Boolean,
    val activeDriverKey: String = VulkanDeviceState.SYSTEM_DRIVER_KEY,
    val activeDriverDisplayName: String? = null,
    val customDriverId: String? = null,
    val customDriverFailedReason: String? = null,
)

object VulkanApiResolver {
    suspend fun shouldUseVulkan(
        context: Context,
        coreId: CoreID,
        graphicsApi: String,
        coreLibraryPath: String?,
        gpuDriverId: String = GameProfileConfig.GPU_DRIVER_SYSTEM,
    ): VulkanResolutionResult {
        val outcome =
            withContext(Dispatchers.IO) {
                resolveOnIo(context, coreId, graphicsApi, coreLibraryPath, gpuDriverId)
            }
        if (!outcome.result.useVulkan) {
            Timber.i("Graphics API for $coreId: OpenGL (${outcome.reason})")
        } else {
            val driverLabel = outcome.result.activeDriverDisplayName ?: "System Driver"
            Timber.i("Graphics API for $coreId: Vulkan (driver=$driverLabel)")
        }
        return outcome.result
    }

    private data class ResolutionOutcome(
        val result: VulkanResolutionResult,
        val reason: String? = null,
    )

    private fun resolveOnIo(
        context: Context,
        coreId: CoreID,
        graphicsApi: String,
        coreLibraryPath: String?,
        gpuDriverId: String,
    ): ResolutionOutcome {
        if (graphicsApi != GameProfileConfig.GRAPHICS_API_VULKAN && !VulkanCoreRegistry.isVulkanOnly(coreId)) {
            return ResolutionOutcome(VulkanResolutionResult(useVulkan = false), "setting is $graphicsApi")
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return ResolutionOutcome(VulkanResolutionResult(useVulkan = false), "SDK ${Build.VERSION.SDK_INT} is below 28")
        }
        if (!VulkanCoreRegistry.isEnabled(coreId)) {
            return ResolutionOutcome(VulkanResolutionResult(useVulkan = false), "core not enabled in the Vulkan registry")
        }

        val manager = GpuDriverManager(context)
        val nativeConfig =
            if (gpuDriverId.isNotBlank() &&
                gpuDriverId != GameProfileConfig.GPU_DRIVER_SYSTEM &&
                GpuDriverSupport.isDeviceEligible(context)
            ) {
                manager.resolveNativeLaunchConfig(gpuDriverId)
            } else {
                null
            }
        val isCustom = nativeConfig != null
        val driverKey = nativeConfig?.driver?.cacheKey ?: VulkanDeviceState.SYSTEM_DRIVER_KEY
        val driverDisplayName = nativeConfig?.driver?.name
        val customDriverId = nativeConfig?.driver?.id

        fun customFailure(reason: String): ResolutionOutcome =
            ResolutionOutcome(
                result =
                    VulkanResolutionResult(
                        useVulkan = false,
                        activeDriverKey = driverKey,
                        activeDriverDisplayName = driverDisplayName,
                        customDriverId = customDriverId,
                        customDriverFailedReason = reason,
                    ),
                reason = "custom driver ($driverDisplayName): $reason",
            )

        if (!isCustom && VulkanDeviceState.isVulkanDisabled(context)) {
            return ResolutionOutcome(VulkanResolutionResult(useVulkan = false), "Vulkan disabled on this device")
        }

        if (VulkanDeviceState.hasProbeCrashed(context, driverKey)) {
            return if (isCustom) {
                customFailure("probe-crashed")
            } else {
                ResolutionOutcome(VulkanResolutionResult(useVulkan = false), "Vulkan probe crashed earlier on this device")
            }
        }
        if (isCustom && VulkanDeviceState.hasProbeTimedOut(context, driverKey)) {
            return customFailure(VulkanDeviceState.PROBE_TIMED_OUT_REASON)
        }
        if (!VulkanDeviceState.beginProbe(context, driverKey)) {
            if (isCustom && customDriverId != null) {
                manager.updateTestResult(customDriverId, GpuDriverTestStatus.CRASHED, failureReason = "probe-crashed")
                return customFailure("probe-crashed")
            }
            return ResolutionOutcome(VulkanResolutionResult(useVulkan = false), "Vulkan probe crashed earlier on this device")
        }

        AppLoggingManager.ensureNativeLoggingConfigured(context)
        if (nativeConfig != null) {
            val configured =
                runCatching {
                    LibretroDroid.configureCustomVulkanDriver(
                        nativeConfig.hookLibDir,
                        nativeConfig.tmpLibDir,
                        nativeConfig.customDriverDir,
                        nativeConfig.customDriverName,
                        nativeConfig.fileRedirectDir,
                        true,
                    )
                }.getOrDefault(false)
            if (!configured) {
                VulkanDeviceState.endProbe(context, driverKey)
                manager.updateTestResult(nativeConfig.driver.id, GpuDriverTestStatus.FAILED, failureReason = "configure-failed")
                return customFailure("configure-failed")
            }
            Timber.i(
                "Configured custom Vulkan driver: %s (%s, sha256=%s)",
                nativeConfig.driver.name,
                nativeConfig.customDriverName,
                nativeConfig.driver.sha256.take(12),
            )
        }

        val probeResult = runCatching { if (isCustom) queryCustomDriver() else LibretroDroid.queryVulkanSupport() }
        VulkanDeviceState.endProbe(context, driverKey)
        if (isCustom && customDriverId != null && probeResult.exceptionOrNull() is TimeoutException) {
            val reason = VulkanDeviceState.PROBE_TIMED_OUT_REASON
            VulkanDeviceState.storeProbe(context, false, reason, null, null, driverKey = driverKey)
            manager.updateTestResult(customDriverId, GpuDriverTestStatus.FAILED, failureReason = reason)
            return customFailure(reason)
        }
        val probe = probeResult.getOrNull()
        if (probe == null) {
            VulkanDeviceState.storeProbe(context, false, "probe failed", null, null, driverKey = driverKey)
            if (isCustom && customDriverId != null) {
                manager.updateTestResult(customDriverId, GpuDriverTestStatus.FAILED, failureReason = "probe-failed")
                return customFailure("probe-failed")
            }
            return ResolutionOutcome(VulkanResolutionResult(useVulkan = false), "probe failed")
        }

        logProbe(probe)
        VulkanDeviceState.storeProbe(
            context = context,
            available = probe.available,
            reason = probe.failureReason,
            driverVersion = probe.driverVersion,
            features = VulkanCoreRegistry.DeviceFeatures.from(probe),
            vendorId = probe.vendorId,
            deviceName = probe.deviceName,
            driverName = probe.driverName,
            driverInfo = probe.driverInfo,
            customDriverLoaded = probe.customDriverLoaded,
            deviceApiVersion = probe.deviceApiVersion,
            driverKey = driverKey,
        )

        val coreIdentity = VulkanDeviceState.coreIdentity(coreLibraryPath, context)
        if (isCustom && (!probe.available || !probe.customDriverLoaded)) {
            val failReason =
                probe.failureReason.ifBlank {
                    if (!probe.customDriverLoaded) "custom-driver-fallback" else "unavailable"
                }
            if (customDriverId != null) {
                manager.updateTestResult(
                    id = customDriverId,
                    status = GpuDriverTestStatus.FAILED,
                    apiVersion = probe.deviceApiVersion,
                    driverName = probe.driverName,
                    driverInfo = probe.driverInfo,
                    failureReason = failReason,
                )
            }
            VulkanDeviceState.block(
                context = context,
                coreId = coreId,
                reason = VulkanDeviceState.BLOCK_REASON_INIT,
                driverVersion = probe.driverVersion,
                coreIdentity = coreIdentity,
                driverKey = driverKey,
            )
            return customFailure(failReason)
        }

        if (isCustom && customDriverId != null && probe.available && probe.customDriverLoaded) {
            manager.updateTestResult(
                id = customDriverId,
                status = GpuDriverTestStatus.PASSED,
                apiVersion = probe.deviceApiVersion.takeIf { it > 0 } ?: probe.effectiveApiVersion,
                driverName = probe.driverName.ifBlank { probe.deviceName },
                driverInfo = probe.driverInfo,
                failureReason = "",
            )
        }

        if (!probe.available) {
            return ResolutionOutcome(VulkanResolutionResult(useVulkan = false), "probe: ${probe.failureReason}")
        }

        if (!VulkanCoreRegistry.supports(coreId, probe)) {
            return if (isCustom) {
                customFailure("core-requirements-not-met")
            } else {
                ResolutionOutcome(VulkanResolutionResult(useVulkan = false), "core requirements not met by this device")
            }
        }
        if (VulkanDeviceState.checkBlockForLaunch(context, coreId, probe.driverVersion, coreIdentity, driverKey)) {
            return if (isCustom) {
                customFailure("blocked-after-previous-error")
            } else {
                ResolutionOutcome(VulkanResolutionResult(useVulkan = false), "Vulkan blocked for this core")
            }
        }
        if (VulkanDeviceState.previousLaunchCrashed(context, coreId, driverKey)) {
            val reason = VulkanDeviceState.BLOCK_REASON_CRASH
            VulkanDeviceState.block(context, coreId, reason, probe.driverVersion, coreIdentity, driverKey)
            if (isCustom && customDriverId != null) {
                manager.updateTestResult(
                    id = customDriverId,
                    status = GpuDriverTestStatus.CRASHED,
                    failureReason = "crashed-during-launch",
                )
                return customFailure("previous-launch-crashed")
            }
            return ResolutionOutcome(VulkanResolutionResult(useVulkan = false), "previous Vulkan launch crashed")
        }
        VulkanDeviceState.markLaunchPending(context, coreId, driverKey)
        return ResolutionOutcome(
            result =
                VulkanResolutionResult(
                    useVulkan = true,
                    activeDriverKey = driverKey,
                    activeDriverDisplayName = driverDisplayName,
                    customDriverId = customDriverId,
                ),
        )
    }

    private fun queryCustomDriver(): VulkanSupportInfo? {
        val query = FutureTask { LibretroDroid.queryVulkanSupport() }
        thread(isDaemon = true, name = "CustomVulkanDriver") { query.run() }
        return query.get(VulkanDriverProbeClient.PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
    }

    private fun logProbe(probe: VulkanSupportInfo) {
        Timber.i(
            "Vulkan probe: available=${probe.available} reason=${probe.failureReason} " +
                "device=${probe.deviceName} driverName=${probe.driverName} driverInfo=${probe.driverInfo} " +
                "customRequested=${probe.customDriverRequested} customLoaded=${probe.customDriverLoaded} " +
                "api=${VulkanSupportInfo.versionName(probe.effectiveApiVersion)} " +
                "deviceApi=${VulkanSupportInfo.versionName(probe.deviceApiVersion)} " +
                "storage8=${probe.storage8} storage16=${probe.storage16} externalMemoryHost=${probe.externalMemoryHost}",
        )
    }
}

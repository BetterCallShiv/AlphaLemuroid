package com.swordfish.lemuroid.app.shared.vulkan

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Process
import androidx.annotation.StringRes
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.SettingsManager
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.lib.vulkan.GpuDriverManager
import com.swordfish.libretrodroid.LibretroDroid
import java.io.File

object GpuDriverSupport {
    private const val QUALCOMM_VENDOR_ID = 0x5143
    private const val KGSL_DEVICE_PATH = "/dev/kgsl-3d0"

    fun isDeviceEligible(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        if (!Process.is64Bit()) return false
        if (!Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a")) return false
        val nativeSupported = runCatching { LibretroDroid.isCustomVulkanDriverSupported() }.getOrDefault(false)
        if (!nativeSupported) return false
        return isQualcommAdreno(context)
    }

    fun driverKeyForScope(
        context: Context,
        prefs: SharedPreferences,
        scope: SettingsScope,
        gameId: Int?,
        systemId: String?,
    ): String {
        val globalKeys = SettingsManager.globalDisplayKeys(context)
        val driverId = GameProfileConfig.resolveDisplay(prefs, scope, gameId, systemId, globalKeys).gpuDriverId
        val driver =
            if (driverId != GameProfileConfig.GPU_DRIVER_SYSTEM && isDeviceEligible(context)) {
                GpuDriverManager(context).findDriver(driverId)
            } else {
                null
            }
        return driver?.cacheKey ?: VulkanDeviceState.SYSTEM_DRIVER_KEY
    }

    fun installedDriverKeys(context: Context): List<String> =
        if (isDeviceEligible(context)) GpuDriverManager(context).listDrivers().map { it.cacheKey } else emptyList()

    @StringRes
    fun ineligibilityReasonRes(context: Context): Int? =
        if (isDeviceEligible(context)) null else R.string.settings_gpu_driver_requires_adreno_64

    private fun isQualcommAdreno(context: Context): Boolean {
        val cachedVendorId = VulkanDeviceState.cachedSystemVendorId(context)
        if (cachedVendorId != null) {
            return cachedVendorId == QUALCOMM_VENDOR_ID
        }
        val cachedDeviceName = VulkanDeviceState.cachedProbeDriverInfo(context)?.deviceName.orEmpty()
        if (cachedDeviceName.contains("adreno", ignoreCase = true)) {
            return true
        }
        if (runCatching { File(KGSL_DEVICE_PATH).exists() }.getOrDefault(false)) {
            return true
        }
        if (Build.HARDWARE.contains("qcom", ignoreCase = true)) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            Build.SOC_MANUFACTURER.contains("qualcomm", ignoreCase = true)
        ) {
            return true
        }
        return false
    }
}

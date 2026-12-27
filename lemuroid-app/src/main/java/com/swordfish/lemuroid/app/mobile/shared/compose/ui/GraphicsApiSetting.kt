package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.alorma.compose.settings.storage.base.SettingValueState
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.lib.library.CoreID

val GRAPHICS_API_VALUES = listOf(GameProfileConfig.GRAPHICS_API_OPENGL, GameProfileConfig.GRAPHICS_API_VULKAN)

fun graphicsApiIndex(value: String): Int = GRAPHICS_API_VALUES.indexOf(value).coerceAtLeast(0)

@Composable
fun GraphicsApiSetting(
    state: SettingValueState<Int>,
    coreId: CoreID?,
    modifier: Modifier = Modifier,
    driverKey: String = VulkanDeviceState.SYSTEM_DRIVER_KEY,
    showIcon: Boolean = false,
    onSelected: (String) -> Unit = {},
    onRetryVulkan: () -> Unit = {},
) {
    val context = LocalContext.current
    val available = remember(driverKey) { VulkanDeviceState.cachedProbeAvailable(context, driverKey) != false }
    var blocked by remember(coreId, driverKey) {
        mutableStateOf(coreId != null && VulkanDeviceState.isBlocked(context, coreId, driverKey))
    }
    val items =
        listOf(
            stringResource(R.string.settings_graphics_api_opengl),
            stringResource(R.string.settings_graphics_api_vulkan),
        )
    val deviceSupport = remember { deviceGraphicsSupport(context) }
    val note =
        when {
            !available -> stringResource(vulkanUnavailableRes(driverKey))
            blocked && coreId != null -> stringResource(R.string.settings_graphics_api_blocked, coreId.coreDisplayName)
            else -> deviceSupport
        }

    val title = stringResource(R.string.settings_title_graphics_api)
    val tryAgainTitle = stringResource(R.string.settings_graphics_api_try_again)

    LemuroidSettingsList(
        modifier = modifier,
        icon =
            if (showIcon) {
                { Icon(imageVector = Icons.Outlined.DeveloperBoard, contentDescription = title) }
            } else {
                null
            },
        enabled = available,
        state = state,
        title = { Text(text = title) },
        items = items,
        useSelectedValueAsSubtitle = available && !blocked,
        subtitle = { Text(text = note) },
        onItemSelected = { index, _ -> onSelected(GRAPHICS_API_VALUES[index]) },
    )

    if (available && blocked && coreId != null) {
        LemuroidSettingsMenuLink(
            title = { Text(text = tryAgainTitle) },
            icon =
                if (showIcon) {
                    { Icon(imageVector = Icons.Outlined.Refresh, contentDescription = tryAgainTitle) }
                } else {
                    null
                },
            onClick = {
                VulkanDeviceState.clearBlock(context, coreId, driverKey)
                blocked = false
                onRetryVulkan()
            },
        )
    }
}

@StringRes
fun vulkanUnavailableRes(driverKey: String): Int =
    if (driverKey == VulkanDeviceState.SYSTEM_DRIVER_KEY) {
        R.string.settings_graphics_api_not_supported
    } else {
        R.string.settings_graphics_api_driver_not_supported
    }

fun deviceGlEsVersion(context: Context): String {
    val configInfo =
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)
            ?.deviceConfigurationInfo
    val req = configInfo?.reqGlEsVersion ?: 0
    if (req <= 0) return "2.0"
    return configInfo?.glEsVersion?.takeIf { it.isNotEmpty() }
        ?: if (req >= 0x30000) "3.${req and 0xFFFF}" else "2.0"
}

private fun deviceGraphicsSupport(context: Context): String {
    val glEsVersion = deviceGlEsVersion(context)
    val openGl = context.getString(R.string.settings_graphics_api_device_opengl, glEsVersion)
    val vulkanVersion = deviceVulkanVersion(context)
    return if (vulkanVersion != null) {
        val vulkan = context.getString(R.string.settings_graphics_api_device_vulkan, "${vulkanVersion.first}.${vulkanVersion.second}")
        context.getString(R.string.settings_graphics_api_device_support, openGl, vulkan)
    } else {
        context.getString(R.string.settings_graphics_api_device_support_no_vulkan, openGl)
    }
}

private fun decodeVulkanVersion(version: Int): Pair<Int, Int>? {
    if (version <= 0) return null
    return ((version ushr 22) and 0x7f) to ((version ushr 12) and 0x3ff)
}

fun deviceVulkanVersion(context: Context): Pair<Int, Int>? {
    val version =
        context.packageManager.systemAvailableFeatures
            .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
            ?.version
            ?: return null
    return decodeVulkanVersion(version)
}

fun vulkanSessionLabel(
    context: Context,
    driverKey: String = VulkanDeviceState.SYSTEM_DRIVER_KEY,
): String {
    val cachedInfo = VulkanDeviceState.cachedProbeDriverInfo(context, driverKey)
    val effectiveVersion =
        cachedInfo?.deviceApiVersion
            ?.takeIf { it > 0 }
            ?.let(::decodeVulkanVersion)
            ?: VulkanDeviceState.cachedProbeFeatures(context, driverKey)
                ?.effectiveApiVersion
                ?.let(::decodeVulkanVersion)
            ?: VulkanDeviceState.cachedProbeFeatures(context)
                ?.effectiveApiVersion
                ?.let(::decodeVulkanVersion)
            ?: deviceVulkanVersion(context)
            ?: return context.getString(R.string.core_settings_renderer_name_vulkan)
    return context.getString(
        R.string.settings_graphics_api_device_vulkan,
        "${effectiveVersion.first}.${effectiveVersion.second}",
    )
}

private val OPENGL_ONLY_HW_CORES =
    setOf(
        CoreID.CITRA,
        CoreID.YABASANSHIRO,
    )

fun activeRendererLabel(
    context: Context,
    useVulkan: Boolean,
    coreId: CoreID? = null,
    activeGpuDriverName: String? = null,
    activeDriverKey: String = VulkanDeviceState.SYSTEM_DRIVER_KEY,
): String {
    if (coreId != null && !VulkanCoreRegistry.isEnabled(coreId) && coreId !in OPENGL_ONLY_HW_CORES) {
        return context.getString(R.string.core_settings_renderer_badge_sw)
    }
    val showVulkan = (coreId != null && VulkanCoreRegistry.isVulkanOnly(coreId)) || useVulkan
    if (showVulkan) {
        val base = vulkanSessionLabel(context, activeDriverKey)
        return if (!activeGpuDriverName.isNullOrBlank()) "$base · $activeGpuDriverName" else base
    }
    return context.getString(R.string.settings_graphics_api_device_opengl, deviceGlEsVersion(context))
}

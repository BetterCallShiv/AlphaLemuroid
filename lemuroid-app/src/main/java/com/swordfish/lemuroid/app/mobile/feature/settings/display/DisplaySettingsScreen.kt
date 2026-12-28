package com.swordfish.lemuroid.app.mobile.feature.settings.display

import android.content.SharedPreferences
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToSettingsRoute
import com.swordfish.lemuroid.app.mobile.feature.settings.search.SettingsSearchIds
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.DisplayFilterSheet
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.GRAPHICS_API_VALUES
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.GraphicsApiSetting
import com.swordfish.lemuroid.app.shared.settings.DisplayFilterCatalog
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.shared.settings.HDModeQuality
import com.swordfish.lemuroid.app.shared.settings.SettingsScope
import com.swordfish.lemuroid.app.shared.vulkan.GpuDriverSupport
import com.swordfish.lemuroid.app.shared.vulkan.VulkanCoreRegistry
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.app.utils.android.getGLSLVersion
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.vulkan.GpuDriverManager
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSlider
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.intPreferenceState
import com.swordfish.lemuroid.app.utils.android.settings.settingsHighlightTarget
import com.swordfish.lemuroid.app.utils.android.stringListResource

@Composable
fun DisplaySettingsScreen(
    modifier: Modifier = Modifier,
    navController: NavController,
    highlightKey: String? = null,
) {
    val context = LocalContext.current
    val prefs = remember(context) { SharedPreferencesHelper.getSharedPreferences(context) }
    val gpuDriverKey = stringResource(id = R.string.pref_key_gpu_driver)
    val hdMode = booleanPreferenceState(R.string.pref_key_hd_mode, false)
    val immersiveMode = booleanPreferenceState(R.string.pref_key_enable_immersive_mode, false)
    val isGles3 = remember(context) { context.getGLSLVersion() >= 3 }
    val gpuDriverEligible = remember(context) { GpuDriverSupport.isDeviceEligible(context) }
    var gpuDriverRevision by remember { mutableIntStateOf(0) }
    val graphicsApiDriverKey =
        remember(context, gpuDriverRevision) {
            val systemDriverWorks =
                !VulkanDeviceState.isVulkanDisabled(context) && VulkanDeviceState.cachedProbeAvailable(context) != false
            if (systemDriverWorks) {
                VulkanDeviceState.SYSTEM_DRIVER_KEY
            } else {
                GpuDriverSupport.driverKeyForScope(context, prefs, SettingsScope.GLOBAL, null, null)
            }
        }
    val graphicsApiVisible =
        remember(context, graphicsApiDriverKey) {
            VulkanCoreRegistry.isSettingVisible(context, null, graphicsApiDriverKey)
        }

    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            gpuDriverRevision++
        }
    }

    DisposableEffect(prefs, gpuDriverKey) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                if (changedKey == null || changedKey == gpuDriverKey) {
                    gpuDriverRevision++
                }
            }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val activeGpuDriverLabel =
        remember(context, gpuDriverEligible, gpuDriverRevision) {
            if (!gpuDriverEligible) {
                context.getString(R.string.settings_gpu_driver_requires_adreno_64)
            } else {
                val selectedId = prefs.getString(gpuDriverKey, GameProfileConfig.GPU_DRIVER_SYSTEM)
                val driver = GpuDriverManager(context).findDriver(selectedId)
                driver?.name ?: context.getString(R.string.settings_gpu_driver_system)
            }
        }

    LemuroidSettingsPage(modifier = modifier) {
        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_group_rendering_shaders)) },
        ) {
            if (graphicsApiVisible) {
                GraphicsApiSetting(
                    state =
                        indexPreferenceState(
                            R.string.pref_key_graphics_api,
                            GameProfileConfig.GRAPHICS_API_OPENGL,
                            GRAPHICS_API_VALUES,
                        ),
                    coreId = null,
                    driverKey = graphicsApiDriverKey,
                )
            }
            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.GPU_DRIVERS, highlightKey),
                enabled = gpuDriverEligible,
                title = { Text(text = stringResource(id = R.string.settings_title_gpu_drivers)) },
                subtitle = { Text(text = activeGpuDriverLabel) },
                onClick = { navController.navigateToSettingsRoute(MainRoute.SETTINGS_GPU_DRIVERS) },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.HD_MODE, highlightKey),
                state = hdMode,
                title = { Text(text = stringResource(id = R.string.settings_title_hd_mode)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_hd_mode)) },
            )
            val hdModeQualityState =
                intPreferenceState(
                    key = stringResource(id = R.string.pref_key_hd_mode_quality),
                    default = 2,
                )
            val hdModeQualityLabel =
                stringResource(id = HDModeQuality.parse(hdModeQualityState.value).labelResId())
            LemuroidSettingsSlider(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.HD_QUALITY, highlightKey),
                enabled = hdMode.value,
                state = hdModeQualityState,
                steps = 3,
                valueRange = 0f..4f,
                title = { Text(text = stringResource(R.string.settings_title_hd_quality)) },
                subtitle = {
                    Text(
                        text = "${stringResource(id = R.string.settings_description_hd_quality)} ($hdModeQualityLabel)",
                    )
                },
            )

            val filterKeys = remember { DisplayFilterCatalog.options.map { it.key } }
            val shaderFilterState =
                indexPreferenceState(
                    R.string.pref_key_shader_filter,
                    "auto",
                    filterKeys,
                )
            val activeFilterOption =
                DisplayFilterCatalog.resolveOption(
                    filterKeys.getOrElse(shaderFilterState.value) { "auto" },
                    isGles3,
                )
            var showDisplayFilterSheet by remember { mutableStateOf(false) }

            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.DISPLAY_FILTER, highlightKey),
                enabled = !hdMode.value,
                title = { Text(text = stringResource(id = R.string.display_filter)) },
                subtitle = {
                    Text(
                        text =
                            if (hdMode.value) {
                                stringResource(id = R.string.game_menu_display_filter_hd_disabled)
                            } else {
                                "${stringResource(id = activeFilterOption.labelRes)} " +
                                    "(${stringResource(id = activeFilterOption.category.titleRes)})"
                            },
                    )
                },
                onClick = { showDisplayFilterSheet = true },
            )

            if (showDisplayFilterSheet) {
                DisplayFilterSheet(
                    selectedKey = activeFilterOption.key,
                    isGles3 = isGles3,
                    onSelect = { selectedKey ->
                        val newIndex = filterKeys.indexOf(selectedKey)
                        if (newIndex >= 0) {
                            shaderFilterState.value = newIndex
                        }
                    },
                    onDismiss = { showDisplayFilterSheet = false },
                )
            }

            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.MOTION_BLUR, highlightKey),
                enabled = isGles3,
                state = booleanPreferenceState(R.string.pref_key_motion_blur_mix_frames, false),
                title = { Text(text = stringResource(id = R.string.settings_title_motion_blur)) },
                subtitle = {
                    Text(
                        text =
                            stringResource(
                                id =
                                    if (isGles3) {
                                        R.string.settings_description_motion_blur
                                    } else {
                                        R.string.shader_filter_gles2_note
                                    },
                            ),
                    )
                },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.CAS_SHARPENING, highlightKey),
                enabled = isGles3,
                state = booleanPreferenceState(R.string.pref_key_cas_sharpening, false),
                title = { Text(text = stringResource(id = R.string.settings_title_cas_sharpening)) },
                subtitle = {
                    Text(
                        text =
                            stringResource(
                                id =
                                    if (isGles3) {
                                        R.string.settings_description_cas_sharpening
                                    } else {
                                        R.string.shader_filter_cas_gles2_note
                                    },
                            ),
                    )
                },
            )
        }

        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_group_screen_layout)) },
        ) {
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.IMMERSIVE_MODE, highlightKey),
                state = immersiveMode,
                title = { Text(text = stringResource(id = R.string.settings_title_immersive_mode)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_immersive_mode)) },
            )
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.SCREEN_ROTATION, highlightKey),
                state =
                    indexPreferenceState(
                        R.string.pref_key_screen_rotation,
                        GameProfileConfig.SCREEN_ROTATION_AUTO,
                        stringListResource(R.array.pref_key_screen_rotation_values).toList(),
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_screen_rotation)) },
                items = stringListResource(R.array.pref_key_screen_rotation_display_names),
            )
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.ASPECT_RATIO_MODE, highlightKey),
                state =
                    indexPreferenceState(
                        R.string.pref_key_aspect_ratio_mode,
                        "original",
                        stringListResource(R.array.pref_key_aspect_ratio_mode_values).toList(),
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_aspect_ratio_mode)) },
                items = stringListResource(R.array.pref_key_aspect_ratio_mode_display_names),
            )
            LemuroidSettingsList(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.VIEWPORT_ALIGNMENT, highlightKey),
                state =
                    indexPreferenceState(
                        R.string.pref_key_viewport_alignment,
                        "center",
                        stringListResource(R.array.pref_key_viewport_alignment_values).toList(),
                    ),
                title = { Text(text = stringResource(id = R.string.settings_title_viewport_alignment)) },
                items = stringListResource(R.array.pref_key_viewport_alignment_display_names),
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.AVOID_DISPLAY_CUTOUT, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_avoid_display_cutout, true),
                title = { Text(text = stringResource(id = R.string.settings_title_avoid_display_cutout)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_avoid_display_cutout)) },
            )
            LemuroidSettingsSwitch(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.SHOW_FPS, highlightKey),
                state = booleanPreferenceState(R.string.pref_key_show_fps, false),
                title = { Text(text = stringResource(id = R.string.settings_title_show_fps)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_show_fps)) },
            )
        }
    }
}

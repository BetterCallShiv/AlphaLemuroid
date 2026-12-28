/*
 * GameSystem.kt
 *
 * Copyright (C) 2017 Retrograde Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.swordfish.lemuroid.lib.library

import androidx.annotation.StringRes
import com.swordfish.lemuroid.lib.R
import com.swordfish.lemuroid.lib.bios.Ps2Bios
import com.swordfish.lemuroid.lib.bios.VitaFirmware
import com.swordfish.lemuroid.lib.controller.ControllerConfig
import com.swordfish.lemuroid.lib.core.CoreVariable
import java.util.Locale

data class GameSystem(
    val id: SystemID,
    val libretroFullName: String,
    @StringRes
    val titleResId: Int,
    @StringRes
    val shortTitleResId: Int,
    val systemCoreConfigs: List<SystemCoreConfig>,
    val uniqueExtensions: List<String>,
    val scanOptions: ScanOptions = ScanOptions(),
    val supportedExtensions: List<String> = uniqueExtensions,
    val hasMultiDiskSupport: Boolean = false,
    val fastForwardSupport: Boolean = true,
    val hasTouchScreen: Boolean = false,
) {
    companion object {
        private fun multiPortConfigs(
            vararg configs: ControllerConfig,
            ports: IntRange = 0..3,
        ): HashMap<Int, ArrayList<ControllerConfig>> {
            return HashMap<Int, ArrayList<ControllerConfig>>().apply {
                for (port in ports) {
                    put(port, arrayListOf(*configs))
                }
            }
        }

        private val SYSTEMS =
            listOf(
                GameSystem(
                    SystemID.ATARI2600,
                    "Atari - 2600",
                    R.string.game_system_title_atari2600,
                    R.string.game_system_abbr_atari2600,
                    listOf(
                        SystemCoreConfig(
                            coreID = CoreID.STELLA,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "stella_filter",
                                        R.string.setting_stella_filter,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_stella_filter_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "composite",
                                                R.string.value_stella_filter_composite,
                                            ),
                                            ExposedSetting.Value(
                                                "s-video",
                                                R.string.value_stella_filter_svideo,
                                            ),
                                            ExposedSetting.Value("rgb", R.string.value_stella_filter_rgb),
                                            ExposedSetting.Value(
                                                "badly adjusted",
                                                R.string.value_stella_filter_badlyadjusted,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "stella_crop_hoverscan",
                                        R.string.setting_stella_crop_hoverscan,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.ATARI_2600),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("a26"),
                ),
                GameSystem(
                    SystemID.NES,
                    "Nintendo - Nintendo Entertainment System",
                    R.string.game_system_title_nes,
                    R.string.game_system_abbr_nes,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FCEUMM,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fceumm_overscan_h",
                                        R.string.setting_fceumm_overscan_h,
                                    ),
                                    ExposedSetting(
                                        "fceumm_overscan_v",
                                        R.string.setting_fceumm_overscan_v,
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fceumm_nospritelimit",
                                        R.string.setting_fceumm_nospritelimit,
                                    ),
                                ),
                            controllerConfigs = multiPortConfigs(ControllerConfigs.NES),
                        ),
                    ),
                    uniqueExtensions = listOf("nes"),
                ),
                GameSystem(
                    SystemID.SNES,
                    "Nintendo - Super Nintendo Entertainment System",
                    R.string.game_system_title_snes,
                    R.string.game_system_abbr_snes,
                    listOf(
                        SystemCoreConfig(
                            CoreID.SNES9X,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.SNES),
                                    1 to arrayListOf(ControllerConfigs.SNES),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("smc", "sfc", "fig", "bs"),
                ),
                GameSystem(
                    SystemID.SMS,
                    "Sega - Master System - Mark III",
                    R.string.game_system_title_sms,
                    R.string.game_system_abbr_sms,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GENESIS_PLUS_GX,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_blargg_ntsc_filter",
                                        R.string.setting_genesis_plus_gx_blargg_ntsc_filter,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "monochrome",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_monochrome,
                                            ),
                                            ExposedSetting.Value(
                                                "composite",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_composite,
                                            ),
                                            ExposedSetting.Value(
                                                "svideo",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_svideo,
                                            ),
                                            ExposedSetting.Value(
                                                "rgb",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_rgb,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "genesis_plus_gx_left_border",
                                        R.string.setting_genesis_plus_gx_left_border,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_genesis_plus_gx_left_border_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "left border",
                                                R.string.value_genesis_plus_gx_left_border_left,
                                            ),
                                            ExposedSetting.Value(
                                                "left & right borders",
                                                R.string.value_genesis_plus_gx_left_border_left_right,
                                            ),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_no_sprite_limit",
                                        R.string.setting_genesis_plus_gx_no_sprite_limit,
                                    ),
                                    ExposedSetting(
                                        "genesis_plus_gx_overscan",
                                        R.string.setting_genesis_plus_gx_overscan,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_genesis_plus_gx_overscan_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "top/bottom",
                                                R.string.value_genesis_plus_gx_overscan_topbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "left/right",
                                                R.string.value_genesis_plus_gx_overscan_leftright,
                                            ),
                                            ExposedSetting.Value(
                                                "full",
                                                R.string.value_genesis_plus_gx_overscan_full,
                                            ),
                                        ),
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.SMS),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("sms"),
                ),
                GameSystem(
                    SystemID.GENESIS,
                    "Sega - Mega Drive - Genesis",
                    R.string.game_system_title_genesis,
                    R.string.game_system_abbr_genesis,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GENESIS_PLUS_GX,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_blargg_ntsc_filter",
                                        R.string.setting_genesis_plus_gx_blargg_ntsc_filter,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "monochrome",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_monochrome,
                                            ),
                                            ExposedSetting.Value(
                                                "composite",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_composite,
                                            ),
                                            ExposedSetting.Value(
                                                "svideo",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_svideo,
                                            ),
                                            ExposedSetting.Value(
                                                "rgb",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_rgb,
                                            ),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_no_sprite_limit",
                                        R.string.setting_genesis_plus_gx_no_sprite_limit,
                                    ),
                                    ExposedSetting(
                                        "genesis_plus_gx_overscan",
                                        R.string.setting_genesis_plus_gx_overscan,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_genesis_plus_gx_overscan_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "top/bottom",
                                                R.string.value_genesis_plus_gx_overscan_topbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "left/right",
                                                R.string.value_genesis_plus_gx_overscan_leftright,
                                            ),
                                            ExposedSetting.Value(
                                                "full",
                                                R.string.value_genesis_plus_gx_overscan_full,
                                            ),
                                        ),
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_3,
                                            ControllerConfigs.GENESIS_6,
                                        ),
                                    1 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_3,
                                            ControllerConfigs.GENESIS_6,
                                        ),
                                    2 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_3,
                                            ControllerConfigs.GENESIS_6,
                                        ),
                                    3 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_3,
                                            ControllerConfigs.GENESIS_6,
                                        ),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("gen", "smd", "md"),
                ),
                GameSystem(
                    SystemID.SEGACD,
                    "Sega - Mega-CD - Sega CD",
                    R.string.game_system_title_scd,
                    R.string.game_system_abbr_scd,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GENESIS_PLUS_GX,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_blargg_ntsc_filter",
                                        R.string.setting_genesis_plus_gx_blargg_ntsc_filter,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "monochrome",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_monochrome,
                                            ),
                                            ExposedSetting.Value(
                                                "composite",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_composite,
                                            ),
                                            ExposedSetting.Value(
                                                "svideo",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_svideo,
                                            ),
                                            ExposedSetting.Value(
                                                "rgb",
                                                R.string.value_genesis_plus_gx_blargg_ntsc_filter_rgb,
                                            ),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_no_sprite_limit",
                                        R.string.setting_genesis_plus_gx_no_sprite_limit,
                                    ),
                                    ExposedSetting(
                                        "genesis_plus_gx_overscan",
                                        R.string.setting_genesis_plus_gx_overscan,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_genesis_plus_gx_overscan_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "top/bottom",
                                                R.string.value_genesis_plus_gx_overscan_topbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "left/right",
                                                R.string.value_genesis_plus_gx_overscan_leftright,
                                            ),
                                            ExposedSetting.Value(
                                                "full",
                                                R.string.value_genesis_plus_gx_overscan_full,
                                            ),
                                        ),
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_3,
                                            ControllerConfigs.GENESIS_6,
                                        ),
                                    1 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_3,
                                            ControllerConfigs.GENESIS_6,
                                        ),
                                    2 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_3,
                                            ControllerConfigs.GENESIS_6,
                                        ),
                                    3 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_3,
                                            ControllerConfigs.GENESIS_6,
                                        ),
                                ),
                            regionalBIOSFiles =
                                mapOf(
                                    "Europe" to "bios_CD_E.bin",
                                    "Japan" to "bios_CD_J.bin",
                                    "USA" to "bios_CD_U.bin",
                                ),
                        ),
                    ),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                            scanBySimilarSerial = true,
                        ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("cue", "iso", "chd"),
                ),
                GameSystem(
                    SystemID.GG,
                    "Sega - Game Gear",
                    R.string.game_system_title_gg,
                    R.string.game_system_abbr_gg,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GENESIS_PLUS_GX,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_lcd_filter",
                                        R.string.setting_genesis_plus_gx_lcd_filter,
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "genesis_plus_gx_no_sprite_limit",
                                        R.string.setting_genesis_plus_gx_no_sprite_limit,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.GG),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("gg"),
                ),
                GameSystem(
                    SystemID.GB,
                    "Nintendo - Game Boy",
                    R.string.game_system_title_gb,
                    R.string.game_system_abbr_gb,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GAMBATTE,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "gambatte_gb_colorization",
                                        R.string.setting_gambatte_gb_colorization,
                                    ),
                                    ExposedSetting(
                                        "gambatte_gb_internal_palette",
                                        R.string.setting_gambatte_gb_internal_palette,
                                    ),
                                    ExposedSetting(
                                        "gambatte_mix_frames",
                                        R.string.setting_gambatte_mix_frames,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_gambatte_mix_frames_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "mix",
                                                R.string.value_gambatte_mix_frames_mix,
                                            ),
                                            ExposedSetting.Value(
                                                "lcd_ghosting",
                                                R.string.value_gambatte_mix_frames_lcd_ghosting,
                                            ),
                                            ExposedSetting.Value(
                                                "lcd_ghosting_fast",
                                                R.string.value_gambatte_mix_frames_lcd_ghosting_fast,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "gambatte_dark_filter_level",
                                        R.string.setting_gambatte_dark_filter_level,
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("gambatte_gb_colorization", "internal"),
                                    CoreVariable("gambatte_gb_internal_palette", "GB - Pocket"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.GB),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("gb"),
                ),
                GameSystem(
                    SystemID.GBC,
                    "Nintendo - Game Boy Color",
                    R.string.game_system_title_gbc,
                    R.string.game_system_abbr_gbc,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GAMBATTE,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "gambatte_mix_frames",
                                        R.string.setting_gambatte_mix_frames,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_gambatte_mix_frames_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "mix",
                                                R.string.value_gambatte_mix_frames_mix,
                                            ),
                                            ExposedSetting.Value(
                                                "lcd_ghosting",
                                                R.string.value_gambatte_mix_frames_lcd_ghosting,
                                            ),
                                            ExposedSetting.Value(
                                                "lcd_ghosting_fast",
                                                R.string.value_gambatte_mix_frames_lcd_ghosting_fast,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "gambatte_gbc_color_correction",
                                        R.string.setting_gambatte_gbc_color_correction,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_gambatte_gbc_color_correction_disabled,
                                            ),
                                            ExposedSetting.Value(
                                                "always",
                                                R.string.value_gambatte_gbc_color_correction_always,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "gambatte_dark_filter_level",
                                        R.string.setting_gambatte_dark_filter_level,
                                    ),
                                ),
                            rumbleSupported = true,
                            defaultSettings =
                                listOf(
                                    CoreVariable("gambatte_gbc_color_correction", "disabled"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.GB),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("gbc"),
                ),
                GameSystem(
                    SystemID.GBA,
                    "Nintendo - Game Boy Advance",
                    R.string.game_system_title_gba,
                    R.string.game_system_abbr_gba,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MGBA,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "mgba_solar_sensor_level",
                                        R.string.setting_mgba_solar_sensor_level,
                                    ),
                                    ExposedSetting(
                                        "mgba_interframe_blending",
                                        R.string.setting_mgba_interframe_blending,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "OFF",
                                                R.string.value_mgba_interframe_blending_off,
                                            ),
                                            ExposedSetting.Value(
                                                "mix",
                                                R.string.value_mgba_interframe_blending_mix,
                                            ),
                                            ExposedSetting.Value(
                                                "lcd_ghosting",
                                                R.string.value_mgba_interframe_blending_lcd_ghosting,
                                            ),
                                            ExposedSetting.Value(
                                                "lcd_ghosting_fast",
                                                R.string.value_mgba_interframe_blending_lcd_ghosting_fast,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mgba_frameskip",
                                        R.string.setting_mgba_frameskip,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "disabled",
                                                R.string.value_mgba_frameskip_disabled,
                                            ),
                                            ExposedSetting.Value("auto", R.string.value_mgba_frameskip_auto),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mgba_color_correction",
                                        R.string.setting_mgba_color_correction,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "OFF",
                                                R.string.value_mgba_color_correction_off,
                                            ),
                                            ExposedSetting.Value(
                                                "GBA",
                                                R.string.value_mgba_color_correction_gba,
                                            ),
                                        ),
                                    ),
                                ),
                            rumbleSupported = true,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.GBA),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("gba"),
                ),
                GameSystem(
                    SystemID.N64,
                    "Nintendo - Nintendo 64",
                    R.string.game_system_title_n64,
                    R.string.game_system_abbr_n64,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MUPEN64_PLUS_NEXT,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "mupen64plus-43screensize",
                                        R.string.setting_mupen64plus_43screensize,
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-aspect",
                                        R.string.setting_mupen64plus_aspect,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "4:3",
                                                R.string.value_mupen64plus_aspect_4_3,
                                            ),
                                            ExposedSetting.Value(
                                                "16:9",
                                                R.string.value_mupen64plus_aspect_16_9,
                                            ),
                                            ExposedSetting.Value(
                                                "16:9 adjusted",
                                                R.string.value_mupen64plus_aspect_16_9_adjusted,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-EnableOverscan",
                                        R.string.setting_mupen64plus_enable_overscan,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "Enabled",
                                                R.string.value_mupen64plus_overscan_enabled,
                                            ),
                                            ExposedSetting.Value(
                                                "Disabled",
                                                R.string.value_mupen64plus_overscan_disabled,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-OverscanTop",
                                        R.string.setting_mupen64plus_overscan_top,
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-OverscanBottom",
                                        R.string.setting_mupen64plus_overscan_bottom,
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-OverscanLeft",
                                        R.string.setting_mupen64plus_overscan_left,
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-OverscanRight",
                                        R.string.setting_mupen64plus_overscan_right,
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-cpucore",
                                        R.string.setting_mupen64plus_cpucore,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "dynamic_recompiler",
                                                R.string.value_mupen64plus_cpucore_dynamicrecompiler,
                                            ),
                                            ExposedSetting.Value(
                                                "pure_interpreter",
                                                R.string.value_mupen64plus_cpucore_pureinterpreter,
                                            ),
                                            ExposedSetting.Value(
                                                "cached_interpreter",
                                                R.string.value_mupen64plus_cpucore_cachedinterpreter,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-BilinearMode",
                                        R.string.setting_mupen64plus_BilinearMode,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "standard",
                                                R.string.value_mupen64plus_bilinearmode_standard,
                                            ),
                                            ExposedSetting.Value(
                                                "3point",
                                                R.string.value_mupen64plus_bilinearmode_3point,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-pak1",
                                        R.string.setting_mupen64plus_pak1,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "memory",
                                                R.string.value_mupen64plus_mupen64plus_pak1_memory,
                                            ),
                                            ExposedSetting.Value(
                                                "rumble",
                                                R.string.value_mupen64plus_mupen64plus_pak1_rumble,
                                            ),
                                            ExposedSetting.Value(
                                                "none",
                                                R.string.value_mupen64plus_mupen64plus_pak1_none,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "mupen64plus-pak2",
                                        R.string.setting_mupen64plus_pak2,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "none",
                                                R.string.value_mupen64plus_mupen64plus_pak2_none,
                                            ),
                                            ExposedSetting.Value(
                                                "rumble",
                                                R.string.value_mupen64plus_mupen64plus_pak2_rumble,
                                            ),
                                        ),
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("mupen64plus-43screensize", "320x240"),
                                    CoreVariable("mupen64plus-FrameDuping", "True"),
                                ),
                            controllerConfigs = multiPortConfigs(ControllerConfigs.N64),
                            rumbleSupported = true,
                            skipDuplicateFrames = false,
                            rewindSupported = false,
                        ),
                    ),
                    uniqueExtensions = listOf("n64", "z64"),
                ),
                GameSystem(
                    SystemID.PSX,
                    "Sony - PlayStation",
                    R.string.game_system_title_psx,
                    R.string.game_system_abbr_psx,
                    listOf(
                        SystemCoreConfig(
                            CoreID.PCSX_REARMED,
                            controllerConfigs =
                                hashMapOf(
                                    0 to
                                        arrayListOf(
                                            ControllerConfigs.PSX_STANDARD,
                                            ControllerConfigs.PSX_DUALSHOCK,
                                        ),
                                    1 to
                                        arrayListOf(
                                            ControllerConfigs.PSX_STANDARD,
                                            ControllerConfigs.PSX_DUALSHOCK,
                                        ),
                                    2 to
                                        arrayListOf(
                                            ControllerConfigs.PSX_STANDARD,
                                            ControllerConfigs.PSX_DUALSHOCK,
                                        ),
                                    3 to
                                        arrayListOf(
                                            ControllerConfigs.PSX_STANDARD,
                                            ControllerConfigs.PSX_DUALSHOCK,
                                        ),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "pcsx_rearmed_neon_enhancement_enable",
                                        R.string.setting_pcsx_rearmed_neon_enhancement_enable,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_psxclock",
                                        R.string.setting_pcsx_rearmed_psxclock,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_screen_centering",
                                        R.string.setting_pcsx_rearmed_screen_centering,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_show_overscan",
                                        R.string.setting_pcsx_rearmed_show_overscan,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_dithering",
                                        R.string.setting_pcsx_rearmed_dithering,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_frameskip",
                                        R.string.setting_pcsx_rearmed_frameskip,
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "pcsx_rearmed_drc",
                                        R.string.setting_pcsx_rearmed_drc,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_show_bios_bootlogo",
                                        R.string.setting_pcsx_rearmed_show_bios_bootlogo,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_neon_enhancement_no_main",
                                        R.string.setting_pcsx_rearmed_neon_enhancement_no_main,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_neon_enhancement_tex_adj_v2",
                                        R.string.setting_pcsx_rearmed_neon_enhancement_tex_adj_v2,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_neon_interlace_enable_v2",
                                        R.string.setting_pcsx_rearmed_neon_interlace_enable_v2,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_cd_readahead",
                                        R.string.setting_pcsx_rearmed_cd_readahead,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_cd_turbo",
                                        R.string.setting_pcsx_rearmed_cd_turbo,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_spu_interpolation",
                                        R.string.setting_pcsx_rearmed_spu_interpolation,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_spu_reverb",
                                        R.string.setting_pcsx_rearmed_spu_reverb,
                                    ),
                                    ExposedSetting(
                                        "pcsx_rearmed_vibration",
                                        R.string.setting_pcsx_rearmed_vibration,
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("pcsx_rearmed_drc", "disabled"),
                                ),
                            rumbleSupported = true,
                            supportsLibretroVFS = true,
                            skipDuplicateFrames = false,
                        ),
                        SystemCoreConfig(
                            CoreID.SWANSTATION,
                            alternativeBIOSFiles =
                                listOf(
                                    listOf(
                                        "scph5501.bin",
                                        "scph5500.bin",
                                        "scph5502.bin",
                                        "scph1001.bin",
                                        "scph7001.bin",
                                        "scph101.bin",
                                        "psxonpsp660.bin",
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to
                                        arrayListOf(
                                            ControllerConfigs.SWANSTATION_STANDARD,
                                            ControllerConfigs.SWANSTATION_DUALSHOCK,
                                        ),
                                    1 to
                                        arrayListOf(
                                            ControllerConfigs.SWANSTATION_STANDARD,
                                            ControllerConfigs.SWANSTATION_DUALSHOCK,
                                        ),
                                    2 to
                                        arrayListOf(
                                            ControllerConfigs.SWANSTATION_STANDARD,
                                            ControllerConfigs.SWANSTATION_DUALSHOCK,
                                        ),
                                    3 to
                                        arrayListOf(
                                            ControllerConfigs.SWANSTATION_STANDARD,
                                            ControllerConfigs.SWANSTATION_DUALSHOCK,
                                        ),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "swanstation_GPU_Renderer",
                                        R.string.setting_swanstation_gpu_renderer,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "OpenGL",
                                                R.string.value_swanstation_renderer_opengl,
                                            ),
                                            ExposedSetting.Value(
                                                "Software",
                                                R.string.value_swanstation_renderer_software,
                                            ),
                                            ExposedSetting.Value(
                                                "Auto",
                                                R.string.value_swanstation_renderer_auto,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "swanstation_GPU_ResolutionScale",
                                        R.string.setting_swanstation_gpu_resolution_scale,
                                        arrayListOf(
                                            ExposedSetting.Value("1", R.string.value_swanstation_res_1x),
                                            ExposedSetting.Value("2", R.string.value_swanstation_res_2x),
                                            ExposedSetting.Value("3", R.string.value_swanstation_res_3x),
                                            ExposedSetting.Value("4", R.string.value_swanstation_res_4x),
                                            ExposedSetting.Value("5", R.string.value_swanstation_res_5x),
                                            ExposedSetting.Value("6", R.string.value_swanstation_res_6x),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "swanstation_GPU_PGXPEnable",
                                        R.string.setting_swanstation_gpu_pgxp_enable,
                                        arrayListOf(
                                            ExposedSetting.Value("false", R.string.value_swanstation_disabled),
                                            ExposedSetting.Value("true", R.string.value_swanstation_enabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "swanstation_GPU_TextureFilter",
                                        R.string.setting_swanstation_gpu_texture_filter,
                                        arrayListOf(
                                            ExposedSetting.Value("Nearest", R.string.value_swanstation_tex_nearest),
                                            ExposedSetting.Value("Bilinear", R.string.value_swanstation_tex_bilinear),
                                            ExposedSetting.Value(
                                                "BilinearBinAlpha",
                                                R.string.value_swanstation_tex_bilinear_bin_alpha,
                                            ),
                                            ExposedSetting.Value("JINC2", R.string.value_swanstation_tex_jinc2),
                                            ExposedSetting.Value("xBR", R.string.value_swanstation_tex_xbr),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "swanstation_GPU_WidescreenHack",
                                        R.string.setting_swanstation_gpu_widescreen_hack,
                                        arrayListOf(
                                            ExposedSetting.Value("false", R.string.value_swanstation_disabled),
                                            ExposedSetting.Value("true", R.string.value_swanstation_enabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "swanstation_Display_AspectRatio",
                                        R.string.setting_swanstation_display_aspect_ratio,
                                        arrayListOf(
                                            ExposedSetting.Value("4:3", R.string.value_swanstation_aspect_4_3),
                                            ExposedSetting.Value("16:9", R.string.value_swanstation_aspect_16_9),
                                            ExposedSetting.Value("Auto", R.string.value_swanstation_aspect_auto),
                                            ExposedSetting.Value("Native", R.string.value_swanstation_aspect_native),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "swanstation_Controller1_ForceAnalog",
                                        R.string.setting_swanstation_controller1_force_analog,
                                        arrayListOf(
                                            ExposedSetting.Value("false", R.string.value_swanstation_disabled),
                                            ExposedSetting.Value("true", R.string.value_swanstation_enabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "swanstation_Controller1_AnalogDPadInDigitalMode",
                                        R.string.setting_swanstation_controller1_analog_dpad_in_digital_mode,
                                        arrayListOf(
                                            ExposedSetting.Value("false", R.string.value_swanstation_disabled),
                                            ExposedSetting.Value("true", R.string.value_swanstation_enabled),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "swanstation_BIOS_PatchFastBoot",
                                        R.string.setting_swanstation_bios_fastboot,
                                        arrayListOf(
                                            ExposedSetting.Value("false", R.string.value_swanstation_disabled),
                                            ExposedSetting.Value("true", R.string.value_swanstation_enabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "swanstation_GPU_UseSoftwareRendererForReadbacks",
                                        R.string.setting_swanstation_gpu_software_readbacks,
                                        arrayListOf(
                                            ExposedSetting.Value("false", R.string.value_swanstation_disabled),
                                            ExposedSetting.Value("true", R.string.value_swanstation_enabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "swanstation_GPU_MSAA",
                                        R.string.setting_swanstation_gpu_msaa,
                                        arrayListOf(
                                            ExposedSetting.Value("1", R.string.value_swanstation_msaa_1),
                                            ExposedSetting.Value("2", R.string.value_swanstation_msaa_2),
                                            ExposedSetting.Value("4", R.string.value_swanstation_msaa_4),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "swanstation_GPU_TrueColor",
                                        R.string.setting_swanstation_gpu_true_color,
                                        arrayListOf(
                                            ExposedSetting.Value("false", R.string.value_swanstation_disabled),
                                            ExposedSetting.Value("true", R.string.value_swanstation_enabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "swanstation_GPU_ScaledDithering",
                                        R.string.setting_swanstation_gpu_scaled_dithering,
                                        arrayListOf(
                                            ExposedSetting.Value("true", R.string.value_swanstation_enabled),
                                            ExposedSetting.Value("false", R.string.value_swanstation_disabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "swanstation_CPU_Overclock",
                                        R.string.setting_swanstation_cpu_overclock,
                                    ),
                                    ExposedSetting(
                                        "swanstation_CPU_ExecutionMode",
                                        R.string.setting_swanstation_cpu_execution_mode,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "Recompiler",
                                                R.string.value_swanstation_cpu_recompiler,
                                            ),
                                            ExposedSetting.Value(
                                                "CachedInterpreter",
                                                R.string.value_swanstation_cpu_cached,
                                            ),
                                            ExposedSetting.Value(
                                                "Interpreter",
                                                R.string.value_swanstation_cpu_interpreter,
                                            ),
                                        ),
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("swanstation_GPU_Renderer", "OpenGL"),
                                    CoreVariable("swanstation_GPU_TrueColor", "true"),
                                    CoreVariable("swanstation_GPU_ScaledDithering", "false"),
                                    CoreVariable("swanstation_CPU_ExecutionMode", "Recompiler"),
                                    CoreVariable("swanstation_CPU_FastmemMode", "LUT"),
                                    CoreVariable("swanstation_CPU_FastmemRewrite", "false"),
                                    CoreVariable("swanstation_GPU_ShaderPrecompile", "Lazy"),
                                    CoreVariable("swanstation_MemoryCards_Card1Type", "Libretro"),
                                    CoreVariable("swanstation_MemoryCards_Card2Type", "None"),
                                    CoreVariable("swanstation_Controller_EnableRumble", "true"),
                                    CoreVariable("swanstation_Display_CropMode", "Borders"),
                                ),
                            rumbleSupported = true,
                            supportsLibretroVFS = false,
                            rewindSupported = false,
                            skipDuplicateFrames = false,
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("iso", "pbp", "chd", "cue", "m3u"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    hasMultiDiskSupport = true,
                ),
                GameSystem(
                    SystemID.PSP,
                    "Sony - PlayStation Portable",
                    R.string.game_system_title_psp,
                    R.string.game_system_abbr_psp,
                    listOf(
                        SystemCoreConfig(
                            CoreID.PPSSPP,
                            defaultSettings =
                                listOf(
                                    CoreVariable("ppsspp_frame_duplication", "enabled"),
                                    CoreVariable("ppsspp_cheats", "enabled"),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "ppsspp_cheats",
                                        R.string.setting_ppsspp_cheats,
                                    ),
                                    ExposedSetting(
                                        "ppsspp_auto_frameskip",
                                        R.string.setting_ppsspp_auto_frameskip,
                                    ),
                                    ExposedSetting(
                                        "ppsspp_frameskip",
                                        R.string.setting_mgba_frameskip,
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "ppsspp_cpu_core",
                                        R.string.setting_ppsspp_cpu_core,
                                        arrayListOf(
                                            ExposedSetting.Value("JIT", R.string.value_ppsspp_cpu_core_jit),
                                            ExposedSetting.Value(
                                                "IR JIT",
                                                R.string.value_ppsspp_cpu_core_irjit,
                                            ),
                                            ExposedSetting.Value(
                                                "Interpreter",
                                                R.string.value_ppsspp_cpu_core_interpreter,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "ppsspp_internal_resolution",
                                        R.string.setting_ppsspp_internal_resolution,
                                    ),
                                    ExposedSetting(
                                        "ppsspp_texture_scaling_level",
                                        R.string.setting_ppsspp_texture_scaling_level,
                                    ),
                                    ExposedSetting(
                                        "ppsspp_fast_memory",
                                        R.string.setting_ppsspp_fast_memory,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.PSP),
                                ),
                            supportsLibretroVFS = true,
                            rewindSupported = false,
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("iso", "cso", "pbp", "chd"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                ),
                GameSystem(
                    SystemID.FBNEO,
                    "FBNeo - Arcade Games",
                    R.string.game_system_title_arcade_fbneo,
                    R.string.game_system_abbr_arcade_fbneo,
                    listOf(
                        SystemCoreConfig(
                            CoreID.FBNEO,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "fbneo-frameskip",
                                        R.string.setting_fbneo_frameskip,
                                    ),
                                    ExposedSetting(
                                        "fbneo-cpu-speed-adjust",
                                        R.string.setting_fbneo_cpu_speed_adjust,
                                    ),
                                    ExposedSetting(
                                        "fbneo-neogeo-mode",
                                        R.string.setting_fbneo_neogeo_mode,
                                    ),
                                ),
                            controllerConfigs =
                                multiPortConfigs(
                                    ControllerConfigs.FB_NEO_4,
                                    ControllerConfigs.FB_NEO_6,
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.MAME2003PLUS,
                    "MAME 2003-Plus",
                    R.string.game_system_title_arcade_mame2003_plus,
                    R.string.game_system_abbr_arcade_mame2003_plus,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MAME2003PLUS,
                            statesSupported = false,
                            saveStateSupportMode = SaveStateSupportMode.RUNTIME_PROBED,
                            autoSaveSupported = false,
                            rewindSupported = true,
                            controllerConfigs =
                                multiPortConfigs(
                                    ControllerConfigs.MAME_2003_4,
                                    ControllerConfigs.MAME_2003_6,
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("zip"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = true,
                            scanByPathAndSupportedExtensions = false,
                        ),
                ),
                GameSystem(
                    SystemID.NDS,
                    "Nintendo - Nintendo DS",
                    R.string.game_system_title_nds,
                    R.string.game_system_abbr_nds,
                    listOf(
                        SystemCoreConfig(
                            CoreID.DESMUME,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "desmume_screens_layout",
                                        R.string.setting_desmume_screens_layout,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "top/bottom",
                                                R.string.value_desmume_screens_layout_topbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "left/right",
                                                R.string.value_desmume_screens_layout_leftright,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "desmume_frameskip",
                                        R.string.setting_desmume_frameskip,
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("desmume_pointer_type", "touch"),
                                    CoreVariable("desmume_frameskip", "1"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.DESMUME),
                                ),
                            skipDuplicateFrames = false,
                            rewindSupported = false,
                        ),
                        SystemCoreConfig(
                            CoreID.MELONDS,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "melonds_screen_layout1",
                                        R.string.setting_melonds_screen_layout,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "top-bottom",
                                                R.string.value_melonds_screen_layout_topbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "left-right",
                                                R.string.value_melonds_screen_layout_leftright,
                                            ),
                                            ExposedSetting.Value(
                                                "hybrid-top",
                                                R.string.value_melonds_screen_layout_hybridtop,
                                            ),
                                            ExposedSetting.Value(
                                                "hybrid-bottom",
                                                R.string.value_melonds_screen_layout_hybridbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "flipped-hybrid-top",
                                                R.string.value_melonds_screen_layout_flippedhybridtop,
                                            ),
                                            ExposedSetting.Value(
                                                "flipped-hybrid-bottom",
                                                R.string.value_melonds_screen_layout_flippedhybridbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "top",
                                                R.string.value_melonds_screen_layout_top,
                                            ),
                                            ExposedSetting.Value(
                                                "bottom",
                                                R.string.value_melonds_screen_layout_bottom,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "melonds_mic_input",
                                        R.string.setting_melonds_mic_input,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "microphone",
                                                R.string.value_melonds_mic_input_microphone,
                                            ),
                                            ExposedSetting.Value(
                                                "blow",
                                                R.string.value_melonds_mic_input_blow,
                                            ),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "melonds_threaded_renderer",
                                        R.string.setting_melonds_threaded_renderer,
                                    ),
                                    ExposedSetting(
                                        "melonds_jit_enable",
                                        R.string.setting_melonds_jit_enable,
                                    ),
                                    ExposedSetting(
                                        "melonds_firmware_language",
                                        R.string.setting_melonds_firmware_language,
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("melonds_number_of_screen_layouts", "1"),
                                    CoreVariable("melonds_touch_mode", "Touch"),
                                    CoreVariable("melonds_threaded_renderer", "enabled"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.MELONDS),
                                ),
                            statesVersion = 2,
                            supportsMicrophone = true,
                            rewindSupported = false,
                        ),
                    ),
                    uniqueExtensions = listOf("nds"),
                    hasTouchScreen = true,
                ),
                GameSystem(
                    SystemID.ATARI7800,
                    "Atari - 7800",
                    R.string.game_system_title_atari7800,
                    R.string.game_system_abbr_atari7800,
                    listOf(
                        SystemCoreConfig(
                            CoreID.PROSYSTEM,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.ATARI7800),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("a78"),
                    supportedExtensions = listOf("bin"),
                ),
                GameSystem(
                    SystemID.LYNX,
                    "Atari - Lynx",
                    R.string.game_system_title_lynx,
                    R.string.game_system_abbr_lynx,
                    listOf(
                        SystemCoreConfig(
                            CoreID.HANDY,
                            requiredBIOSFiles =
                                listOf(
                                    "lynxboot.img",
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.LYNX),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "handy_rot",
                                        R.string.setting_handy_rot,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "None",
                                                R.string.value_handy_rot_none,
                                            ),
                                            ExposedSetting.Value(
                                                "90",
                                                R.string.value_handy_rot_90,
                                            ),
                                            ExposedSetting.Value(
                                                "270",
                                                R.string.value_handy_rot_270,
                                            ),
                                        ),
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("handy_rot", "None"),
                                    CoreVariable("handy_refresh_rate", "60"),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("lnx"),
                ),
                GameSystem(
                    SystemID.PC_ENGINE,
                    "NEC - PC Engine - TurboGrafx 16",
                    R.string.game_system_title_pce,
                    R.string.game_system_abbr_pce,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_PCE_FAST,
                            controllerConfigs = multiPortConfigs(ControllerConfigs.PCE),
                        ),
                    ),
                    uniqueExtensions = listOf("pce"),
                    supportedExtensions = listOf("bin"),
                ),
                GameSystem(
                    SystemID.PC_ENGINE_CD,
                    "NEC - PC Engine CD - TurboGrafx-CD",
                    R.string.game_system_title_pcecd,
                    R.string.game_system_abbr_pcecd,
                    listOf(
                        SystemCoreConfig(
                            coreID = CoreID.MEDNAFEN_PCE_FAST,
                            requiredBIOSFiles = listOf("syscard3.pce"),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "pce_fast_cdspeed",
                                        R.string.setting_pce_fast_cdspeed,
                                        arrayListOf(
                                            ExposedSetting.Value("1", R.string.value_pce_fast_cdspeed_1x),
                                            ExposedSetting.Value("2", R.string.value_pce_fast_cdspeed_2x),
                                            ExposedSetting.Value("4", R.string.value_pce_fast_cdspeed_4x),
                                            ExposedSetting.Value("8", R.string.value_pce_fast_cdspeed_8x),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "pce_fast_palette",
                                        R.string.setting_pce_fast_palette,
                                        arrayListOf(
                                            ExposedSetting.Value("RGB", R.string.value_pce_fast_palette_rgb),
                                            ExposedSetting.Value("Composite", R.string.value_pce_fast_palette_composite),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "pce_fast_nospritelimit",
                                        R.string.setting_pce_fast_nospritelimit,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_pce_fast_disabled),
                                            ExposedSetting.Value("enabled", R.string.value_pce_fast_enabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "pce_fast_default_joypad_type_p1",
                                        R.string.setting_pce_fast_joypad_type,
                                        arrayListOf(
                                            ExposedSetting.Value("2 Buttons", R.string.value_pce_fast_joypad_2btn),
                                            ExposedSetting.Value("6 Buttons", R.string.value_pce_fast_joypad_6btn),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "pce_fast_cdbios",
                                        R.string.setting_pce_fast_cdbios,
                                        arrayListOf(
                                            ExposedSetting.Value("System Card 3", R.string.value_pce_fast_cdbios_3),
                                            ExposedSetting.Value("System Card 3 US", R.string.value_pce_fast_cdbios_3_us),
                                            ExposedSetting.Value("System Card 2", R.string.value_pce_fast_cdbios_2),
                                            ExposedSetting.Value("System Card 2 US", R.string.value_pce_fast_cdbios_2_us),
                                            ExposedSetting.Value("System Card 1", R.string.value_pce_fast_cdbios_1),
                                            ExposedSetting.Value("Games Express", R.string.value_pce_fast_cdbios_ge),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "pce_fast_cdimagecache",
                                        R.string.setting_pce_fast_cdimagecache,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_pce_fast_disabled),
                                            ExposedSetting.Value("enabled", R.string.value_pce_fast_enabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "pce_fast_adpcmlp",
                                        R.string.setting_pce_fast_adpcmlp,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_pce_fast_disabled),
                                            ExposedSetting.Value("enabled", R.string.value_pce_fast_enabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "pce_fast_cdignoreerrors",
                                        R.string.setting_pce_fast_cdignoreerrors,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_pce_fast_disabled),
                                            ExposedSetting.Value("enabled", R.string.value_pce_fast_enabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "pce_fast_ocmultiplier",
                                        R.string.setting_pce_fast_ocmultiplier,
                                        arrayListOf(
                                            ExposedSetting.Value("1", R.string.value_pce_fast_oc_1x),
                                            ExposedSetting.Value("2", R.string.value_pce_fast_oc_2x),
                                            ExposedSetting.Value("3", R.string.value_pce_fast_oc_3x),
                                            ExposedSetting.Value("4", R.string.value_pce_fast_oc_4x),
                                            ExposedSetting.Value("6", R.string.value_pce_fast_oc_6x),
                                            ExposedSetting.Value("8", R.string.value_pce_fast_oc_8x),
                                        ),
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("pce_fast_cdbios", "System Card 3"),
                                    CoreVariable("pce_fast_cdspeed", "1"),
                                    CoreVariable("pce_fast_palette", "RGB"),
                                ),
                            controllerConfigs = multiPortConfigs(ControllerConfigs.PCE),
                            statesSupported = true,
                            supportsLibretroVFS = false,
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("chd", "cue", "ccd", "m3u"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    hasMultiDiskSupport = true,
                ),
                GameSystem(
                    SystemID.NGP,
                    "SNK - Neo Geo Pocket",
                    R.string.game_system_title_ngp,
                    R.string.game_system_abbr_ngp,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_NGP,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.NGP),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("ngp"),
                    supportedExtensions = listOf("ngp", "npc"),
                ),
                GameSystem(
                    SystemID.NGC,
                    "SNK - Neo Geo Pocket Color",
                    R.string.game_system_title_ngc,
                    R.string.game_system_abbr_ngc,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_NGP,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.NGP),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("ngc", "npc"),
                ),
                GameSystem(
                    SystemID.WS,
                    "Bandai - WonderSwan",
                    R.string.game_system_title_ws,
                    R.string.game_system_abbr_ws,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_WSWAN,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.WS_LANDSCAPE, ControllerConfigs.WS_PORTRAIT),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "wswan_rotate_display",
                                        R.string.setting_wswan_rotate_display,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "landscape",
                                                R.string.value_wswan_rotate_display_landscape,
                                            ),
                                            ExposedSetting.Value(
                                                "portrait",
                                                R.string.value_wswan_rotate_display_portrait,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "wswan_mono_palette",
                                        R.string.setting_wswan_mono_palette,
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("wswan_rotate_display", "landscape"),
                                    CoreVariable("wswan_mono_palette", "wonderswan"),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("ws"),
                ),
                GameSystem(
                    SystemID.WSC,
                    "Bandai - WonderSwan Color",
                    R.string.game_system_title_wsc,
                    R.string.game_system_abbr_wsc,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_WSWAN,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.WS_LANDSCAPE, ControllerConfigs.WS_PORTRAIT),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "wswan_rotate_display",
                                        R.string.setting_wswan_rotate_display,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "landscape",
                                                R.string.value_wswan_rotate_display_landscape,
                                            ),
                                            ExposedSetting.Value(
                                                "portrait",
                                                R.string.value_wswan_rotate_display_portrait,
                                            ),
                                        ),
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("wswan_rotate_display", "landscape"),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("wsc"),
                ),
                GameSystem(
                    SystemID.DOS,
                    "DOS",
                    R.string.game_system_title_dos,
                    R.string.game_system_abbr_dos,
                    listOf(
                        SystemCoreConfig(
                            CoreID.DOSBOX_PURE,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.DOS_AUTO),
                                ),
                            statesSupported = false,
                        ),
                    ),
                    uniqueExtensions = listOf("dosz"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                ),
                GameSystem(
                    SystemID.NINTENDO_3DS,
                    "Nintendo - Nintendo 3DS",
                    R.string.game_system_title_3ds,
                    R.string.game_system_abbr_3ds,
                    listOf(
                        SystemCoreConfig(
                            CoreID.AZAHAR,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.NINTENDO_3DS),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("citra_graphics_api", "OpenGL"),
                                    CoreVariable("citra_shaders_accurate_mul", "disabled"),
                                    CoreVariable("citra_enable_touch_touchscreen", "enabled"),
                                    CoreVariable("citra_enable_mouse_touchscreen", "disabled"),
                                    CoreVariable("citra_use_disk_shader_cache", "enabled"),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "citra_graphics_api",
                                        R.string.setting_swanstation_gpu_renderer,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "OpenGL",
                                                R.string.value_swanstation_renderer_opengl,
                                            ),
                                            ExposedSetting.Value(
                                                "Software",
                                                R.string.value_swanstation_renderer_software,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "citra_layout_option",
                                        R.string.setting_citra_layout_option,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "default",
                                                R.string.value_citra_layout_option_topbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "side_by_side",
                                                R.string.value_citra_layout_option_sidebyside,
                                            ),
                                            ExposedSetting.Value(
                                                "large_screen",
                                                R.string.value_citra_layout_option_largesmall,
                                            ),
                                            ExposedSetting.Value(
                                                "single_screen",
                                                R.string.value_citra_layout_option_single,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "citra_resolution_factor",
                                        R.string.setting_citra_resolution_factor,
                                    ),
                                    ExposedSetting(
                                        "citra_is_new_3ds",
                                        R.string.setting_azahar_is_new_3ds,
                                        arrayListOf(
                                            ExposedSetting.Value("New 3DS", R.string.value_azahar_model_new),
                                            ExposedSetting.Value("Old 3DS", R.string.value_azahar_model_old),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "citra_region_value",
                                        R.string.setting_citra_region_value,
                                    ),
                                    ExposedSetting(
                                        "citra_language_value",
                                        R.string.setting_citra_language,
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "citra_shaders_accurate_mul",
                                        R.string.setting_citra_use_acc_mul,
                                    ),
                                    ExposedSetting(
                                        "citra_texture_filter",
                                        R.string.setting_azahar_texture_filter,
                                    ),
                                    ExposedSetting(
                                        "citra_use_disk_shader_cache",
                                        R.string.setting_azahar_shader_cache,
                                    ),
                                    ExposedSetting(
                                        "citra_audio_emulation",
                                        R.string.setting_azahar_audio_emulation,
                                        arrayListOf(
                                            ExposedSetting.Value("hle", R.string.value_azahar_audio_hle),
                                            ExposedSetting.Value("lle", R.string.value_azahar_audio_lle),
                                            ExposedSetting.Value("lle_multithread", R.string.value_azahar_audio_lle_mt),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "citra_cpu_clock_percentage",
                                        R.string.setting_azahar_cpu_clock,
                                    ),
                                ),
                            statesSupported = true,
                            backgroundAutoSaveSupported = false,
                            rewindSupported = false,
                            supportsLibretroVFS = true,
                            supportsMicrophone = true,
                            supportedOnlyArchitectures = setOf("arm64-v8a"),
                        ),
                        SystemCoreConfig(
                            CoreID.CITRA,
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.NINTENDO_3DS),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("citra_use_acc_mul", "disabled"),
                                    CoreVariable("citra_touch_touchscreen", "enabled"),
                                    CoreVariable("citra_mouse_touchscreen", "disabled"),
                                    CoreVariable("citra_render_touchscreen", "disabled"),
                                    CoreVariable("citra_use_hw_shader_cache", "disabled"),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "citra_layout_option",
                                        R.string.setting_citra_layout_option,
                                        arrayListOf(
                                            ExposedSetting.Value(
                                                "Default Top-Bottom Screen",
                                                R.string.value_citra_layout_option_topbottom,
                                            ),
                                            ExposedSetting.Value(
                                                "Side by Side",
                                                R.string.value_citra_layout_option_sidebyside,
                                            ),
                                            ExposedSetting.Value(
                                                "Large Screen, Small Screen",
                                                R.string.value_citra_layout_option_largesmall,
                                            ),
                                            ExposedSetting.Value(
                                                "Single Screen Only",
                                                R.string.value_citra_layout_option_single,
                                            ),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "citra_resolution_factor",
                                        R.string.setting_citra_resolution_factor,
                                    ),
                                    ExposedSetting(
                                        "citra_region_value",
                                        R.string.setting_citra_region_value,
                                    ),
                                    ExposedSetting(
                                        "citra_language",
                                        R.string.setting_citra_language,
                                    ),
                                    ExposedSetting(
                                        "citra_use_acc_mul",
                                        R.string.setting_citra_use_acc_mul,
                                    ),
                                    ExposedSetting(
                                        "citra_use_acc_geo_shaders",
                                        R.string.setting_citra_use_acc_geo_shaders,
                                    ),
                                ),
                            statesSupported = false,
                            supportsLibretroVFS = true,
                            supportedOnlyArchitectures = setOf("arm64-v8a"),
                        ),
                    ),
                    uniqueExtensions = listOf("3ds", "cci", "cxi", "zcci", "zcxi", "bcci", "bcxi", "3dsx", "z3dsx"),
                    supportedExtensions =
                        listOf(
                            "3ds",
                            "cci",
                            "cxi",
                            "zcci",
                            "zcxi",
                            "bcci",
                            "bcxi",
                            "3dsx",
                            "z3dsx",
                            "app",
                            "axf",
                            "elf",
                        ),
                    hasTouchScreen = true,
                ),
                GameSystem(
                    SystemID.SEGA_32X,
                    "Sega - 32X",
                    R.string.game_system_title_32x,
                    R.string.game_system_abbr_32x,
                    listOf(
                        SystemCoreConfig(
                            CoreID.PICODRIVE,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "picodrive_input1",
                                        R.string.setting_picodrive_input1,
                                        arrayListOf(
                                            ExposedSetting.Value("3 button pad", R.string.value_picodrive_input1_3btn),
                                            ExposedSetting.Value("6 button pad", R.string.value_picodrive_input1_6btn),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "picodrive_frameskip",
                                        R.string.setting_picodrive_frameskip,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_picodrive_frameskip_disabled),
                                            ExposedSetting.Value("auto", R.string.value_picodrive_frameskip_auto),
                                            ExposedSetting.Value("manual", R.string.value_picodrive_frameskip_manual),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "picodrive_sprlim",
                                        R.string.setting_picodrive_sprlim,
                                    ),
                                    ExposedSetting(
                                        "picodrive_overclk68k",
                                        R.string.setting_picodrive_overclk68k,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_picodrive_overclk_disabled),
                                            ExposedSetting.Value("+25%", R.string.value_picodrive_overclk_25),
                                            ExposedSetting.Value("+50%", R.string.value_picodrive_overclk_50),
                                            ExposedSetting.Value("+100%", R.string.value_picodrive_overclk_100),
                                        ),
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_3,
                                            ControllerConfigs.GENESIS_6,
                                        ),
                                    1 to
                                        arrayListOf(
                                            ControllerConfigs.GENESIS_3,
                                            ControllerConfigs.GENESIS_6,
                                        ),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("32x"),
                    supportedExtensions = listOf("32x", "bin", "md"),
                ),
                GameSystem(
                    SystemID.SG1000,
                    "Sega - SG-1000",
                    R.string.game_system_title_sg1000,
                    R.string.game_system_abbr_sg1000,
                    listOf(
                        SystemCoreConfig(
                            CoreID.GEARSYSTEM,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "gearsystem_overscan",
                                        R.string.setting_gearsystem_overscan,
                                        arrayListOf(
                                            ExposedSetting.Value("Disabled", R.string.value_gearsystem_overscan_disabled),
                                            ExposedSetting.Value("Top+Bottom", R.string.value_gearsystem_overscan_topbottom),
                                            ExposedSetting.Value("Full (284 width)", R.string.value_gearsystem_overscan_full284),
                                            ExposedSetting.Value("Full (320 width)", R.string.value_gearsystem_overscan_full320),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "gearsystem_no_sprite_limit",
                                        R.string.setting_gearsystem_no_sprite_limit,
                                        arrayListOf(
                                            ExposedSetting.Value("Disabled", R.string.value_gearsystem_disabled),
                                            ExposedSetting.Value("Enabled", R.string.value_gearsystem_enabled),
                                        ),
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.SMS),
                                    1 to arrayListOf(ControllerConfigs.SMS),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("sg"),
                    supportedExtensions = listOf("sg", "bin", "rom"),
                ),
                GameSystem(
                    SystemID.SUPERGRAFX,
                    "NEC - PC Engine SuperGrafx",
                    R.string.game_system_title_sgx,
                    R.string.game_system_abbr_sgx,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_SUPERGRAFX,
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "sgx_nospritelimit",
                                        R.string.setting_sgx_nospritelimit,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.PCE),
                                    1 to arrayListOf(ControllerConfigs.PCE),
                                    2 to arrayListOf(ControllerConfigs.PCE),
                                    3 to arrayListOf(ControllerConfigs.PCE),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("sgx"),
                    supportedExtensions = listOf("sgx", "pce"),
                ),
                GameSystem(
                    SystemID.VB,
                    "Nintendo - Virtual Boy",
                    R.string.game_system_title_vb,
                    R.string.game_system_abbr_vb,
                    listOf(
                        SystemCoreConfig(
                            CoreID.MEDNAFEN_VB,
                            defaultSettings =
                                listOf(
                                    CoreVariable("vb_right_analog_to_digital", "enabled"),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "vb_color_mode",
                                        R.string.setting_vb_color_mode,
                                        arrayListOf(
                                            ExposedSetting.Value("black & red", R.string.value_vb_color_black_red),
                                            ExposedSetting.Value("black & white", R.string.value_vb_color_black_white),
                                            ExposedSetting.Value("black & blue", R.string.value_vb_color_black_blue),
                                            ExposedSetting.Value("black & cyan", R.string.value_vb_color_black_cyan),
                                            ExposedSetting.Value("black & green", R.string.value_vb_color_black_green),
                                            ExposedSetting.Value("black & yellow", R.string.value_vb_color_black_yellow),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "vb_3dmode",
                                        R.string.setting_vb_3dmode,
                                        arrayListOf(
                                            ExposedSetting.Value("anaglyph", R.string.value_vb_3dmode_anaglyph),
                                            ExposedSetting.Value("side-by-side", R.string.value_vb_3dmode_sidebyside),
                                            ExposedSetting.Value("cyberscope", R.string.value_vb_3dmode_cyberscope),
                                            ExposedSetting.Value("vli", R.string.value_vb_3dmode_vli),
                                            ExposedSetting.Value("hli", R.string.value_vb_3dmode_hli),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "vb_anaglyph_preset",
                                        R.string.setting_vb_anaglyph_preset,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_vb_anaglyph_disabled),
                                            ExposedSetting.Value("red & blue", R.string.value_vb_anaglyph_red_blue),
                                            ExposedSetting.Value("red & cyan", R.string.value_vb_anaglyph_red_cyan),
                                            ExposedSetting.Value("green & magenta", R.string.value_vb_anaglyph_green_magenta),
                                            ExposedSetting.Value("yellow & blue", R.string.value_vb_anaglyph_yellow_blue),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "vb_right_analog_to_digital",
                                        R.string.setting_vb_right_analog_to_digital,
                                        arrayListOf(
                                            ExposedSetting.Value("enabled", R.string.value_vb_right_analog_enabled),
                                            ExposedSetting.Value("disabled", R.string.value_vb_right_analog_disabled),
                                            ExposedSetting.Value("invert x", R.string.value_vb_right_analog_invert_x),
                                            ExposedSetting.Value("invert y", R.string.value_vb_right_analog_invert_y),
                                            ExposedSetting.Value("invert both", R.string.value_vb_right_analog_invert_both),
                                        ),
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.VB),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("vb", "vboy"),
                    supportedExtensions = listOf("vb", "vboy", "bin"),
                ),
                GameSystem(
                    SystemID.POKEMINI,
                    "Nintendo - Pokemon Mini",
                    R.string.game_system_title_pokemini,
                    R.string.game_system_abbr_pokemini,
                    listOf(
                        SystemCoreConfig(
                            CoreID.POKEMINI,
                            rumbleSupported = true,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "pokemini_palette",
                                        R.string.setting_pokemini_palette,
                                        arrayListOf(
                                            ExposedSetting.Value("Default", R.string.value_pokemini_palette_default),
                                            ExposedSetting.Value("Old", R.string.value_pokemini_palette_old),
                                            ExposedSetting.Value("Monochrome", R.string.value_pokemini_palette_monochrome),
                                            ExposedSetting.Value("Green", R.string.value_pokemini_palette_green),
                                            ExposedSetting.Value("Red", R.string.value_pokemini_palette_red),
                                            ExposedSetting.Value("Blue LCD", R.string.value_pokemini_palette_blue_lcd),
                                            ExposedSetting.Value("LEDBacklight", R.string.value_pokemini_palette_led_backlight),
                                            ExposedSetting.Value("Sepia", R.string.value_pokemini_palette_sepia),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "pokemini_lcdmode",
                                        R.string.setting_pokemini_lcdmode,
                                        arrayListOf(
                                            ExposedSetting.Value("analog", R.string.value_pokemini_lcdmode_analog),
                                            ExposedSetting.Value("3shades", R.string.value_pokemini_lcdmode_3shades),
                                            ExposedSetting.Value("2shades", R.string.value_pokemini_lcdmode_2shades),
                                        ),
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.POKEMINI),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("min"),
                ),
                GameSystem(
                    SystemID.VECTREX,
                    "GCE - Vectrex",
                    R.string.game_system_title_vecx,
                    R.string.game_system_abbr_vecx,
                    listOf(
                        SystemCoreConfig(
                            CoreID.VECX,
                            defaultSettings =
                                listOf(
                                    CoreVariable("vecx_use_hw", "Hardware"),
                                    CoreVariable("vecx_res_multi", "2"),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "vecx_use_hw",
                                        R.string.setting_vecx_use_hw,
                                        arrayListOf(
                                            ExposedSetting.Value("Software", R.string.value_vecx_use_hw_software),
                                            ExposedSetting.Value("Hardware", R.string.value_vecx_use_hw_hardware),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "vecx_res_multi",
                                        R.string.setting_vecx_res_multi,
                                        arrayListOf(
                                            ExposedSetting.Value("1", R.string.value_vecx_res_multi_1),
                                            ExposedSetting.Value("2", R.string.value_vecx_res_multi_2),
                                            ExposedSetting.Value("3", R.string.value_vecx_res_multi_3),
                                            ExposedSetting.Value("4", R.string.value_vecx_res_multi_4),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "vecx_res_hw",
                                        R.string.setting_vecx_res_hw,
                                    ),
                                    ExposedSetting(
                                        "vecx_bloom_width",
                                        R.string.setting_vecx_bloom_width,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.VECTREX),
                                    1 to arrayListOf(ControllerConfigs.VECTREX),
                                ),
                        ),
                    ),
                    uniqueExtensions = listOf("vec"),
                    supportedExtensions = listOf("vec", "bin"),
                ),
                GameSystem(
                    SystemID.DREAMCAST,
                    "Sega - Dreamcast",
                    R.string.game_system_title_dreamcast,
                    R.string.game_system_abbr_dreamcast,
                    listOf(
                        SystemCoreConfig(
                            coreID = CoreID.FLYCAST,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "reicast_internal_resolution",
                                        R.string.setting_flycast_internal_resolution,
                                    ),
                                    ExposedSetting(
                                        "reicast_widescreen_hack",
                                        R.string.setting_flycast_widescreen_hack,
                                    ),
                                    ExposedSetting(
                                        "reicast_alpha_sorting",
                                        R.string.setting_flycast_alpha_sorting,
                                    ),
                                    ExposedSetting(
                                        "reicast_cable_type",
                                        R.string.setting_flycast_cable_type,
                                    ),
                                    ExposedSetting(
                                        "reicast_threaded_rendering",
                                        R.string.setting_flycast_threaded_rendering,
                                    ),
                                    ExposedSetting(
                                        "reicast_auto_skip_frame",
                                        R.string.setting_flycast_auto_skip_frame,
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("reicast_vblank_pacing", "enabled"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.DREAMCAST),
                                    1 to arrayListOf(ControllerConfigs.DREAMCAST),
                                    2 to arrayListOf(ControllerConfigs.DREAMCAST),
                                    3 to arrayListOf(ControllerConfigs.DREAMCAST),
                                ),
                            statesSupported = true,
                            rumbleSupported = true,
                            rewindSupported = false,
                        ),
                    ),
                    uniqueExtensions = listOf("cdi", "gdi"),
                    supportedExtensions = listOf("chd", "cdi", "gdi", "cue", "m3u"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    hasMultiDiskSupport = true,
                ),
                GameSystem(
                    SystemID.SATURN,
                    "Sega - Saturn",
                    R.string.game_system_title_saturn,
                    R.string.game_system_abbr_saturn,
                    listOf(
                        SystemCoreConfig(
                            coreID = CoreID.YABASANSHIRO,
                            alternativeBIOSFiles =
                                listOf(
                                    listOf("saturn_bios.bin", "sega_101.bin", "mpr-17933.bin"),
                                ),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "yabasanshiro_resolution_mode",
                                        R.string.setting_yabasanshiro_resolution_mode,
                                    ),
                                    ExposedSetting(
                                        "yabasanshiro_frameskip",
                                        R.string.setting_yabasanshiro_frameskip,
                                    ),
                                    ExposedSetting(
                                        "yabasanshiro_polygon_mode",
                                        R.string.setting_yabasanshiro_polygon_mode,
                                    ),
                                    ExposedSetting(
                                        "yabasanshiro_addon_cart",
                                        R.string.setting_yabasanshiro_addon_cart,
                                    ),
                                    ExposedSetting(
                                        "yabasanshiro_force_hle_bios",
                                        R.string.setting_yabasanshiro_force_hle_bios,
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to
                                        arrayListOf(
                                            ControllerConfigs.SATURN_STANDARD,
                                            ControllerConfigs.SATURN_3D,
                                        ),
                                    1 to
                                        arrayListOf(
                                            ControllerConfigs.SATURN_STANDARD,
                                            ControllerConfigs.SATURN_3D,
                                        ),
                                ),
                            statesSupported = true,
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("chd", "cue", "iso", "m3u"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    hasMultiDiskSupport = true,
                ),
                GameSystem(
                    SystemID.COLECOVISION,
                    "Coleco - ColecoVision",
                    R.string.game_system_title_colecovision,
                    R.string.game_system_abbr_colecovision,
                    listOf(
                        SystemCoreConfig(
                            coreID = CoreID.GEARCOLECO,
                            requiredBIOSFiles = listOf("colecovision.rom"),
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "gearcoleco_overscan",
                                        R.string.setting_gearcoleco_overscan,
                                        arrayListOf(
                                            ExposedSetting.Value("Disabled", R.string.value_gearsystem_overscan_disabled),
                                            ExposedSetting.Value("Top+Bottom", R.string.value_gearsystem_overscan_topbottom),
                                            ExposedSetting.Value("Full (284 width)", R.string.value_gearsystem_overscan_full284),
                                            ExposedSetting.Value("Full (320 width)", R.string.value_gearsystem_overscan_full320),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "gearcoleco_aspect_ratio",
                                        R.string.setting_gearcoleco_aspect_ratio,
                                        arrayListOf(
                                            ExposedSetting.Value("1:1 PAR", R.string.value_gearcoleco_aspect_1_1),
                                            ExposedSetting.Value("4:3 DAR", R.string.value_gearcoleco_aspect_4_3),
                                            ExposedSetting.Value("16:9 DAR", R.string.value_gearcoleco_aspect_16_9),
                                            ExposedSetting.Value("16:10 DAR", R.string.value_gearcoleco_aspect_16_10),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "gearcoleco_no_sprite_limit",
                                        R.string.setting_gearcoleco_no_sprite_limit,
                                        arrayListOf(
                                            ExposedSetting.Value("Disabled", R.string.value_gearsystem_disabled),
                                            ExposedSetting.Value("Enabled", R.string.value_gearsystem_enabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "gearcoleco_up_down_allowed",
                                        R.string.setting_gearcoleco_up_down_allowed,
                                        arrayListOf(
                                            ExposedSetting.Value("Disabled", R.string.value_gearsystem_disabled),
                                            ExposedSetting.Value("Enabled", R.string.value_gearsystem_enabled),
                                        ),
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.COLECOVISION),
                                    1 to arrayListOf(ControllerConfigs.COLECOVISION),
                                ),
                            supportsLibretroVFS = true,
                        ),
                    ),
                    uniqueExtensions = listOf("col", "cv"),
                    supportedExtensions = listOf("col", "cv", "bin", "rom"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                ),
                GameSystem(
                    SystemID.ATARI5200,
                    "Atari - 5200",
                    R.string.game_system_title_atari5200,
                    R.string.game_system_abbr_atari5200,
                    listOf(
                        SystemCoreConfig(
                            coreID = CoreID.A5200,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "a5200_bios",
                                        R.string.setting_a5200_bios,
                                        arrayListOf(
                                            ExposedSetting.Value("internal", R.string.value_a5200_bios_internal),
                                            ExposedSetting.Value("official", R.string.value_a5200_bios_official),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "a5200_mix_frames",
                                        R.string.setting_a5200_mix_frames,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_a5200_disabled),
                                            ExposedSetting.Value("mix", R.string.value_a5200_mix_simple),
                                            ExposedSetting.Value("ghost_65", R.string.value_a5200_mix_ghost_65),
                                            ExposedSetting.Value("ghost_75", R.string.value_a5200_mix_ghost_75),
                                            ExposedSetting.Value("ghost_85", R.string.value_a5200_mix_ghost_85),
                                            ExposedSetting.Value("ghost_95", R.string.value_a5200_mix_ghost_95),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "a5200_pause_is_reset",
                                        R.string.setting_a5200_pause_is_reset,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_a5200_disabled),
                                            ExposedSetting.Value("enabled", R.string.value_a5200_enabled),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "a5200_input_hack",
                                        R.string.setting_a5200_input_hack,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_a5200_disabled),
                                            ExposedSetting.Value("dual_stick", R.string.value_a5200_hack_dual_stick),
                                            ExposedSetting.Value("swap_ports", R.string.value_a5200_hack_swap_ports),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "a5200_analog_response",
                                        R.string.setting_a5200_analog_response,
                                        arrayListOf(
                                            ExposedSetting.Value("linear", R.string.value_a5200_response_linear),
                                            ExposedSetting.Value("quadratic", R.string.value_a5200_response_quadratic),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "a5200_enable_new_pokey",
                                        R.string.setting_a5200_enable_new_pokey,
                                        arrayListOf(
                                            ExposedSetting.Value("enabled", R.string.value_a5200_enabled),
                                            ExposedSetting.Value("disabled", R.string.value_a5200_disabled),
                                        ),
                                    ),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to
                                        arrayListOf(
                                            ControllerConfigs.ATARI5200,
                                            ControllerConfigs.ATARI5200_ANALOG,
                                        ),
                                    1 to
                                        arrayListOf(
                                            ControllerConfigs.ATARI5200,
                                            ControllerConfigs.ATARI5200_ANALOG,
                                        ),
                                ),
                            supportsLibretroVFS = true,
                        ),
                    ),
                    uniqueExtensions = listOf("a52"),
                    supportedExtensions = listOf("a52", "bin"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                ),
                GameSystem(
                    SystemID.THREE_DO,
                    "The 3DO Company - 3DO",
                    R.string.game_system_title_3do,
                    R.string.game_system_abbr_3do,
                    listOf(
                        SystemCoreConfig(
                            coreID = CoreID.OPERA,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "opera_high_resolution",
                                        R.string.setting_opera_high_resolution,
                                    ),
                                    ExposedSetting(
                                        "opera_region",
                                        R.string.setting_opera_region,
                                        arrayListOf(
                                            ExposedSetting.Value("ntsc", R.string.value_opera_region_ntsc),
                                            ExposedSetting.Value("pal1", R.string.value_opera_region_pal1),
                                            ExposedSetting.Value("pal2", R.string.value_opera_region_pal2),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "opera_cd_speed",
                                        R.string.setting_opera_cd_speed,
                                        arrayListOf(
                                            ExposedSetting.Value("1x", R.string.value_opera_cd_1x),
                                            ExposedSetting.Value("2x", R.string.value_opera_cd_2x),
                                            ExposedSetting.Value("4x", R.string.value_opera_cd_4x),
                                            ExposedSetting.Value("8x", R.string.value_opera_cd_8x),
                                            ExposedSetting.Value("16x", R.string.value_opera_cd_16x),
                                            ExposedSetting.Value("24x", R.string.value_opera_cd_24x),
                                            ExposedSetting.Value("32x", R.string.value_opera_cd_32x),
                                            ExposedSetting.Value("unbounded", R.string.value_opera_cd_unbounded),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "opera_cpu_overclock",
                                        R.string.setting_opera_cpu_overclock,
                                        arrayListOf(
                                            ExposedSetting.Value("1.0x (12.50Mhz)", R.string.value_opera_cpu_1_0x),
                                            ExposedSetting.Value("1.2x (15.00Mhz)", R.string.value_opera_cpu_1_2x),
                                            ExposedSetting.Value("1.5x (18.75Mhz)", R.string.value_opera_cpu_1_5x),
                                            ExposedSetting.Value("1.8x (22.50Mhz)", R.string.value_opera_cpu_1_8x),
                                            ExposedSetting.Value("2.0x (25.00Mhz)", R.string.value_opera_cpu_2_0x),
                                            ExposedSetting.Value("3.0x (37.50Mhz)", R.string.value_opera_cpu_3_0x),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "opera_cel_speed",
                                        R.string.setting_opera_cel_speed,
                                        arrayListOf(
                                            ExposedSetting.Value("1x", R.string.value_opera_cel_1x),
                                            ExposedSetting.Value("1.5x", R.string.value_opera_cel_1_5x),
                                            ExposedSetting.Value("2x", R.string.value_opera_cel_2x),
                                            ExposedSetting.Value("3x", R.string.value_opera_cel_3x),
                                            ExposedSetting.Value("unlimited", R.string.value_opera_cel_unlimited),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "opera_madam_matrix_engine",
                                        R.string.setting_opera_madam_matrix_engine,
                                        arrayListOf(
                                            ExposedSetting.Value("hardware", R.string.value_opera_madam_hardware),
                                            ExposedSetting.Value("software", R.string.value_opera_madam_software),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "opera_swi_hle",
                                        R.string.setting_opera_swi_hle,
                                    ),
                                    ExposedSetting(
                                        "opera_dsp_threaded",
                                        R.string.setting_opera_dsp_threaded,
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("opera_nvram_storage", "per game"),
                                ),
                            controllerConfigs = multiPortConfigs(ControllerConfigs.THREE_DO),
                            statesSupported = true,
                            supportsLibretroVFS = true,
                        ),
                    ),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("chd", "iso", "cue", "bin"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                ),
                GameSystem(
                    SystemID.ATARI_JAGUAR,
                    "Atari - Jaguar",
                    R.string.game_system_title_atari_jaguar,
                    R.string.game_system_abbr_atari_jaguar,
                    listOf(
                        SystemCoreConfig(
                            coreID = CoreID.VIRTUAL_JAGUAR,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "virtualjaguar_internal_resolution",
                                        R.string.setting_virtualjaguar_internal_resolution,
                                        arrayListOf(
                                            ExposedSetting.Value("1x", R.string.value_vj_res_1x),
                                            ExposedSetting.Value("2x", R.string.value_vj_res_2x),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "virtualjaguar_true_color",
                                        R.string.setting_virtualjaguar_true_color,
                                    ),
                                    ExposedSetting(
                                        "virtualjaguar_usefastblitter",
                                        R.string.setting_virtualjaguar_usefastblitter,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_vj_blitter_accurate),
                                            ExposedSetting.Value("enabled", R.string.value_vj_blitter_fast),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "virtualjaguar_pal",
                                        R.string.setting_virtualjaguar_pal,
                                    ),
                                    ExposedSetting(
                                        "virtualjaguar_widescreen",
                                        R.string.setting_virtualjaguar_widescreen,
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "virtualjaguar_risc_idle_skip",
                                        R.string.setting_virtualjaguar_risc_idle_skip,
                                    ),
                                    ExposedSetting(
                                        "virtualjaguar_frameskip",
                                        R.string.setting_virtualjaguar_frameskip,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_vj_frameskip_disabled),
                                            ExposedSetting.Value("auto", R.string.value_vj_frameskip_auto),
                                            ExposedSetting.Value("auto_threshold_15", R.string.value_vj_frameskip_15),
                                            ExposedSetting.Value("auto_threshold_30", R.string.value_vj_frameskip_30),
                                            ExposedSetting.Value("auto_threshold_45", R.string.value_vj_frameskip_45),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "virtualjaguar_m68k_clock_scale",
                                        R.string.setting_virtualjaguar_m68k_clock_scale,
                                        arrayListOf(
                                            ExposedSetting.Value("0.5x", R.string.value_vj_clock_0_5x),
                                            ExposedSetting.Value("1x", R.string.value_vj_clock_1x),
                                            ExposedSetting.Value("1.5x", R.string.value_vj_clock_1_5x),
                                            ExposedSetting.Value("2x", R.string.value_vj_clock_2x),
                                            ExposedSetting.Value("3x", R.string.value_vj_clock_3x),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "virtualjaguar_risc_clock_scale",
                                        R.string.setting_virtualjaguar_risc_clock_scale,
                                        arrayListOf(
                                            ExposedSetting.Value("0.5x", R.string.value_vj_clock_0_5x),
                                            ExposedSetting.Value("1x", R.string.value_vj_clock_1x),
                                            ExposedSetting.Value("1.5x", R.string.value_vj_clock_1_5x),
                                            ExposedSetting.Value("2x", R.string.value_vj_clock_2x),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "virtualjaguar_bios",
                                        R.string.setting_virtualjaguar_bios,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_vj_bios_hle),
                                            ExposedSetting.Value("enabled", R.string.value_vj_bios_real),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "virtualjaguar_bios_type",
                                        R.string.setting_virtualjaguar_bios_type,
                                        arrayListOf(
                                            ExposedSetting.Value("k", R.string.value_vj_bios_type_k),
                                            ExposedSetting.Value("m", R.string.value_vj_bios_type_m),
                                            ExposedSetting.Value("custom", R.string.value_vj_bios_type_custom),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "virtualjaguar_cd_boot_mode",
                                        R.string.setting_virtualjaguar_cd_boot_mode,
                                        arrayListOf(
                                            ExposedSetting.Value("hle", R.string.value_vj_cd_boot_hle),
                                            ExposedSetting.Value("auto", R.string.value_vj_cd_boot_auto),
                                            ExposedSetting.Value("bios", R.string.value_vj_cd_boot_bios),
                                        ),
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("virtualjaguar_alt_inputs", "enabled"),
                                    CoreVariable("virtualjaguar_usefastblitter", "enabled"),
                                    CoreVariable("virtualjaguar_enhancement_profile", "performance"),
                                    CoreVariable("virtualjaguar_crash_detect", "disabled"),
                                    CoreVariable("virtualjaguar_p1_retropad_analog_lu", "num_7"),
                                    CoreVariable("virtualjaguar_p1_retropad_analog_ld", "num_8"),
                                    CoreVariable("virtualjaguar_p1_retropad_analog_ll", "num_9"),
                                    CoreVariable("virtualjaguar_p1_retropad_analog_lr", "star"),
                                    CoreVariable("virtualjaguar_p1_retropad_analog_ru", "hash"),
                                ),
                            controllerConfigs =
                                hashMapOf(
                                    0 to arrayListOf(ControllerConfigs.ATARI_JAGUAR),
                                    1 to arrayListOf(ControllerConfigs.ATARI_JAGUAR),
                                ),
                            statesSupported = true,
                            supportsLibretroVFS = false,
                        ),
                    ),
                    uniqueExtensions = listOf("j64", "jag", "abs", "cof"),
                    supportedExtensions = listOf("j64", "jag", "rom", "abs", "cof", "bin", "prg", "cue", "cdi", "chd"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    hasMultiDiskSupport = true,
                ),
                GameSystem(
                    SystemID.ATARI800,
                    "Atari - 8-bit Family",
                    R.string.game_system_title_atari800,
                    R.string.game_system_abbr_atari800,
                    listOf(
                        SystemCoreConfig(
                            coreID = CoreID.ATARI800,
                            exposedSettings =
                                listOf(
                                    ExposedSetting(
                                        "atari800_system",
                                        R.string.setting_atari800_system,
                                        arrayListOf(
                                            ExposedSetting.Value("auto", R.string.value_atari800_auto),
                                            ExposedSetting.Value("800XL (64K)", R.string.value_atari800_system_800xl),
                                            ExposedSetting.Value("130XE (128K)", R.string.value_atari800_system_130xe),
                                            ExposedSetting.Value("400/800 (OS B)", R.string.value_atari800_system_400_800),
                                            ExposedSetting.Value("Modern XL/XE(320K CS)", R.string.value_atari800_system_320k),
                                            ExposedSetting.Value("Modern XL/XE(576K)", R.string.value_atari800_system_576k),
                                            ExposedSetting.Value("Modern XL/XE(1088K)", R.string.value_atari800_system_1088k),
                                            ExposedSetting.Value("XEGS", R.string.value_atari800_system_xegs),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "atari800_ntscpal",
                                        R.string.setting_atari800_ntscpal,
                                        arrayListOf(
                                            ExposedSetting.Value("auto", R.string.value_atari800_auto),
                                            ExposedSetting.Value("NTSC", R.string.value_atari800_ntsc),
                                            ExposedSetting.Value("PAL", R.string.value_atari800_pal),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "atari800_internalbasic",
                                        R.string.setting_atari800_internalbasic,
                                        arrayListOf(
                                            ExposedSetting.Value("auto", R.string.value_atari800_auto),
                                            ExposedSetting.Value("disabled", R.string.value_atari800_disabled),
                                            ExposedSetting.Value("enabled", R.string.value_atari800_enabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "atari800_artifacting_mode",
                                        R.string.setting_atari800_artifacting_mode,
                                        arrayListOf(
                                            ExposedSetting.Value("none", R.string.value_atari800_none),
                                            ExposedSetting.Value("blue/brown 1", R.string.value_atari800_artifact_bb1),
                                            ExposedSetting.Value("blue/brown 2", R.string.value_atari800_artifact_bb2),
                                            ExposedSetting.Value("GTIA", R.string.value_atari800_artifact_gtia),
                                            ExposedSetting.Value("CTIA", R.string.value_atari800_artifact_ctia),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "atari800_sioaccel",
                                        R.string.setting_atari800_sioaccel,
                                        arrayListOf(
                                            ExposedSetting.Value("enabled", R.string.value_atari800_enabled),
                                            ExposedSetting.Value("disabled", R.string.value_atari800_disabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "atari800_pokey_stereo",
                                        R.string.setting_atari800_pokey_stereo,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_atari800_disabled),
                                            ExposedSetting.Value("enabled", R.string.value_atari800_enabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "atari800_autofire",
                                        R.string.setting_atari800_autofire,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_atari800_disabled),
                                            ExposedSetting.Value("fire", R.string.value_atari800_autofire_fire),
                                            ExposedSetting.Value("always", R.string.value_atari800_autofire_always),
                                        ),
                                    ),
                                ),
                            exposedAdvancedSettings =
                                listOf(
                                    ExposedSetting(
                                        "atari800_resolution",
                                        R.string.setting_atari800_resolution,
                                        arrayListOf(
                                            ExposedSetting.Value("336x240", R.string.value_atari800_res_336x240),
                                            ExposedSetting.Value("320x240", R.string.value_atari800_res_320x240),
                                            ExposedSetting.Value("384x240", R.string.value_atari800_res_384x240),
                                            ExposedSetting.Value("384x272", R.string.value_atari800_res_384x272),
                                            ExposedSetting.Value("384x288", R.string.value_atari800_res_384x288),
                                            ExposedSetting.Value("400x300", R.string.value_atari800_res_400x300),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "atari800_os_xl",
                                        R.string.setting_atari800_os_xl,
                                        arrayListOf(
                                            ExposedSetting.Value("auto", R.string.value_atari800_auto),
                                            ExposedSetting.Value("AltirraOS", R.string.value_atari800_altirra_os),
                                            ExposedSetting.Value("BB01 Rev. 2", R.string.value_atari800_os_bb01_r2),
                                            ExposedSetting.Value("BB01 Rev. 4", R.string.value_atari800_os_bb01_r4),
                                            ExposedSetting.Value("BB02 Rev. 3", R.string.value_atari800_os_bb02_r3),
                                            ExposedSetting.Value("BB00 Rev. 1", R.string.value_atari800_os_bb00_r1),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "atari800_os_800",
                                        R.string.setting_atari800_os_800,
                                        arrayListOf(
                                            ExposedSetting.Value("auto", R.string.value_atari800_auto),
                                            ExposedSetting.Value("AltirraOS", R.string.value_atari800_altirra_os),
                                            ExposedSetting.Value("Rev. B NTSC", R.string.value_atari800_os_rev_b_ntsc),
                                            ExposedSetting.Value("Rev. A NTSC", R.string.value_atari800_os_rev_a_ntsc),
                                            ExposedSetting.Value("Rev. A PAL", R.string.value_atari800_os_rev_a_pal),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "atari800_basic_version",
                                        R.string.setting_atari800_basic_version,
                                        arrayListOf(
                                            ExposedSetting.Value("auto", R.string.value_atari800_auto),
                                            ExposedSetting.Value("Altirra BASIC", R.string.value_atari800_altirra_basic),
                                            ExposedSetting.Value("Rev. C", R.string.value_atari800_basic_rev_c),
                                            ExposedSetting.Value("Rev. B", R.string.value_atari800_basic_rev_b),
                                            ExposedSetting.Value("Rev. A", R.string.value_atari800_basic_rev_a),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "atari800_cassboot",
                                        R.string.setting_atari800_cassboot,
                                        arrayListOf(
                                            ExposedSetting.Value("auto", R.string.value_atari800_auto),
                                            ExposedSetting.Value("disabled", R.string.value_atari800_disabled),
                                            ExposedSetting.Value("enabled", R.string.value_atari800_enabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "atari800_opt2",
                                        R.string.setting_atari800_opt2,
                                        arrayListOf(
                                            ExposedSetting.Value("none", R.string.value_atari800_none),
                                            ExposedSetting.Value("enabled", R.string.value_atari800_hack_dual_stick),
                                            ExposedSetting.Value("Swap Ports", R.string.value_atari800_hack_swap_ports),
                                            ExposedSetting.Value("Joy 2B+", R.string.value_atari800_hack_joy2b),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "atari800_show_diskled",
                                        R.string.setting_atari800_show_diskled,
                                        arrayListOf(
                                            ExposedSetting.Value("enabled", R.string.value_atari800_enabled),
                                            ExposedSetting.Value("disabled", R.string.value_atari800_disabled),
                                        ),
                                    ),
                                    ExposedSetting(
                                        "atari800_slowxex",
                                        R.string.setting_atari800_slowxex,
                                        arrayListOf(
                                            ExposedSetting.Value("disabled", R.string.value_atari800_disabled),
                                            ExposedSetting.Value("enabled", R.string.value_atari800_enabled),
                                        ),
                                    ),
                                ),
                            defaultSettings =
                                listOf(
                                    CoreVariable("atari800_cfg", "disabled"),
                                    CoreVariable("atari800_system", "auto"),
                                    CoreVariable("atari800_internalbasic", "auto"),
                                    CoreVariable("atari800_ntscpal", "auto"),
                                    CoreVariable("atari800_sioaccel", "enabled"),
                                ),
                            controllerConfigs = multiPortConfigs(ControllerConfigs.ATARI800),
                            statesSupported = true,
                            supportsLibretroVFS = false,
                        ),
                    ),
                    uniqueExtensions = listOf("atr", "atx", "xfd", "dcm", "xex", "car"),
                    supportedExtensions = listOf("atr", "atx", "xfd", "dcm", "xex", "car", "cas", "com", "bin", "rom", "m3u"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    hasMultiDiskSupport = true,
                ),
                GameSystem(
                    SystemID.MSX,
                    "Microsoft - MSX",
                    R.string.game_system_title_msx,
                    R.string.game_system_abbr_msx,
                    listOf(bluemsxCoreConfig()),
                    uniqueExtensions = listOf("mx1", "ri"),
                    supportedExtensions = listOf("mx1", "ri", "rom", "dsk", "cas", "m3u"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    hasMultiDiskSupport = true,
                ),
                GameSystem(
                    SystemID.MSX2,
                    "Microsoft - MSX2",
                    R.string.game_system_title_msx2,
                    R.string.game_system_abbr_msx2,
                    listOf(bluemsxCoreConfig()),
                    uniqueExtensions = listOf("mx2"),
                    supportedExtensions = listOf("mx2", "rom", "dsk", "cas", "m3u"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    hasMultiDiskSupport = true,
                ),
                GameSystem(
                    SystemID.GAMECUBE,
                    "Nintendo - GameCube",
                    R.string.game_system_title_gc,
                    R.string.game_system_abbr_gc,
                    listOf(dolphinCoreConfig(isWii = false)),
                    uniqueExtensions = listOf("gcm", "tgc"),
                    supportedExtensions = listOf("iso", "gcm", "gcz", "ciso", "rvz", "wia", "tgc", "dol", "elf", "m3u"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    hasMultiDiskSupport = true,
                ),
                GameSystem(
                    SystemID.WII,
                    "Nintendo - Wii",
                    R.string.game_system_title_wii,
                    R.string.game_system_abbr_wii,
                    listOf(dolphinCoreConfig(isWii = true)),
                    uniqueExtensions = listOf("wbfs"),
                    supportedExtensions = listOf("iso", "wbfs", "rvz", "wia", "gcz", "ciso", "wad", "dol", "elf", "m3u"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    hasMultiDiskSupport = true,
                    hasTouchScreen = true,
                ),
                GameSystem(
                    SystemID.PSVITA,
                    "Sony - PlayStation Vita",
                    R.string.game_system_title_psvita,
                    R.string.game_system_abbr_psvita,
                    listOf(vita3kCoreConfig()),
                    uniqueExtensions = listOf("vpk"),
                    supportedExtensions = listOf("vpk", "zip", "pkg", "bin"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = true,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = false,
                        ),
                    hasTouchScreen = true,
                ),
                GameSystem(
                    SystemID.PS2,
                    "Sony - PlayStation 2",
                    R.string.game_system_title_ps2,
                    R.string.game_system_abbr_ps2,
                    listOf(armsx2CoreConfig()),
                    uniqueExtensions = listOf(),
                    supportedExtensions = listOf("iso", "chd", "cso", "zso", "cue", "img", "mdf", "m3u", "elf"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = true,
                        ),
                    hasMultiDiskSupport = true,
                ),
                GameSystem(
                    SystemID.J2ME,
                    "Mobile - J2ME",
                    R.string.game_system_title_j2me,
                    R.string.game_system_abbr_j2me,
                    listOf(nanoJ2meCoreConfig()),
                    uniqueExtensions = listOf("jar"),
                    scanOptions =
                        ScanOptions(
                            scanByFilename = false,
                            scanByUniqueExtension = false,
                            scanByPathAndFilename = false,
                            scanByPathAndSupportedExtensions = false,
                        ),
                    hasTouchScreen = true,
                ),
            )

        private fun nanoJ2meCoreConfig(): SystemCoreConfig =
            SystemCoreConfig(
                coreID = CoreID.NANO_J2ME,
                defaultSettings =
                    listOf(
                        CoreVariable("nano_j2me_screen", "auto"),
                        CoreVariable("nano_j2me_scale", "1"),
                        CoreVariable("nano_j2me_filter", "nearest"),
                        CoreVariable("nano_j2me_fps", "30"),
                        CoreVariable("nano_j2me_heap", "32"),
                        CoreVariable("nano_j2me_softkeys", "disabled"),
                    ),
                fixedSettings =
                    listOf(
                        CoreVariable("nano_j2me_midlet", "1"),
                        CoreVariable("nano_j2me_deterministic", "disabled"),
                        CoreVariable("nano_j2me_pointer", "enabled"),
                        CoreVariable("nano_j2me_sound", "enabled"),
                        CoreVariable("nano_j2me_sensors", "disabled"),
                        CoreVariable("nano_j2me_btn_a", "SOFT_RIGHT"),
                        CoreVariable("nano_j2me_btn_b", "FIRE"),
                        CoreVariable("nano_j2me_btn_x", "CLEAR"),
                        CoreVariable("nano_j2me_btn_y", "SOFT_LEFT"),
                        CoreVariable("nano_j2me_btn_l", "1"),
                        CoreVariable("nano_j2me_btn_r", "3"),
                        CoreVariable("nano_j2me_btn_select", "0"),
                        CoreVariable("nano_j2me_btn_start", "5"),
                    ),
                hiddenOptionPrefixes = listOf("nano_j2me_btn_"),
                exposedSettings = nanoJ2meExposedSettings(),
                exposedAdvancedSettings = nanoJ2meExposedAdvancedSettings(),
                controllerConfigs = hashMapOf(0 to arrayListOf(ControllerConfigs.J2ME, ControllerConfigs.J2ME_KEYPAD)),
                statesSupported = true,
                rewindSupported = false,
                backgroundAutoSaveSupported = false,
                rumbleSupported = true,
                skipDuplicateFrames = false,
                supportsLibretroVFS = false,
                coreMessagesSupported = true,
                multiTouchSupported = true,
            )

        private fun nanoJ2meExposedSettings(): List<ExposedSetting> =
            listOf(
                ExposedSetting(
                    "nano_j2me_screen",
                    R.string.setting_nano_j2me_screen,
                    arrayListOf(
                        ExposedSetting.Value("auto", R.string.value_nano_j2me_auto),
                        ExposedSetting.Value("128x128", R.string.value_nano_j2me_screen_128x128),
                        ExposedSetting.Value("128x160", R.string.value_nano_j2me_screen_128x160),
                        ExposedSetting.Value("132x176", R.string.value_nano_j2me_screen_132x176),
                        ExposedSetting.Value("176x208", R.string.value_nano_j2me_screen_176x208),
                        ExposedSetting.Value("176x220", R.string.value_nano_j2me_screen_176x220),
                        ExposedSetting.Value("208x208", R.string.value_nano_j2me_screen_208x208),
                        ExposedSetting.Value("240x320", R.string.value_nano_j2me_screen_240x320),
                        ExposedSetting.Value("240x400", R.string.value_nano_j2me_screen_240x400),
                        ExposedSetting.Value("320x240", R.string.value_nano_j2me_screen_320x240),
                        ExposedSetting.Value("320x480", R.string.value_nano_j2me_screen_320x480),
                        ExposedSetting.Value("360x640", R.string.value_nano_j2me_screen_360x640),
                        ExposedSetting.Value("480x800", R.string.value_nano_j2me_screen_480x800),
                        ExposedSetting.Value("640x360", R.string.value_nano_j2me_screen_640x360),
                    ),
                ),
                ExposedSetting(
                    "nano_j2me_scale",
                    R.string.setting_nano_j2me_scale,
                    arrayListOf(
                        ExposedSetting.Value("1", R.string.value_nano_j2me_scale_1),
                        ExposedSetting.Value("2", R.string.value_nano_j2me_scale_2),
                        ExposedSetting.Value("3", R.string.value_nano_j2me_scale_3),
                        ExposedSetting.Value("4", R.string.value_nano_j2me_scale_4),
                    ),
                ),
                ExposedSetting(
                    "nano_j2me_filter",
                    R.string.setting_nano_j2me_filter,
                    arrayListOf(
                        ExposedSetting.Value("nearest", R.string.value_nano_j2me_filter_nearest),
                        ExposedSetting.Value("smooth", R.string.value_nano_j2me_filter_smooth),
                        ExposedSetting.Value("pixel-art", R.string.value_nano_j2me_filter_pixel_art),
                        ExposedSetting.Value("fsr1", R.string.value_nano_j2me_filter_fsr1),
                    ),
                ),
                ExposedSetting(
                    "nano_j2me_device",
                    R.string.setting_nano_j2me_device,
                    arrayListOf(
                        ExposedSetting.Value("generic", R.string.value_nano_j2me_device_generic),
                        ExposedSetting.Value("nokia3650", R.string.value_nano_j2me_device_nokia3650),
                        ExposedSetting.Value("nokia5800", R.string.value_nano_j2me_device_nokia5800),
                        ExposedSetting.Value("nokia6230", R.string.value_nano_j2me_device_nokia6230),
                        ExposedSetting.Value("nokia6600", R.string.value_nano_j2me_device_nokia6600),
                        ExposedSetting.Value("nokia-ngage", R.string.value_nano_j2me_device_ngage),
                        ExposedSetting.Value("sonyericsson-k750", R.string.value_nano_j2me_device_k750),
                        ExposedSetting.Value("sonyericsson-k800", R.string.value_nano_j2me_device_k800),
                        ExposedSetting.Value("sonyericsson-k850", R.string.value_nano_j2me_device_k850),
                        ExposedSetting.Value("motorola-e398", R.string.value_nano_j2me_device_e398),
                        ExposedSetting.Value("samsung-sgh-e700", R.string.value_nano_j2me_device_e700),
                        ExposedSetting.Value("siemens-s65", R.string.value_nano_j2me_device_s65),
                    ),
                ),
                ExposedSetting(
                    "nano_j2me_fps",
                    R.string.setting_nano_j2me_fps,
                    arrayListOf(
                        ExposedSetting.Value("15", R.string.value_nano_j2me_fps_15),
                        ExposedSetting.Value("20", R.string.value_nano_j2me_fps_20),
                        ExposedSetting.Value("30", R.string.value_nano_j2me_fps_30),
                        ExposedSetting.Value("60", R.string.value_nano_j2me_fps_60),
                        ExposedSetting.Value("0", R.string.value_nano_j2me_fps_unlimited),
                    ),
                ),
                ExposedSetting(
                    "nano_j2me_rotation",
                    R.string.setting_nano_j2me_rotation,
                    arrayListOf(
                        ExposedSetting.Value("0", R.string.value_nano_j2me_rotation_0),
                        ExposedSetting.Value("90", R.string.value_nano_j2me_rotation_90),
                        ExposedSetting.Value("180", R.string.value_nano_j2me_rotation_180),
                        ExposedSetting.Value("270", R.string.value_nano_j2me_rotation_270),
                    ),
                ),
                ExposedSetting(
                    "nano_j2me_softkeys",
                    R.string.setting_nano_j2me_softkeys,
                ),
            )

        private fun nanoJ2meExposedAdvancedSettings(): List<ExposedSetting> =
            listOf(
                ExposedSetting(
                    "nano_j2me_heap",
                    R.string.setting_nano_j2me_heap,
                    arrayListOf(
                        ExposedSetting.Value("auto", R.string.value_nano_j2me_auto),
                        ExposedSetting.Value("16", R.string.value_nano_j2me_heap_16),
                        ExposedSetting.Value("32", R.string.value_nano_j2me_heap_32),
                        ExposedSetting.Value("64", R.string.value_nano_j2me_heap_64),
                        ExposedSetting.Value("128", R.string.value_nano_j2me_heap_128),
                    ),
                ),
                ExposedSetting(
                    "nano_j2me_font",
                    R.string.setting_nano_j2me_font,
                    arrayListOf(
                        ExposedSetting.Value("auto", R.string.value_nano_j2me_auto),
                        ExposedSetting.Value("system", R.string.value_nano_j2me_font_system),
                        ExposedSetting.Value("builtin", R.string.value_nano_j2me_font_builtin),
                    ),
                ),
                ExposedSetting(
                    "nano_j2me_locale",
                    R.string.setting_dolphin_language,
                    arrayListOf(
                        ExposedSetting.Value("auto", R.string.value_dolphin_language_english),
                        ExposedSetting.Value("de-DE", R.string.value_dolphin_language_german),
                        ExposedSetting.Value("fr-FR", R.string.value_dolphin_language_french),
                        ExposedSetting.Value("es-ES", R.string.value_dolphin_language_spanish),
                        ExposedSetting.Value("ru-RU", R.string.value_vita3k_lang_russian),
                        ExposedSetting.Value("zh-CN", R.string.value_dolphin_language_chinese_simplified),
                        ExposedSetting.Value("zh-TW", R.string.value_dolphin_language_chinese_traditional),
                        ExposedSetting.Value("ja-JP", R.string.value_dolphin_language_japanese),
                        ExposedSetting.Value("ko-KR", R.string.value_dolphin_language_korean),
                    ),
                ),
                ExposedSetting(
                    "nano_j2me_rumble",
                    R.string.setting_nano_j2me_rumble,
                    arrayListOf(
                        ExposedSetting.Value("auto", R.string.value_nano_j2me_auto),
                        ExposedSetting.Value("half", R.string.value_nano_j2me_rumble_half),
                        ExposedSetting.Value("strong", R.string.value_nano_j2me_rumble_strong),
                        ExposedSetting.Value("disabled", R.string.value_vita3k_aniso_off),
                    ),
                ),
            )

        private fun armsx2CoreConfig(): SystemCoreConfig =
            SystemCoreConfig(
                coreID = CoreID.ARMSX2,
                defaultSettings =
                    listOf(
                        CoreVariable("armsx2_ee_cycle_rate", "100%"),
                        CoreVariable("armsx2_blending_accuracy", "Basic"),
                        CoreVariable("armsx2_cheats", "disabled"),
                    ),
                fixedSettings =
                    listOf(
                        CoreVariable("armsx2_show_fps", "disabled"),
                        CoreVariable("armsx2_sw_threads", "2"),
                        CoreVariable("armsx2_usb1", "none"),
                        CoreVariable("armsx2_usb2", "none"),
                    ),
                hiddenOptionPrefixes = listOf("armsx2_bios", "armsx2_cheats"),
                alternativeBIOSFiles = listOf(Ps2Bios.ALL),
                exposedSettings = armsx2ExposedSettings(),
                exposedAdvancedSettings = armsx2ExposedAdvancedSettings(),
                controllerConfigs = multiPortConfigs(ControllerConfigs.PS2),
                statesSupported = true,
                rewindSupported = false,
                backgroundAutoSaveSupported = false,
                rumbleSupported = true,
                skipDuplicateFrames = false,
                supportsLibretroVFS = true,
                supportedOnlyArchitectures = setOf("arm64-v8a"),
                coreMessagesSupported = true,
            )

        private fun armsx2ExposedSettings(): List<ExposedSetting> =
            listOf(
                ExposedSetting(
                    "armsx2_upscale",
                    R.string.setting_ppsspp_internal_resolution,
                    arrayListOf(
                        ExposedSetting.Value("1x", R.string.value_swanstation_res_1x),
                        ExposedSetting.Value("2x", R.string.value_vita3k_aniso_2x),
                        ExposedSetting.Value("3x", R.string.value_armsx2_res_3x),
                        ExposedSetting.Value("4x", R.string.value_vita3k_aniso_4x),
                    ),
                ),
                ExposedSetting(
                    "armsx2_aspect_ratio",
                    R.string.setting_gearcoleco_aspect_ratio,
                    arrayListOf(
                        ExposedSetting.Value("Auto 4:3/3:2", R.string.value_armsx2_aspect_auto),
                        ExposedSetting.Value("4:3", R.string.value_swanstation_aspect_4_3),
                        ExposedSetting.Value("16:9", R.string.value_swanstation_aspect_16_9),
                        ExposedSetting.Value("Stretch", R.string.value_armsx2_aspect_stretch),
                    ),
                ),
                ExposedSetting(
                    "armsx2_ee_cycle_rate",
                    R.string.setting_dolphin_cpu_clock_rate,
                    arrayListOf(
                        ExposedSetting.Value("50%", R.string.value_dolphin_clock_50),
                        ExposedSetting.Value("60%", R.string.value_dolphin_clock_60),
                        ExposedSetting.Value("75%", R.string.value_armsx2_clock_75),
                        ExposedSetting.Value("100%", R.string.value_dolphin_clock_100),
                        ExposedSetting.Value("130%", R.string.value_armsx2_clock_130),
                        ExposedSetting.Value("180%", R.string.value_armsx2_clock_180),
                        ExposedSetting.Value("300%", R.string.value_armsx2_clock_300),
                    ),
                ),
                ExposedSetting(
                    "armsx2_ee_cycle_skip",
                    R.string.setting_armsx2_ee_cycle_skip,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_vita3k_aniso_off),
                        ExposedSetting.Value("mild", R.string.value_armsx2_cycle_skip_mild),
                        ExposedSetting.Value("moderate", R.string.value_armsx2_cycle_skip_moderate),
                        ExposedSetting.Value("maximum", R.string.value_armsx2_maximum),
                    ),
                ),
                ExposedSetting(
                    "armsx2_widescreen_patches",
                    R.string.setting_armsx2_widescreen_patches,
                ),
                ExposedSetting(
                    "armsx2_no_interlacing_patches",
                    R.string.setting_armsx2_no_interlacing_patches,
                ),
                ExposedSetting(
                    "armsx2_deinterlacing",
                    R.string.setting_armsx2_deinterlacing,
                ),
                ExposedSetting(
                    "armsx2_fast_boot",
                    R.string.setting_armsx2_fast_boot,
                ),
            )

        private fun armsx2ExposedAdvancedSettings(): List<ExposedSetting> =
            listOf(
                ExposedSetting(
                    "armsx2_blending_accuracy",
                    R.string.setting_armsx2_blending_accuracy,
                    arrayListOf(
                        ExposedSetting.Value("Minimum", R.string.value_armsx2_blending_minimum),
                        ExposedSetting.Value("Basic", R.string.value_armsx2_blending_basic),
                        ExposedSetting.Value("Medium", R.string.value_armsx2_blending_medium),
                        ExposedSetting.Value("High", R.string.value_armsx2_blending_high),
                        ExposedSetting.Value("Full", R.string.value_armsx2_blending_full),
                        ExposedSetting.Value("Maximum", R.string.value_armsx2_maximum),
                    ),
                ),
                ExposedSetting(
                    "armsx2_hw_download_mode",
                    R.string.setting_armsx2_hw_download_mode,
                ),
                ExposedSetting(
                    "armsx2_vu1_thread",
                    R.string.setting_armsx2_vu1_thread,
                ),
                ExposedSetting(
                    "armsx2_instant_vu1",
                    R.string.setting_armsx2_instant_vu1,
                ),
                ExposedSetting(
                    "armsx2_texture_filtering",
                    R.string.setting_ppsspp_texture_filtering,
                ),
                ExposedSetting(
                    "armsx2_anisotropic_filtering",
                    R.string.setting_vita3k_anisotropic_filtering,
                    arrayListOf(
                        ExposedSetting.Value("0", R.string.value_vita3k_aniso_off),
                        ExposedSetting.Value("2", R.string.value_vita3k_aniso_2x),
                        ExposedSetting.Value("4", R.string.value_vita3k_aniso_4x),
                        ExposedSetting.Value("8", R.string.value_vita3k_aniso_8x),
                        ExposedSetting.Value("16", R.string.value_vita3k_aniso_16x),
                    ),
                ),
                ExposedSetting(
                    "armsx2_trilinear_filtering",
                    R.string.setting_armsx2_trilinear_filtering,
                ),
                ExposedSetting(
                    "armsx2_mipmapping",
                    R.string.setting_armsx2_mipmapping,
                ),
                ExposedSetting(
                    "armsx2_dithering",
                    R.string.setting_pcsx_rearmed_dithering,
                ),
                ExposedSetting(
                    "armsx2_fxaa",
                    R.string.setting_armsx2_fxaa,
                ),
                ExposedSetting(
                    "armsx2_multitap",
                    R.string.setting_armsx2_multitap,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                        ExposedSetting.Value("port1", R.string.value_armsx2_multitap_port1),
                        ExposedSetting.Value("port2", R.string.value_armsx2_multitap_port2),
                    ),
                ),
            )

        private fun vita3kCoreConfig(): SystemCoreConfig =
            SystemCoreConfig(
                coreID = CoreID.VITA3K,
                defaultSettings =
                    listOf(
                        CoreVariable("vita3k_resolution_multiplier", "1"),
                        CoreVariable("vita3k_pkg_mode", "run"),
                        CoreVariable("vita3k_disable_surface_sync", "enabled"),
                        CoreVariable("vita3k_compile_overlay", "disabled"),
                    ),
                fixedSettings =
                    listOf(
                        CoreVariable("vita3k_backend_renderer", "Vulkan"),
                        CoreVariable("vita3k_storage_location", "system"),
                        CoreVariable("vita3k_remove_user_data", "no"),
                        CoreVariable("vita3k_storage_limit", "disabled"),
                    ),
                hiddenOptionPrefixes = listOf("vita3k_zremove_", "vita3k_zinstall_", "vita3k_account_"),
                requiredBIOSFiles = VitaFirmware.ALL,
                exposedSettings = vita3kExposedSettings(),
                exposedAdvancedSettings = vita3kExposedAdvancedSettings(),
                controllerConfigs = hashMapOf(0 to arrayListOf(ControllerConfigs.PSVITA)),
                statesSupported = false,
                rewindSupported = false,
                backgroundAutoSaveSupported = false,
                rumbleSupported = false,
                supportsLibretroVFS = false,
                supportedOnlyArchitectures = setOf("arm64-v8a", "x86_64"),
                coreMessagesSupported = true,
                motionSensorsSupported = true,
                multiTouchSupported = true,
            )

        private fun vita3kExposedSettings(): List<ExposedSetting> =
            listOf(
                ExposedSetting(
                    "vita3k_resolution_multiplier",
                    R.string.setting_flycast_internal_resolution,
                    arrayListOf(
                        ExposedSetting.Value("1", R.string.value_swanstation_res_1x),
                        ExposedSetting.Value("2", R.string.value_vita3k_res_2x),
                        ExposedSetting.Value("3", R.string.value_vita3k_res_3x),
                        ExposedSetting.Value("4", R.string.value_vita3k_res_4x),
                    ),
                ),
                ExposedSetting(
                    "vita3k_pkg_mode",
                    R.string.setting_vita3k_pkg_mode,
                    arrayListOf(
                        ExposedSetting.Value("run", R.string.value_vita3k_pkg_mode_run),
                        ExposedSetting.Value("install", R.string.value_vita3k_pkg_mode_install),
                    ),
                ),
                ExposedSetting(
                    "vita3k_sys_lang",
                    R.string.setting_dolphin_language,
                    arrayListOf(
                        ExposedSetting.Value("1", R.string.value_vita3k_lang_english_us),
                        ExposedSetting.Value("18", R.string.value_vita3k_lang_english_uk),
                        ExposedSetting.Value("0", R.string.value_dolphin_language_japanese),
                        ExposedSetting.Value("2", R.string.value_dolphin_language_french),
                        ExposedSetting.Value("3", R.string.value_dolphin_language_spanish),
                        ExposedSetting.Value("4", R.string.value_dolphin_language_german),
                        ExposedSetting.Value("5", R.string.value_dolphin_language_italian),
                        ExposedSetting.Value("6", R.string.value_dolphin_language_dutch),
                        ExposedSetting.Value("7", R.string.value_vita3k_lang_portuguese_pt),
                        ExposedSetting.Value("17", R.string.value_vita3k_lang_portuguese_br),
                        ExposedSetting.Value("8", R.string.value_vita3k_lang_russian),
                        ExposedSetting.Value("9", R.string.value_dolphin_language_korean),
                        ExposedSetting.Value("10", R.string.value_dolphin_language_chinese_traditional),
                        ExposedSetting.Value("11", R.string.value_dolphin_language_chinese_simplified),
                        ExposedSetting.Value("12", R.string.value_vita3k_lang_finnish),
                        ExposedSetting.Value("13", R.string.value_vita3k_lang_swedish),
                        ExposedSetting.Value("14", R.string.value_vita3k_lang_danish),
                        ExposedSetting.Value("15", R.string.value_vita3k_lang_norwegian),
                        ExposedSetting.Value("16", R.string.value_vita3k_lang_polish),
                        ExposedSetting.Value("19", R.string.value_vita3k_lang_turkish),
                    ),
                ),
                ExposedSetting(
                    "vita3k_sys_button",
                    R.string.setting_vita3k_sys_button,
                    arrayListOf(
                        ExposedSetting.Value("1", R.string.value_vita3k_button_cross),
                        ExposedSetting.Value("0", R.string.value_vita3k_button_circle),
                    ),
                ),
                ExposedSetting(
                    "vita3k_fps_hack",
                    R.string.setting_vita3k_fps_hack,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                    ),
                ),
                ExposedSetting(
                    "vita3k_pstv_mode",
                    R.string.setting_vita3k_pstv_mode,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                    ),
                ),
                ExposedSetting(
                    "vita3k_psn_signed_in",
                    R.string.setting_vita3k_psn_signed_in,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                    ),
                ),
                ExposedSetting(
                    "vita3k_compile_overlay",
                    R.string.setting_vita3k_compile_overlay,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                    ),
                ),
            )

        private fun vita3kExposedAdvancedSettings(): List<ExposedSetting> =
            listOf(
                ExposedSetting(
                    "vita3k_memory_mapping",
                    R.string.setting_vita3k_memory_mapping,
                    arrayListOf(
                        ExposedSetting.Value("double-buffer", R.string.value_vita3k_mapping_double_buffer),
                        ExposedSetting.Value("external-host", R.string.value_vita3k_mapping_external_host),
                        ExposedSetting.Value("page-table", R.string.value_vita3k_mapping_page_table),
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                    ),
                ),
                ExposedSetting(
                    "vita3k_high_accuracy",
                    R.string.setting_vita3k_high_accuracy,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                    ),
                ),
                ExposedSetting(
                    "vita3k_disable_surface_sync",
                    R.string.setting_vita3k_disable_surface_sync,
                    arrayListOf(
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                    ),
                ),
                ExposedSetting(
                    "vita3k_async_pipeline",
                    R.string.setting_vita3k_async_pipeline,
                    arrayListOf(
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                    ),
                ),
                ExposedSetting(
                    "vita3k_anisotropic_filtering",
                    R.string.setting_vita3k_anisotropic_filtering,
                    arrayListOf(
                        ExposedSetting.Value("1", R.string.value_vita3k_aniso_off),
                        ExposedSetting.Value("2", R.string.value_vita3k_aniso_2x),
                        ExposedSetting.Value("4", R.string.value_vita3k_aniso_4x),
                        ExposedSetting.Value("8", R.string.value_vita3k_aniso_8x),
                        ExposedSetting.Value("16", R.string.value_vita3k_aniso_16x),
                    ),
                ),
                ExposedSetting(
                    "vita3k_file_loading_delay",
                    R.string.setting_vita3k_file_loading_delay,
                    arrayListOf(
                        ExposedSetting.Value("0", R.string.value_vita3k_delay_off),
                        ExposedSetting.Value("5", R.string.value_vita3k_delay_5),
                        ExposedSetting.Value("10", R.string.value_vita3k_delay_10),
                        ExposedSetting.Value("15", R.string.value_vita3k_delay_15),
                        ExposedSetting.Value("20", R.string.value_vita3k_delay_20),
                        ExposedSetting.Value("25", R.string.value_vita3k_delay_25),
                        ExposedSetting.Value("30", R.string.value_vita3k_delay_30),
                    ),
                ),
                ExposedSetting(
                    "vita3k_ngs_enable",
                    R.string.setting_vita3k_ngs_enable,
                    arrayListOf(
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                    ),
                ),
                ExposedSetting(
                    "vita3k_cpu_opt",
                    R.string.setting_vita3k_cpu_opt,
                    arrayListOf(
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                    ),
                ),
                ExposedSetting(
                    "vita3k_content_subdirs",
                    R.string.setting_vita3k_content_subdirs,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                    ),
                ),
            )

        private fun dolphinCoreConfig(isWii: Boolean): SystemCoreConfig =
            SystemCoreConfig(
                coreID = CoreID.DOLPHIN,
                defaultSettings =
                    listOfNotNull(
                        CoreVariable("dolphin_efb_scale", "1"),
                        CoreVariable("dolphin_wiimote_default_device", "frontend"),
                        CoreVariable("dolphin_enable_rumble", "enabled"),
                        CoreVariable("dolphin_osd_enabled", "disabled"),
                        CoreVariable("dolphin_log_level", "4"),
                        CoreVariable("dolphin_cpu_clock_rate", "1.00"),
                        CoreVariable("dolphin_ir_mode", "2").takeIf { isWii },
                        CoreVariable("dolphin_ir_offset", "15").takeIf { isWii },
                        CoreVariable("dolphin_ir_yaw", "20").takeIf { isWii },
                        CoreVariable("dolphin_ir_pitch", "20").takeIf { isWii },
                    ),
                exposedSettings = dolphinExposedSettings(isWii),
                exposedAdvancedSettings = dolphinExposedAdvancedSettings(isWii),
                controllerConfigs =
                    if (isWii) {
                        multiPortConfigs(
                            ControllerConfigs.WII_NUNCHUK,
                            ControllerConfigs.WII_SIDEWAYS,
                            ControllerConfigs.WII_UPRIGHT,
                            ControllerConfigs.WII_CLASSIC,
                            ControllerConfigs.WII_CLASSIC_PRO,
                            ControllerConfigs.WII_GAMECUBE,
                        )
                    } else {
                        multiPortConfigs(ControllerConfigs.GAMECUBE)
                    },
                statesSupported = true,
                rewindSupported = false,
                backgroundAutoSaveSupported = false,
                rumbleSupported = true,
                skipDuplicateFrames = false,
                supportsLibretroVFS = true,
                supportedOnlyArchitectures = setOf("arm64-v8a", "x86_64"),
            )

        private fun dolphinExposedSettings(isWii: Boolean): List<ExposedSetting> =
            listOfNotNull(
                ExposedSetting(
                    "dolphin_efb_scale",
                    R.string.setting_vecx_res_multi,
                    arrayListOf(
                        ExposedSetting.Value("1", R.string.value_swanstation_res_1x),
                        ExposedSetting.Value("2", R.string.value_dolphin_res_2x),
                        ExposedSetting.Value("3", R.string.value_dolphin_res_3x),
                        ExposedSetting.Value("4", R.string.value_dolphin_res_4x),
                        ExposedSetting.Value("5", R.string.value_dolphin_res_5x),
                        ExposedSetting.Value("6", R.string.value_dolphin_res_6x),
                    ),
                ),
                ExposedSetting(
                    "dolphin_shader_compilation_mode",
                    R.string.setting_dolphin_shader_compilation_mode,
                    arrayListOf(
                        ExposedSetting.Value("0", R.string.value_dolphin_shaders_sync),
                        ExposedSetting.Value("3", R.string.value_dolphin_shaders_async_skip),
                        ExposedSetting.Value("1", R.string.value_dolphin_shaders_sync_uber),
                        ExposedSetting.Value("2", R.string.value_dolphin_shaders_async_uber),
                    ),
                ),
                ExposedSetting(
                    "dolphin_aspect_ratio",
                    R.string.setting_gearcoleco_aspect_ratio,
                    arrayListOf(
                        ExposedSetting.Value("3", R.string.value_dolphin_aspect_standard),
                        ExposedSetting.Value("0", R.string.value_dolphin_aspect_exact),
                        ExposedSetting.Value("2", R.string.value_swanstation_aspect_4_3),
                        ExposedSetting.Value("1", R.string.value_swanstation_aspect_16_9),
                        ExposedSetting.Value("6", R.string.value_dolphin_aspect_raw),
                    ),
                ),
                ExposedSetting(
                    "dolphin_widescreen",
                    R.string.setting_dolphin_widescreen,
                    arrayListOf(
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                    ),
                ).takeIf { isWii },
                ExposedSetting(
                    "dolphin_ir_mode",
                    R.string.setting_dolphin_ir_mode,
                    arrayListOf(
                        ExposedSetting.Value("2", R.string.value_dolphin_ir_mode_touch),
                        ExposedSetting.Value("1", R.string.value_dolphin_ir_mode_stick),
                        ExposedSetting.Value("0", R.string.value_dolphin_ir_mode_stick_relative),
                    ),
                ).takeIf { isWii },
                ExposedSetting(
                    "dolphin_widescreen_hack",
                    R.string.setting_flycast_widescreen_hack,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                    ),
                ).takeIf { !isWii },
                ExposedSetting(
                    "dolphin_language",
                    R.string.setting_dolphin_language,
                    dolphinLanguageValues(isWii),
                ),
                ExposedSetting(
                    "dolphin_cpu_clock_rate",
                    R.string.setting_dolphin_cpu_clock_rate,
                    arrayListOf(
                        ExposedSetting.Value("0.50", R.string.value_dolphin_clock_50),
                        ExposedSetting.Value("0.60", R.string.value_dolphin_clock_60),
                        ExposedSetting.Value("0.70", R.string.value_dolphin_clock_70),
                        ExposedSetting.Value("0.80", R.string.value_dolphin_clock_80),
                        ExposedSetting.Value("0.90", R.string.value_dolphin_clock_90),
                        ExposedSetting.Value("1.00", R.string.value_dolphin_clock_100),
                        ExposedSetting.Value("1.50", R.string.value_dolphin_clock_150),
                        ExposedSetting.Value("2.00", R.string.value_dolphin_clock_200),
                    ),
                ),
            )

        private fun dolphinLanguageValues(isWii: Boolean): ArrayList<ExposedSetting.Value> {
            val values =
                arrayListOf(
                    ExposedSetting.Value("1", R.string.value_dolphin_language_english),
                    ExposedSetting.Value("2", R.string.value_dolphin_language_german),
                    ExposedSetting.Value("3", R.string.value_dolphin_language_french),
                    ExposedSetting.Value("4", R.string.value_dolphin_language_spanish),
                    ExposedSetting.Value("5", R.string.value_dolphin_language_italian),
                    ExposedSetting.Value("6", R.string.value_dolphin_language_dutch),
                )
            if (isWii) {
                values.add(ExposedSetting.Value("0", R.string.value_dolphin_language_japanese))
                values.add(ExposedSetting.Value("7", R.string.value_dolphin_language_chinese_simplified))
                values.add(ExposedSetting.Value("8", R.string.value_dolphin_language_chinese_traditional))
                values.add(ExposedSetting.Value("9", R.string.value_dolphin_language_korean))
            }
            return values
        }

        private fun dolphinExposedAdvancedSettings(isWii: Boolean): List<ExposedSetting> =
            listOfNotNull(
                ExposedSetting(
                    "dolphin_cpu_core",
                    R.string.setting_dolphin_cpu_core,
                    arrayListOf(
                        ExposedSetting.Value("4", R.string.value_dolphin_cpu_jit_arm64),
                        ExposedSetting.Value("1", R.string.value_dolphin_cpu_jit_x86_64),
                        ExposedSetting.Value("5", R.string.value_swanstation_cpu_cached),
                        ExposedSetting.Value("0", R.string.value_swanstation_cpu_interpreter),
                    ),
                ),
                ExposedSetting(
                    "dolphin_main_cpu_thread",
                    R.string.setting_dolphin_main_cpu_thread,
                    arrayListOf(
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                    ),
                ),
                ExposedSetting(
                    "dolphin_fastmem",
                    R.string.setting_dolphin_fastmem,
                    arrayListOf(
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                    ),
                ),
                ExposedSetting(
                    "dolphin_dsp_hle",
                    R.string.setting_dolphin_dsp_hle,
                    arrayListOf(
                        ExposedSetting.Value("enabled", R.string.value_azahar_audio_hle),
                        ExposedSetting.Value("disabled", R.string.value_azahar_audio_lle),
                    ),
                ),
                ExposedSetting(
                    "dolphin_wait_for_shaders",
                    R.string.setting_dolphin_wait_for_shaders,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                    ),
                ),
                ExposedSetting(
                    "dolphin_vi_skip",
                    R.string.setting_dolphin_vi_skip,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                    ),
                ),
                ExposedSetting(
                    "dolphin_efb_to_texture",
                    R.string.setting_dolphin_efb_to_texture,
                    arrayListOf(
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                    ),
                ),
                ExposedSetting(
                    "dolphin_efb_access_enable",
                    R.string.setting_dolphin_efb_access_enable,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                    ),
                ),
                ExposedSetting(
                    "dolphin_efb_access_defer_invalidation",
                    R.string.setting_dolphin_efb_access_defer_invalidation,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                    ),
                ),
                ExposedSetting(
                    "dolphin_override_game_hacks",
                    R.string.setting_dolphin_override_game_hacks,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                    ),
                ),
                ExposedSetting(
                    "dolphin_crop_overscan",
                    R.string.setting_bluemsx_overscan,
                    arrayListOf(
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                    ),
                ),
                ExposedSetting(
                    "dolphin_sensor_bar_position",
                    R.string.setting_dolphin_sensor_bar_position,
                    arrayListOf(
                        ExposedSetting.Value("0", R.string.value_dolphin_sensor_bar_bottom),
                        ExposedSetting.Value("1", R.string.value_dolphin_sensor_bar_top),
                    ),
                ).takeIf { isWii },
                ExposedSetting(
                    "dolphin_ir_offset",
                    R.string.setting_dolphin_ir_offset,
                    arrayListOf(
                        ExposedSetting.Value("-20", R.string.value_dolphin_ir_minus_20),
                        ExposedSetting.Value("-15", R.string.value_dolphin_ir_minus_15),
                        ExposedSetting.Value("-10", R.string.value_dolphin_ir_minus_10),
                        ExposedSetting.Value("-5", R.string.value_dolphin_ir_minus_5),
                        ExposedSetting.Value("0", R.string.value_dolphin_ir_0),
                        ExposedSetting.Value("5", R.string.value_dolphin_ir_5),
                        ExposedSetting.Value("10", R.string.value_dolphin_ir_10),
                        ExposedSetting.Value("15", R.string.value_dolphin_ir_15),
                        ExposedSetting.Value("20", R.string.value_dolphin_ir_20),
                    ),
                ).takeIf { isWii },
                ExposedSetting(
                    "dolphin_ir_yaw",
                    R.string.setting_dolphin_ir_yaw,
                    arrayListOf(
                        ExposedSetting.Value("15", R.string.value_dolphin_ir_15),
                        ExposedSetting.Value("20", R.string.value_dolphin_ir_20),
                        ExposedSetting.Value("25", R.string.value_dolphin_ir_25),
                        ExposedSetting.Value("30", R.string.value_dolphin_ir_30),
                        ExposedSetting.Value("35", R.string.value_dolphin_ir_35),
                        ExposedSetting.Value("40", R.string.value_dolphin_ir_40),
                    ),
                ).takeIf { isWii },
                ExposedSetting(
                    "dolphin_ir_pitch",
                    R.string.setting_dolphin_ir_pitch,
                    arrayListOf(
                        ExposedSetting.Value("15", R.string.value_dolphin_ir_15),
                        ExposedSetting.Value("20", R.string.value_dolphin_ir_20),
                        ExposedSetting.Value("25", R.string.value_dolphin_ir_25),
                        ExposedSetting.Value("30", R.string.value_dolphin_ir_30),
                        ExposedSetting.Value("35", R.string.value_dolphin_ir_35),
                        ExposedSetting.Value("40", R.string.value_dolphin_ir_40),
                    ),
                ).takeIf { isWii },
                ExposedSetting(
                    "dolphin_skip_gc_bios",
                    R.string.setting_dolphin_skip_gc_bios,
                    arrayListOf(
                        ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                        ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                    ),
                ).takeIf { !isWii },
            )

        private fun bluemsxCoreConfig(): SystemCoreConfig =
            SystemCoreConfig(
                coreID = CoreID.BLUEMSX,
                exposedSettings =
                    listOf(
                        ExposedSetting(
                            "bluemsx_msxtype",
                            R.string.setting_bluemsx_msxtype,
                            arrayListOf(
                                ExposedSetting.Value("Auto", R.string.value_bluemsx_auto),
                                ExposedSetting.Value("MSX", R.string.value_bluemsx_type_msx),
                                ExposedSetting.Value("MSX2", R.string.value_bluemsx_type_msx2),
                                ExposedSetting.Value("MSX2+", R.string.value_bluemsx_type_msx2p),
                                ExposedSetting.Value("MSXturboR", R.string.value_bluemsx_type_turbor),
                            ),
                        ),
                        ExposedSetting(
                            "bluemsx_vdp_synctype",
                            R.string.setting_bluemsx_vdp_synctype,
                            arrayListOf(
                                ExposedSetting.Value("Auto", R.string.value_bluemsx_auto),
                                ExposedSetting.Value("60Hz", R.string.value_bluemsx_sync_60hz),
                                ExposedSetting.Value("50Hz", R.string.value_bluemsx_sync_50hz),
                            ),
                        ),
                        ExposedSetting(
                            "bluemsx_overscan",
                            R.string.setting_bluemsx_overscan,
                            arrayListOf(
                                ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                                ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                                ExposedSetting.Value("MSX2", R.string.value_bluemsx_type_msx2),
                            ),
                        ),
                        ExposedSetting(
                            "bluemsx_nospritelimits",
                            R.string.setting_bluemsx_nospritelimits,
                            arrayListOf(
                                ExposedSetting.Value("OFF", R.string.value_bluemsx_disabled),
                                ExposedSetting.Value("ON", R.string.value_bluemsx_enabled),
                            ),
                        ),
                        ExposedSetting(
                            "bluemsx_ym2413_enable",
                            R.string.setting_bluemsx_ym2413_enable,
                            arrayListOf(
                                ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                                ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                            ),
                        ),
                    ),
                exposedAdvancedSettings =
                    listOf(
                        ExposedSetting(
                            "bluemsx_additional_cart",
                            R.string.setting_bluemsx_additional_cart,
                            arrayListOf(
                                ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                                ExposedSetting.Value("scc", R.string.value_bluemsx_cart_scc),
                                ExposedSetting.Value("sccexpanded", R.string.value_bluemsx_cart_scc_expanded),
                                ExposedSetting.Value("sccmirrored", R.string.value_bluemsx_cart_scc_mirrored),
                                ExposedSetting.Value("sccplus", R.string.value_bluemsx_cart_scc_plus),
                                ExposedSetting.Value("snatcher", R.string.value_bluemsx_cart_snatcher),
                                ExposedSetting.Value("sdsnatcher", R.string.value_bluemsx_cart_sdsnatcher),
                            ),
                        ),
                        ExposedSetting(
                            "bluemsx_cartmapper",
                            R.string.setting_bluemsx_cartmapper,
                            arrayListOf(
                                ExposedSetting.Value("Auto", R.string.value_bluemsx_auto),
                                ExposedSetting.Value("Normal", R.string.value_bluemsx_mapper_normal),
                                ExposedSetting.Value("mirrored", R.string.value_bluemsx_mapper_mirrored),
                                ExposedSetting.Value("basic", R.string.value_bluemsx_mapper_basic),
                                ExposedSetting.Value("ascii8", R.string.value_bluemsx_mapper_ascii8),
                                ExposedSetting.Value("ascii8sram", R.string.value_bluemsx_mapper_ascii8sram),
                                ExposedSetting.Value("ascii16", R.string.value_bluemsx_mapper_ascii16),
                                ExposedSetting.Value("ascii16sram", R.string.value_bluemsx_mapper_ascii16sram),
                                ExposedSetting.Value("konami4", R.string.value_bluemsx_mapper_konami4),
                                ExposedSetting.Value("konami5", R.string.value_bluemsx_mapper_konami5),
                            ),
                        ),
                        ExposedSetting(
                            "bluemsx_auto_rewind_cas",
                            R.string.setting_bluemsx_auto_rewind_cas,
                            arrayListOf(
                                ExposedSetting.Value("ON", R.string.value_bluemsx_enabled),
                                ExposedSetting.Value("OFF", R.string.value_bluemsx_disabled),
                            ),
                        ),
                        ExposedSetting(
                            "bluemsx_rtc_source",
                            R.string.setting_bluemsx_rtc_source,
                            arrayListOf(
                                ExposedSetting.Value("host clock", R.string.value_bluemsx_rtc_host),
                                ExposedSetting.Value("fixed epoch", R.string.value_bluemsx_rtc_fixed),
                            ),
                        ),
                        ExposedSetting(
                            "bluemsx_sound_io_enable",
                            R.string.setting_bluemsx_sound_io_enable,
                            arrayListOf(
                                ExposedSetting.Value("disabled", R.string.value_bluemsx_disabled),
                                ExposedSetting.Value("enabled", R.string.value_bluemsx_enabled),
                            ),
                        ),
                    ),
                defaultSettings =
                    listOf(
                        CoreVariable("bluemsx_msxtype", "Auto"),
                        CoreVariable("bluemsx_vdp_synctype", "Auto"),
                        CoreVariable("bluemsx_ym2413_enable", "enabled"),
                        CoreVariable("bluemsx_auto_rewind_cas", "ON"),
                    ),
                controllerConfigs =
                    hashMapOf(
                        0 to arrayListOf(ControllerConfigs.MSX, ControllerConfigs.MSX_KEYBOARD),
                        1 to arrayListOf(ControllerConfigs.MSX),
                    ),
                statesSupported = true,
                supportsLibretroVFS = false,
            )

        private val byIdCache by lazy { mapOf(*SYSTEMS.map { it.id.dbname to it }.toTypedArray()) }
        private val byExtensionCache by lazy {
            val mutableMap = mutableMapOf<String, GameSystem>()
            for (system in SYSTEMS) {
                for (extension in system.uniqueExtensions) {
                    mutableMap[extension.toLowerCase(Locale.US)] = system
                }
            }
            mutableMap.toMap()
        }

        fun findById(id: String): GameSystem =
            byIdCache[id]
                ?: when (id) {
                    "colecovision" -> byIdCache.getValue(SystemID.COLECOVISION.dbname)
                    "a5200" -> byIdCache.getValue(SystemID.ATARI5200.dbname)
                    "jaguar" -> byIdCache.getValue(SystemID.ATARI_JAGUAR.dbname)
                    "opera" -> byIdCache.getValue(SystemID.THREE_DO.dbname)
                    "atari8bit", "a800" -> byIdCache.getValue(SystemID.ATARI800.dbname)
                    "pcenginecd", "tgcd", "turbografxcd" -> byIdCache.getValue(SystemID.PC_ENGINE_CD.dbname)
                    "msx1" -> byIdCache.getValue(SystemID.MSX.dbname)
                    "msx2plus", "msx2+" -> byIdCache.getValue(SystemID.MSX2.dbname)
                    else -> byIdCache.getValue(id)
                }

        fun all() = SYSTEMS

        fun getSupportedExtensions(): List<String> {
            return SYSTEMS.flatMap { it.supportedExtensions }
        }

        fun findSystemForCore(coreID: CoreID): List<GameSystem> {
            return all().filter { system -> system.systemCoreConfigs.any { it.coreID == coreID } }
        }

        fun findByUniqueFileExtension(fileExtension: String): GameSystem? =
            byExtensionCache[fileExtension.toLowerCase(Locale.US)]

        data class ScanOptions(
            val scanByFilename: Boolean = true,
            val scanByUniqueExtension: Boolean = true,
            val scanByPathAndFilename: Boolean = false,
            val scanByPathAndSupportedExtensions: Boolean = true,
            val scanBySimilarSerial: Boolean = false,
        )
    }
}

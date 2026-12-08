package com.swordfish.lemuroid.app.shared.settings

import androidx.annotation.StringRes
import androidx.preference.ListPreference
import com.swordfish.lemuroid.R
import com.swordfish.libretrodroid.ShaderConfig

enum class DisplayFilterCategory(
    @StringRes val titleRes: Int,
) {
    CLASSIC(R.string.shader_filter_category_classic),
    INTERPOLATION(R.string.shader_filter_category_interpolation),
    CRT(R.string.shader_filter_category_crt),
    HANDHELD(R.string.shader_filter_category_handheld),
    SMOOTHING(R.string.shader_filter_category_smoothing),
    SHARPENING(R.string.shader_filter_category_sharpening),
}

data class DisplayFilterOption(
    val key: String,
    val category: DisplayFilterCategory,
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
    val requiresGles3: Boolean,
    val shaderConfig: ShaderConfig?,
)

object DisplayFilterCatalog {
    val options: List<DisplayFilterOption> =
        listOf(
            DisplayFilterOption(
                key = "auto",
                category = DisplayFilterCategory.CLASSIC,
                labelRes = R.string.shader_filter_names_auto,
                descriptionRes = R.string.shader_filter_desc_auto,
                requiresGles3 = false,
                shaderConfig = null,
            ),
            DisplayFilterOption(
                key = "off",
                category = DisplayFilterCategory.CLASSIC,
                labelRes = R.string.shader_filter_names_off,
                descriptionRes = R.string.shader_filter_desc_off,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.Default,
            ),
            DisplayFilterOption(
                key = "sharp",
                category = DisplayFilterCategory.CLASSIC,
                labelRes = R.string.shader_filter_names_sharp,
                descriptionRes = R.string.shader_filter_desc_sharp,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.Sharp,
            ),
            DisplayFilterOption(
                key = "smooth",
                category = DisplayFilterCategory.CLASSIC,
                labelRes = R.string.shader_filter_names_smooth,
                descriptionRes = R.string.shader_filter_desc_smooth,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.Default,
            ),
            DisplayFilterOption(
                key = "crt",
                category = DisplayFilterCategory.CLASSIC,
                labelRes = R.string.shader_filter_names_crt,
                descriptionRes = R.string.shader_filter_desc_crt,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.CRT,
            ),
            DisplayFilterOption(
                key = "lcd",
                category = DisplayFilterCategory.CLASSIC,
                labelRes = R.string.shader_filter_names_lcd,
                descriptionRes = R.string.shader_filter_desc_lcd,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.LCD,
            ),
            DisplayFilterOption(
                key = "aann",
                category = DisplayFilterCategory.INTERPOLATION,
                labelRes = R.string.shader_filter_names_aann,
                descriptionRes = R.string.shader_filter_desc_aann,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.AANN,
            ),
            DisplayFilterOption(
                key = "pixel_aa",
                category = DisplayFilterCategory.INTERPOLATION,
                labelRes = R.string.shader_filter_names_pixel_aa,
                descriptionRes = R.string.shader_filter_desc_pixel_aa,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.PixelAA,
            ),
            DisplayFilterOption(
                key = "smuberstep",
                category = DisplayFilterCategory.INTERPOLATION,
                labelRes = R.string.shader_filter_names_smuberstep,
                descriptionRes = R.string.shader_filter_desc_smuberstep,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.Smuberstep,
            ),
            DisplayFilterOption(
                key = "pixellate",
                category = DisplayFilterCategory.INTERPOLATION,
                labelRes = R.string.shader_filter_names_pixellate,
                descriptionRes = R.string.shader_filter_desc_pixellate,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.Pixellate,
            ),
            DisplayFilterOption(
                key = "sharp_bilinear",
                category = DisplayFilterCategory.INTERPOLATION,
                labelRes = R.string.shader_filter_names_sharp_bilinear,
                descriptionRes = R.string.shader_filter_desc_sharp_bilinear,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.SharpBilinear,
            ),
            DisplayFilterOption(
                key = "crt_geom",
                category = DisplayFilterCategory.CRT,
                labelRes = R.string.shader_filter_names_crt_geom,
                descriptionRes = R.string.shader_filter_desc_crt_geom,
                requiresGles3 = true,
                shaderConfig = ShaderConfig.CRTGeom,
            ),
            DisplayFilterOption(
                key = "fake_crt_geom",
                category = DisplayFilterCategory.CRT,
                labelRes = R.string.shader_filter_names_fake_crt_geom,
                descriptionRes = R.string.shader_filter_desc_fake_crt_geom,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.FakeCRTGeom,
            ),
            DisplayFilterOption(
                key = "zfast_crt",
                category = DisplayFilterCategory.CRT,
                labelRes = R.string.shader_filter_names_zfast_crt,
                descriptionRes = R.string.shader_filter_desc_zfast_crt,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.ZFastCRT,
            ),
            DisplayFilterOption(
                key = "dot",
                category = DisplayFilterCategory.HANDHELD,
                labelRes = R.string.shader_filter_names_dot,
                descriptionRes = R.string.shader_filter_desc_dot,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.DOT,
            ),
            DisplayFilterOption(
                key = "lcd_grid_v2",
                category = DisplayFilterCategory.HANDHELD,
                labelRes = R.string.shader_filter_names_lcd_grid_v2,
                descriptionRes = R.string.shader_filter_desc_lcd_grid_v2,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.LCDGridV2,
            ),
            DisplayFilterOption(
                key = "retro_v2",
                category = DisplayFilterCategory.HANDHELD,
                labelRes = R.string.shader_filter_names_retro_v2,
                descriptionRes = R.string.shader_filter_desc_retro_v2,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.RetroV2,
            ),
            DisplayFilterOption(
                key = "sabr",
                category = DisplayFilterCategory.SMOOTHING,
                labelRes = R.string.shader_filter_names_sabr,
                descriptionRes = R.string.shader_filter_desc_sabr,
                requiresGles3 = true,
                shaderConfig = ShaderConfig.SABR,
            ),
            DisplayFilterOption(
                key = "supereagle",
                category = DisplayFilterCategory.SMOOTHING,
                labelRes = R.string.shader_filter_names_supereagle,
                descriptionRes = R.string.shader_filter_desc_supereagle,
                requiresGles3 = false,
                shaderConfig = ShaderConfig.SuperEagle,
            ),
            DisplayFilterOption(
                key = "xbrz_freescale",
                category = DisplayFilterCategory.SMOOTHING,
                labelRes = R.string.shader_filter_names_xbrz_freescale,
                descriptionRes = R.string.shader_filter_desc_xbrz_freescale,
                requiresGles3 = true,
                shaderConfig = ShaderConfig.XBRZFreescale,
            ),
            DisplayFilterOption(
                key = "3xbrz",
                category = DisplayFilterCategory.SMOOTHING,
                labelRes = R.string.shader_filter_names_3xbrz,
                descriptionRes = R.string.shader_filter_desc_3xbrz,
                requiresGles3 = true,
                shaderConfig = ShaderConfig.ThreeXBRZ,
            ),
            DisplayFilterOption(
                key = "scalefx",
                category = DisplayFilterCategory.SMOOTHING,
                labelRes = R.string.shader_filter_names_scalefx,
                descriptionRes = R.string.shader_filter_desc_scalefx,
                requiresGles3 = true,
                shaderConfig = ShaderConfig.ScaleFX,
            ),
            DisplayFilterOption(
                key = "scalefx_hybrid",
                category = DisplayFilterCategory.SMOOTHING,
                labelRes = R.string.shader_filter_names_scalefx_hybrid,
                descriptionRes = R.string.shader_filter_desc_scalefx_hybrid,
                requiresGles3 = true,
                shaderConfig = ShaderConfig.ScaleFXHybrid,
            ),
            DisplayFilterOption(
                key = "scalefx_raa",
                category = DisplayFilterCategory.SMOOTHING,
                labelRes = R.string.shader_filter_names_scalefx_raa,
                descriptionRes = R.string.shader_filter_desc_scalefx_raa,
                requiresGles3 = true,
                shaderConfig = ShaderConfig.ScaleFXRAA,
            ),
            DisplayFilterOption(
                key = "ffx_cas",
                category = DisplayFilterCategory.SHARPENING,
                labelRes = R.string.shader_filter_names_ffx_cas,
                descriptionRes = R.string.shader_filter_desc_ffx_cas,
                requiresGles3 = true,
                shaderConfig = ShaderConfig.FidelityFXCAS(),
            ),
        )

    private val byKey: Map<String, DisplayFilterOption> = options.associateBy { it.key }

    val groupedByCategory: Map<DisplayFilterCategory, List<DisplayFilterOption>> =
        options.groupBy { it.category }

    fun findByKey(key: String): DisplayFilterOption = byKey[key] ?: options.first()

    fun resolveOption(
        key: String,
        isGles3: Boolean,
    ): DisplayFilterOption {
        val option = findByKey(key)
        return if (option.requiresGles3 && !isGles3) {
            findByKey("sharp")
        } else {
            option
        }
    }

    fun resolveShader(
        key: String,
        isGles3: Boolean,
    ): ShaderConfig? = resolveOption(key, isGles3).shaderConfig

    fun availableOptions(isGles3: Boolean): List<DisplayFilterOption> {
        return options.filter { !it.requiresGles3 || isGles3 }
    }

    fun applyDeviceFilter(
        preference: ListPreference,
        isGles3: Boolean,
        currentValue: String? = null,
    ) {
        val selected = currentValue ?: preference.value
        if (!isGles3) {
            val resources = preference.context.resources
            val allValues = resources.getStringArray(R.array.pref_key_shader_filter_values)
            val allNames = resources.getStringArray(R.array.pref_key_shader_filter_display_names)
            val allowedKeys = availableOptions(false).mapTo(hashSetOf()) { it.key }
            val filteredPairs = allValues.zip(allNames).filter { it.first in allowedKeys }
            preference.entryValues = filteredPairs.map { it.first }.toTypedArray()
            preference.entries = filteredPairs.map { it.second }.toTypedArray()
        }
        if (selected != null) {
            preference.value = resolveOption(selected, isGles3).key
        }
    }
}

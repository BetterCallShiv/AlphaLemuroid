package com.swordfish.lemuroid.app.shared.game

import android.content.Context
import com.swordfish.lemuroid.app.shared.settings.DisplayFilterCatalog
import com.swordfish.lemuroid.app.shared.settings.HDModeQuality
import com.swordfish.lemuroid.app.utils.android.getGLSLVersion
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.libretrodroid.ShaderConfig
import timber.log.Timber

object ShaderChooser {
    fun getShaderForSystem(
        context: Context,
        hdMode: Boolean,
        requestedHdModeQuality: HDModeQuality,
        screenFilter: String,
        system: GameSystem,
        motionBlur: Boolean = false,
        casSharpening: Boolean = false,
        isVulkan: Boolean = false,
    ): ShaderConfig {
        Timber.i(
            "Choosing shader: screenFilter=$screenFilter hdMode=$hdMode " +
                "hdModeQuality=$requestedHdModeQuality motionBlur=$motionBlur casSharpening=$casSharpening " +
                "isVulkan=$isVulkan",
        )
        val isGles3 = isVulkan || context.getGLSLVersion() >= 3
        val hdModeQuality = if (isGles3) requestedHdModeQuality else HDModeQuality.LOW
        val baseShader =
            when {
                hdMode -> getHDShaderForSystem(system, hdModeQuality)
                else -> DisplayFilterCatalog.resolveShader(screenFilter, isGles3) ?: getDefaultShaderForSystem(system)
            }
        var shader = baseShader
        if (motionBlur && isGles3 && shader !is ShaderConfig.MixFrames) {
            shader = ShaderConfig.WithMotionBlur(shader)
        }
        if (casSharpening && isGles3 && baseShader !is ShaderConfig.FidelityFXCAS) {
            shader = ShaderConfig.WithCAS(shader)
        }
        return shader
    }

    private fun getDefaultShaderForSystem(system: GameSystem): ShaderConfig {
        return when (system.id) {
            SystemID.GBA -> ShaderConfig.LCD
            SystemID.GBC -> ShaderConfig.LCD
            SystemID.GB -> ShaderConfig.LCD
            SystemID.N64 -> ShaderConfig.CRT
            SystemID.GENESIS -> ShaderConfig.CRT
            SystemID.SEGACD -> ShaderConfig.CRT
            SystemID.NES -> ShaderConfig.CRT
            SystemID.SNES -> ShaderConfig.CRT
            SystemID.FBNEO -> ShaderConfig.CRT
            SystemID.SMS -> ShaderConfig.CRT
            SystemID.PSP -> ShaderConfig.Default
            SystemID.NDS -> ShaderConfig.LCD
            SystemID.GG -> ShaderConfig.LCD
            SystemID.ATARI2600 -> ShaderConfig.CRT
            SystemID.PSX -> ShaderConfig.Default
            SystemID.MAME2003PLUS -> ShaderConfig.CRT
            SystemID.ATARI7800 -> ShaderConfig.CRT
            SystemID.PC_ENGINE -> ShaderConfig.CRT
            SystemID.PC_ENGINE_CD -> ShaderConfig.CRT
            SystemID.LYNX -> ShaderConfig.LCD
            SystemID.DOS -> ShaderConfig.CRT
            SystemID.NGP -> ShaderConfig.LCD
            SystemID.NGC -> ShaderConfig.LCD
            SystemID.WS -> ShaderConfig.LCD
            SystemID.WSC -> ShaderConfig.LCD
            SystemID.NINTENDO_3DS -> ShaderConfig.Default
            SystemID.SEGA_32X -> ShaderConfig.CRT
            SystemID.SG1000 -> ShaderConfig.CRT
            SystemID.SUPERGRAFX -> ShaderConfig.CRT
            SystemID.VB -> ShaderConfig.LCD
            SystemID.POKEMINI -> ShaderConfig.LCD
            SystemID.VECTREX -> ShaderConfig.CRT
            SystemID.DREAMCAST -> ShaderConfig.Default
            SystemID.SATURN -> ShaderConfig.CRT
            SystemID.COLECOVISION -> ShaderConfig.CRT
            SystemID.ATARI5200 -> ShaderConfig.CRT
            SystemID.THREE_DO -> ShaderConfig.CRT
            SystemID.ATARI_JAGUAR -> ShaderConfig.CRT
            SystemID.ATARI800 -> ShaderConfig.CRT
            SystemID.MSX -> ShaderConfig.CRT
            SystemID.MSX2 -> ShaderConfig.CRT
            SystemID.GAMECUBE -> ShaderConfig.Default
            SystemID.WII -> ShaderConfig.Default
            SystemID.PSVITA -> ShaderConfig.Default
            SystemID.PS2 -> ShaderConfig.Default
            SystemID.J2ME -> ShaderConfig.Default
        }
    }

    private fun getHDShaderForSystem(
        system: GameSystem,
        hdModeQuality: HDModeQuality,
    ): ShaderConfig {
        return when (hdModeQuality) {
            HDModeQuality.LOW -> getLowQualityHdMode(system)
            HDModeQuality.MEDIUM -> getMediumQualityHdMode(system)
            HDModeQuality.HIGH -> buildCut3HdMode(system, CUT3_HIGH_PRESET)
            HDModeQuality.VERY_HIGH -> buildCut3HdMode(system, CUT3_VERY_HIGH_PRESET)
            HDModeQuality.ULTRA -> buildCut3HdMode(system, CUT3_ULTRA_PRESET)
        }
    }

    private fun getLowQualityHdMode(system: GameSystem): ShaderConfig {
        val upscale8BitsMobile =
            ShaderConfig.CUT(
                blendMinContrastEdge = 0.00f,
                blendMaxContrastEdge = 0.50f,
                blendMaxSharpness = 0.85f,
            )

        val upscale8Bits =
            ShaderConfig.CUT(
                blendMinContrastEdge = 0.00f,
                blendMaxContrastEdge = 0.50f,
                blendMaxSharpness = 0.75f,
            )

        val upscale16BitsMobile =
            ShaderConfig.CUT(
                blendMinContrastEdge = 0.10f,
                blendMaxContrastEdge = 0.60f,
                blendMaxSharpness = 0.85f,
            )

        val upscale16Bits =
            ShaderConfig.CUT(
                blendMinContrastEdge = 0.10f,
                blendMaxContrastEdge = 0.60f,
                blendMaxSharpness = 0.75f,
            )

        val upscale32Bits =
            ShaderConfig.CUT(
                blendMinContrastEdge = 0.25f,
                blendMaxContrastEdge = 0.75f,
                blendMaxSharpness = 0.75f,
            )

        val modern =
            ShaderConfig.CUT(
                blendMinContrastEdge = 0.25f,
                blendMaxContrastEdge = 0.75f,
                blendMaxSharpness = 0.50f,
            )

        return getConfigForSystem(
            system,
            upscale16BitsMobile,
            upscale8BitsMobile,
            upscale32Bits,
            upscale16Bits,
            upscale8Bits,
            modern,
        )
    }

    private fun getMediumQualityHdMode(system: GameSystem): ShaderConfig {
        val upscale8BitsMobile =
            ShaderConfig.CUT2(
                blendMinContrastEdge = 0.00f,
                blendMaxContrastEdge = 0.30f,
                blendMaxSharpness = 0.75f,
                hardEdgesSearchMaxError = 0.50f,
            )

        val upscale8Bits =
            ShaderConfig.CUT2(
                blendMinContrastEdge = 0.00f,
                blendMaxContrastEdge = 0.30f,
                blendMaxSharpness = 0.75f,
                hardEdgesSearchMaxError = 0.50f,
            )

        val upscale16BitsMobile =
            ShaderConfig.CUT2(
                blendMinContrastEdge = 0.10f,
                blendMaxContrastEdge = 0.50f,
                blendMaxSharpness = 0.75f,
                hardEdgesSearchMaxError = 0.75f,
            )

        val upscale16Bits =
            ShaderConfig.CUT2(
                blendMinContrastEdge = 0.10f,
                blendMaxContrastEdge = 0.50f,
                blendMaxSharpness = 0.75f,
                hardEdgesSearchMaxError = 0.25f,
            )

        val upscale32Bits =
            ShaderConfig.CUT2(
                blendMinContrastEdge = 0.10f,
                blendMaxContrastEdge = 0.50f,
                blendMaxSharpness = 0.75f,
                hardEdgesSearchMaxError = 0.25f,
            )

        val modern =
            ShaderConfig.CUT2(
                blendMinContrastEdge = 0.10f,
                blendMaxContrastEdge = 0.50f,
                blendMaxSharpness = 0.50f,
                hardEdgesSearchMaxError = 0.25f,
            )

        return getConfigForSystem(
            system,
            upscale16BitsMobile,
            upscale8BitsMobile,
            upscale32Bits,
            upscale16Bits,
            upscale8Bits,
            modern,
        )
    }

    private data class Cut3Tuning(
        val blendMinContrastEdge: Float,
        val blendMaxContrastEdge: Float,
        val blendMinSharpness: Float,
        val blendMaxSharpness: Float,
        val hardEdgesSearchMaxError: Float,
    )

    private data class Cut3Preset(
        val searchMaxDistance: Int,
        val eightBit: Cut3Tuning,
        val standard: Cut3Tuning,
    )

    private fun Cut3Tuning.toShaderConfig(searchMaxDistance: Int): ShaderConfig.CUT3 =
        ShaderConfig.CUT3(
            blendMinContrastEdge = blendMinContrastEdge,
            blendMaxContrastEdge = blendMaxContrastEdge,
            blendMinSharpness = blendMinSharpness,
            blendMaxSharpness = blendMaxSharpness,
            hardEdgesSearchMaxError = hardEdgesSearchMaxError,
            hardEdgesSearchMaxDistance = searchMaxDistance,
        )

    private val CUT3_HIGH_PRESET =
        Cut3Preset(
            searchMaxDistance = 4,
            eightBit = Cut3Tuning(0.00f, 0.30f, 0.00f, 0.75f, 0.50f),
            standard = Cut3Tuning(0.10f, 0.50f, 0.00f, 0.75f, 0.25f),
        )

    private val CUT3_VERY_HIGH_PRESET =
        Cut3Preset(
            searchMaxDistance = 6,
            eightBit = Cut3Tuning(0.00f, 0.28f, 0.10f, 0.88f, 0.40f),
            standard = Cut3Tuning(0.08f, 0.42f, 0.15f, 0.88f, 0.22f),
        )

    private val CUT3_ULTRA_PRESET =
        Cut3Preset(
            searchMaxDistance = 8,
            eightBit = Cut3Tuning(0.00f, 0.25f, 0.20f, 0.95f, 0.35f),
            standard = Cut3Tuning(0.05f, 0.35f, 0.25f, 0.95f, 0.20f),
        )

    private fun buildCut3HdMode(
        system: GameSystem,
        preset: Cut3Preset,
    ): ShaderConfig {
        val upscale8Bits = preset.eightBit.toShaderConfig(preset.searchMaxDistance)
        val upscaleStandard = preset.standard.toShaderConfig(preset.searchMaxDistance)
        return getConfigForSystem(
            system,
            upscaleStandard,
            upscale8Bits,
            upscaleStandard,
            upscaleStandard,
            upscale8Bits,
            upscaleStandard,
        )
    }

    private fun getConfigForSystem(
        system: GameSystem,
        upscale16BitsMobile: ShaderConfig,
        upscale8BitsMobile: ShaderConfig,
        upscale32Bits: ShaderConfig,
        upscale16Bits: ShaderConfig,
        upscale8Bits: ShaderConfig,
        modern: ShaderConfig,
    ): ShaderConfig {
        return when (system.id) {
            SystemID.GBA -> upscale16BitsMobile
            SystemID.GBC -> upscale8BitsMobile
            SystemID.GB -> upscale8BitsMobile
            SystemID.N64 -> upscale32Bits
            SystemID.GENESIS -> upscale16Bits
            SystemID.SEGACD -> upscale16Bits
            SystemID.NES -> upscale8Bits
            SystemID.SNES -> upscale16Bits
            SystemID.FBNEO -> upscale32Bits
            SystemID.SMS -> upscale8Bits
            SystemID.PSP -> modern
            SystemID.NDS -> upscale32Bits
            SystemID.GG -> upscale8BitsMobile
            SystemID.ATARI2600 -> upscale8Bits
            SystemID.PSX -> upscale32Bits
            SystemID.MAME2003PLUS -> upscale32Bits
            SystemID.ATARI7800 -> upscale8Bits
            SystemID.PC_ENGINE -> upscale16Bits
            SystemID.PC_ENGINE_CD -> upscale16Bits
            SystemID.LYNX -> upscale8BitsMobile
            SystemID.DOS -> upscale32Bits
            SystemID.NGP -> upscale8BitsMobile
            SystemID.NGC -> upscale8BitsMobile
            SystemID.WS -> upscale16BitsMobile
            SystemID.WSC -> upscale16BitsMobile
            SystemID.NINTENDO_3DS -> modern
            SystemID.SEGA_32X -> upscale16Bits
            SystemID.SG1000 -> upscale8BitsMobile
            SystemID.SUPERGRAFX -> upscale16Bits
            SystemID.VB -> upscale16BitsMobile
            SystemID.POKEMINI -> upscale8BitsMobile
            SystemID.VECTREX -> upscale16Bits
            SystemID.DREAMCAST -> modern
            SystemID.SATURN -> upscale32Bits
            SystemID.COLECOVISION -> upscale8Bits
            SystemID.ATARI5200 -> upscale8Bits
            SystemID.THREE_DO -> upscale32Bits
            SystemID.ATARI_JAGUAR -> upscale32Bits
            SystemID.ATARI800 -> upscale8Bits
            SystemID.MSX -> upscale8Bits
            SystemID.MSX2 -> upscale8Bits
            SystemID.GAMECUBE -> modern
            SystemID.WII -> modern
            SystemID.PSVITA -> modern
            SystemID.PS2 -> upscale32Bits
            SystemID.J2ME -> upscale16BitsMobile
        }
    }
}

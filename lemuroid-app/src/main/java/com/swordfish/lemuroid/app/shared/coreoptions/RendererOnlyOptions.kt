package com.swordfish.lemuroid.app.shared.coreoptions

import android.content.Context
import androidx.annotation.StringRes
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.lib.library.CoreID

object RendererOnlyOptions {
    enum class Renderer(
        @StringRes val labelRes: Int,
    ) {
        OPENGL(R.string.core_settings_renderer_name_opengl),
        VULKAN(R.string.core_settings_renderer_name_vulkan),
        SOFTWARE(R.string.core_settings_renderer_name_software),
        GLIDEN64(R.string.core_settings_renderer_name_gliden64),
        ANGRYLION(R.string.core_settings_renderer_name_angrylion),
        PARALLEL(R.string.core_settings_renderer_name_parallel),
    }

    private class CoreRules(
        val resolve: (vulkan: Boolean, valueOf: (String) -> String?) -> Renderer?,
        val options: Map<String, Set<Renderer>>,
    )

    private val HARDWARE = setOf(Renderer.OPENGL, Renderer.VULKAN)
    private val VULKAN_ONLY = setOf(Renderer.VULKAN)
    private val SOFTWARE_ONLY = setOf(Renderer.SOFTWARE)
    private val OPENGL_ONLY = setOf(Renderer.OPENGL)

    private val GLIDEN64_KEYS =
        listOf(
            "43screensize",
            "169screensize",
            "aspect",
            "EnableNativeResFactor",
            "ThreadedRenderer",
            "BilinearMode",
            "HybridFilter",
            "DitheringPattern",
            "DitheringQuantization",
            "RDRAMImageDitheringMode",
            "MultiSampling",
            "FXAA",
            "EnableLODEmulation",
            "EnableFBEmulation",
            "EnableCopyAuxToRDRAM",
            "EnableCopyColorToRDRAM",
            "EnableCopyColorFromRDRAM",
            "EnableCopyDepthToRDRAM",
            "BackgroundMode",
            "EnableHWLighting",
            "CorrectTexrectCoords",
            "EnableInaccurateTextureCoordinates",
            "EnableTexCoordBounds",
            "EnableNativeResTexrects",
            "EnableLegacyBlending",
            "EnableFragmentDepthWrite",
            "EnableN64DepthCompare",
            "EnableShadersStorage",
            "EnableTextureCache",
            "EnableOverscan",
            "OverscanTop",
            "OverscanLeft",
            "OverscanRight",
            "OverscanBottom",
            "MaxHiResTxVramLimit",
            "MaxTxCacheSize",
            "txFilterMode",
            "txEnhancementMode",
            "txFilterIgnoreBG",
            "txHiresEnable",
            "txCacheCompression",
            "txHiresFullAlphaChannel",
            "EnableEnhancedTextureStorage",
            "EnableHiResAltCRC",
            "EnableEnhancedHighResStorage",
            "GLideN64IniBehaviour",
        )

    private val ANGRYLION_KEYS =
        listOf(
            "angrylion-vioverlay",
            "angrylion-sync",
            "angrylion-multithread",
            "angrylion-overscan",
        )

    private val PARALLEL_KEYS =
        listOf(
            "parallel-rdp-synchronous",
            "parallel-rdp-overscan",
            "parallel-rdp-divot-filter",
            "parallel-rdp-gamma-dither",
            "parallel-rdp-vi-aa",
            "parallel-rdp-vi-bilinear",
            "parallel-rdp-dither-filter",
            "parallel-rdp-upscaling",
            "parallel-rdp-super-sampled-read-back",
            "parallel-rdp-super-sampled-read-back-dither",
            "parallel-rdp-downscaling",
            "parallel-rdp-native-texture-lod",
            "parallel-rdp-native-tex-rect",
            "parallel-rdp-deinterlace-method",
        )

    private val SWANSTATION_PGXP_KEYS =
        listOf(
            "swanstation_GPU_PGXPEnable",
            "swanstation_GPU_PGXPCulling",
            "swanstation_GPU_PGXPTextureCorrection",
            "swanstation_GPU_PGXPVertexCache",
            "swanstation_GPU_PGXPCPU",
            "swanstation_GPU_PGXPPreserveProjFP",
            "swanstation_GPU_PGXPTolerance",
            "swanstation_GPU_PGXPColorCorrection",
            "swanstation_GPU_PGXPDepthBuffer",
            "swanstation_GPU_PGXPDepthClearThreshold",
        )

    private val AZAHAR_HARDWARE_KEYS =
        listOf(
            "citra_resolution_factor",
            "citra_use_hw_shader",
            "citra_shaders_accurate_mul",
            "citra_use_disk_shader_cache",
            "citra_texture_filter",
            "citra_texture_sampling",
        )

    private val rules: Map<CoreID, CoreRules> =
        mapOf(
            CoreID.PPSSPP to
                CoreRules(
                    resolve = { vulkan, valueOf ->
                        when {
                            valueOf("ppsspp_software_rendering") == "enabled" -> Renderer.SOFTWARE
                            vulkan -> Renderer.VULKAN
                            else -> Renderer.OPENGL
                        }
                    },
                    options =
                        mapOf(
                            "ppsspp_mulitsample_level" to VULKAN_ONLY,
                            "ppsspp_texture_shader" to VULKAN_ONLY,
                            "ppsspp_vr_mode" to VULKAN_ONLY,
                            "ppsspp_inflight_frames" to HARDWARE,
                        ),
                ),
            CoreID.SWANSTATION to
                CoreRules(
                    resolve = { vulkan, valueOf ->
                        when {
                            vulkan -> Renderer.VULKAN
                            valueOf("swanstation_GPU_Renderer") == "Software" -> Renderer.SOFTWARE
                            else -> Renderer.OPENGL
                        }
                    },
                    options =
                        SWANSTATION_PGXP_KEYS.associateWith { HARDWARE } +
                            mapOf(
                                "swanstation_GPU_TextureFilter" to HARDWARE,
                                "swanstation_GPU_DownsampleMode" to HARDWARE,
                                "swanstation_GPU_ChromaSmoothing24Bit" to HARDWARE,
                                "swanstation_GPU_UseThread" to SOFTWARE_ONLY,
                                "swanstation_TextureReplacements_EnableVRAMWriteReplacements" to VULKAN_ONLY,
                            ),
                ),
            CoreID.MUPEN64_PLUS_NEXT to
                CoreRules(
                    resolve = { vulkan, valueOf ->
                        if (vulkan) {
                            Renderer.PARALLEL
                        } else {
                            when (valueOf("mupen64plus-rdp-plugin")) {
                                "gliden64", "parallel" -> Renderer.GLIDEN64
                                "angrylion" -> Renderer.ANGRYLION
                                else -> null
                            }
                        }
                    },
                    options =
                        GLIDEN64_KEYS.associate { "mupen64plus-$it" to setOf(Renderer.GLIDEN64) } +
                            ANGRYLION_KEYS.associate { "mupen64plus-$it" to setOf(Renderer.ANGRYLION) } +
                            PARALLEL_KEYS.associate { "mupen64plus-$it" to setOf(Renderer.PARALLEL) },
                ),
            CoreID.AZAHAR to
                CoreRules(
                    resolve = { vulkan, valueOf ->
                        when {
                            vulkan -> Renderer.VULKAN
                            valueOf("citra_graphics_api") == "Software" -> Renderer.SOFTWARE
                            else -> Renderer.OPENGL
                        }
                    },
                    options =
                        AZAHAR_HARDWARE_KEYS.associateWith { HARDWARE },
                ),
            CoreID.MELONDS to
                CoreRules(
                    resolve = { _, valueOf ->
                        val mode = valueOf("melonds_render_mode")?.lowercase()
                        when {
                            mode == null -> null
                            mode.contains("software") -> Renderer.SOFTWARE
                            mode.contains("opengl") -> Renderer.OPENGL
                            else -> null
                        }
                    },
                    options =
                        mapOf(
                            "melonds_opengl_filtering" to OPENGL_ONLY,
                            "melonds_opengl_resolution" to OPENGL_ONLY,
                            "melonds_opengl_better_polygons" to OPENGL_ONLY,
                            "melonds_threaded_renderer" to SOFTWARE_ONLY,
                        ),
                ),
        )

    fun lockedOptions(
        coreId: CoreID,
        vulkan: Boolean,
        valueOf: (String) -> String?,
    ): Map<String, Set<Renderer>> {
        val core = rules[coreId] ?: return emptyMap()
        val renderer = core.resolve(vulkan, valueOf) ?: return emptyMap()
        return core.options.filterValues { renderer !in it }
    }

    fun subtitle(
        context: Context,
        renderers: Set<Renderer>,
    ): String {
        val names = renderers.sortedBy { it.ordinal }.joinToString(" / ") { context.getString(it.labelRes) }
        return context.getString(R.string.core_settings_renderer_only, names)
    }
}

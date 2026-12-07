package com.swordfish.lemuroid.lib.overlay

import android.graphics.BitmapFactory
import java.io.File
import java.util.Locale

object RetroArchOverlayParser {
    private val HOTKEY_NAMES =
        setOf(
            "menu_toggle",
            "pause_toggle",
            "pause",
            "fast_forward",
            "toggle_fast_forward",
            "hold_fast_forward",
            "rewind",
            "save_state",
            "load_state",
            "state_slot_increase",
            "state_slot_decrease",
            "shader_next",
            "shader_prev",
            "audio_mute",
            "mute",
            "fps_toggle",
            "disk_next",
            "disk_prev",
            "disk_eject_toggle",
            "screenshot",
            "reset",
            "exit_emulator",
            "toggle_slowmotion",
            "hold_slowmotion",
            "volume_up",
            "volume_down",
        )

    private val BUTTON_ALIASES =
        mapOf(
            "a" to "a",
            "b" to "b",
            "x" to "x",
            "y" to "y",
            "l" to "l",
            "l1" to "l",
            "r" to "r",
            "r1" to "r",
            "l2" to "l2",
            "r2" to "r2",
            "l3" to "l3",
            "r3" to "r3",
            "start" to "start",
            "select" to "select",
            "up" to "up",
            "down" to "down",
            "left" to "left",
            "right" to "right",
        )

    fun parseFile(
        cfgFile: File,
        overlaysRoot: File,
    ): OverlayConfig? {
        if (!cfgFile.exists() || !cfgFile.isFile) return null
        val text = runCatching { cfgFile.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val relativeId =
            runCatching {
                cfgFile.canonicalFile.relativeTo(overlaysRoot.canonicalFile).path.replace('\\', '/')
            }.getOrElse {
                cfgFile.name
            }
        return parseText(
            id = relativeId,
            cfgFile = cfgFile,
            baseDir = cfgFile.parentFile ?: overlaysRoot,
            text = text,
        )
    }

    fun parseText(
        id: String,
        cfgFile: File,
        baseDir: File,
        text: String,
    ): OverlayConfig? {
        val values = parseKeyValueMap(text)
        val overlayCount = values["overlays"]?.toIntOrNull()?.coerceIn(0, 64) ?: return null
        if (overlayCount <= 0) return null

        val globalAutoScale = values["auto_scale"]?.toBooleanLoose() ?: true
        val pages = ArrayList<OverlayPage>(overlayCount)

        for (pageIndex in 0 until overlayCount) {
            val prefix = "overlay${pageIndex}_"
            val name = values["${prefix}name"]?.takeIf { it.isNotBlank() }
            val bgFile = resolveSafeFile(baseDir, values["${prefix}overlay"])
            val fullScreen = values["${prefix}full_screen"]?.toBooleanLoose() ?: false
            val pageNormalized = values["${prefix}normalized"]?.toBooleanLoose() ?: true
            val pageRect = parseRect(values["${prefix}rect"])
            val aspectRatio = values["${prefix}aspect_ratio"]?.toFloatOrNull()?.takeIf { it > 0.05f && it.isFinite() }
            val pageAutoScale = values["${prefix}auto_scale"]?.toBooleanLoose() ?: globalAutoScale
            val pageRangeMod = values["${prefix}range_mod"]?.toFloatOrNull()?.coerceIn(0.1f, 5f) ?: 1f
            val pageAlphaMod = values["${prefix}alpha_mod"]?.toFloatOrNull()?.coerceIn(0f, 5f) ?: 1f
            val descCount = values["${prefix}descs"]?.toIntOrNull()?.coerceIn(0, 256) ?: 0

            val bgDimensions = bgFile?.let { readImageDimensions(it) }
            val backgroundAspectRatio =
                bgDimensions?.let { (w, h) ->
                    if (w > 0 && h > 0) w.toFloat() / h.toFloat() else null
                }

            val descriptors = ArrayList<OverlayDescriptor>(descCount)
            for (descIndex in 0 until descCount) {
                val descPrefix = "${prefix}desc$descIndex"
                val rawDesc = values[descPrefix] ?: continue
                val parts = rawDesc.split(',').map { it.trim() }
                if (parts.size < 6) continue

                val rawAction = parts[0]
                val rawX = parts[1].toFloatOrNull()?.takeIf { it.isFinite() } ?: continue
                val rawY = parts[2].toFloatOrNull()?.takeIf { it.isFinite() } ?: continue
                val shape =
                    if (parts[3].equals("radial", ignoreCase = true)) {
                        OverlayHitboxShape.RADIAL
                    } else {
                        OverlayHitboxShape.RECT
                    }
                val rawRangeX = parts[4].toFloatOrNull()?.takeIf { it.isFinite() } ?: continue
                val rawRangeY = parts[5].toFloatOrNull()?.takeIf { it.isFinite() } ?: continue

                val descNormalized = values["${descPrefix}_normalized"]?.toBooleanLoose() ?: pageNormalized
                val (normX, normY, normRangeX, normRangeY) =
                    if (descNormalized) {
                        Quad(rawX, rawY, rawRangeX, rawRangeY)
                    } else {
                        val imgW = bgDimensions?.first?.toFloat()?.takeIf { it > 0f } ?: 1f
                        val imgH = bgDimensions?.second?.toFloat()?.takeIf { it > 0f } ?: 1f
                        Quad(
                            rawX / imgW,
                            rawY / imgH,
                            rawRangeX / imgW,
                            rawRangeY / imgH,
                        )
                    }

                val nextTarget = values["${descPrefix}_next_target"]?.takeIf { it.isNotBlank() }
                val action = parseAction(rawAction, nextTarget)
                val descImage = resolveSafeFile(baseDir, values["${descPrefix}_overlay"])
                val rangeMod = values["${descPrefix}_range_mod"]?.toFloatOrNull()?.coerceIn(0.1f, 5f) ?: pageRangeMod
                val rangeModExclusive = values["${descPrefix}_range_mod_exclusive"]?.toBooleanLoose() ?: false
                val alphaMod = values["${descPrefix}_alpha_mod"]?.toFloatOrNull()?.coerceIn(0f, 5f) ?: pageAlphaMod
                val movable = values["${descPrefix}_movable"]?.toBooleanLoose() ?: false
                val exclusive = values["${descPrefix}_exclusive"]?.toBooleanLoose() ?: false
                val pct = values["${descPrefix}_pct"]?.toFloatOrNull()?.coerceIn(0.1f, 4f) ?: 1f

                val reachX = values["${descPrefix}_reach_x"]?.toFloatOrNull()?.coerceIn(0f, 5f) ?: 1f
                val reachY = values["${descPrefix}_reach_y"]?.toFloatOrNull()?.coerceIn(0f, 5f) ?: 1f
                val reachUp = values["${descPrefix}_reach_up"]?.toFloatOrNull()?.coerceIn(0f, 5f) ?: reachY
                val reachDown = values["${descPrefix}_reach_down"]?.toFloatOrNull()?.coerceIn(0f, 5f) ?: reachY
                val reachLeft = values["${descPrefix}_reach_left"]?.toFloatOrNull()?.coerceIn(0f, 5f) ?: reachX
                val reachRight = values["${descPrefix}_reach_right"]?.toFloatOrNull()?.coerceIn(0f, 5f) ?: reachX

                descriptors.add(
                    OverlayDescriptor(
                        index = descIndex,
                        rawAction = rawAction,
                        action = action,
                        x = normX,
                        y = normY,
                        shape = shape,
                        rangeX = normRangeX.coerceAtLeast(0f),
                        rangeY = normRangeY.coerceAtLeast(0f),
                        normalized = descNormalized,
                        overlayImageFile = descImage,
                        rangeMod = rangeMod,
                        rangeModExclusive = rangeModExclusive,
                        alphaMod = alphaMod,
                        movable = movable,
                        exclusive = exclusive,
                        reachUp = reachUp,
                        reachDown = reachDown,
                        reachLeft = reachLeft,
                        reachRight = reachRight,
                        nextTarget = nextTarget,
                        pct = pct,
                    ),
                )
            }

            pages.add(
                OverlayPage(
                    index = pageIndex,
                    name = name,
                    backgroundImageFile = bgFile,
                    fullScreen = fullScreen,
                    normalized = pageNormalized,
                    rect = pageRect,
                    aspectRatio = aspectRatio,
                    backgroundAspectRatio = backgroundAspectRatio,
                    autoScale = pageAutoScale,
                    defaultRangeMod = pageRangeMod,
                    defaultAlphaMod = pageAlphaMod,
                    descriptors = descriptors,
                ),
            )
        }

        if (pages.isEmpty() || pages.none { it.hasRenderableContent }) return null
        val explicitViewport = parseExplicitViewport(values, pages.firstOrNull()?.backgroundImageFile)
        val displayName = formatDisplayName(cfgFile.nameWithoutExtension)

        return OverlayConfig(
            id = id,
            displayName = displayName,
            cfgFile = cfgFile,
            pages = pages,
            explicitViewport = explicitViewport,
        )
    }

    private data class Quad(
        val a: Float,
        val b: Float,
        val c: Float,
        val d: Float,
    )

    internal fun parseKeyValueMap(text: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        text.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) return@forEach
            val eqIndex = trimmed.indexOf('=')
            if (eqIndex <= 0) return@forEach
            val key = trimmed.substring(0, eqIndex).trim().lowercase(Locale.US)
            if (key.isEmpty()) return@forEach
            val rawValue = trimmed.substring(eqIndex + 1).trim()
            val parsedValue = stripQuotesAndInlineComment(rawValue)
            result[key] = parsedValue
        }
        return result
    }

    private fun stripQuotesAndInlineComment(raw: String): String {
        if (raw.isEmpty()) return ""
        if (raw.startsWith("\"")) {
            val endQuote = raw.indexOf('"', startIndex = 1)
            if (endQuote > 0) {
                return raw.substring(1, endQuote).trim()
            }
            return raw.removePrefix("\"").trim()
        }
        val hashIndex = raw.indexOf('#')
        val withoutComment = if (hashIndex >= 0) raw.substring(0, hashIndex) else raw
        return withoutComment.trim()
    }

    private fun parseAction(
        rawAction: String,
        nextTarget: String?,
    ): OverlayInputAction {
        val normalized = rawAction.trim().lowercase(Locale.US)
        if (normalized.isEmpty() || normalized == "nul" || normalized == "null") {
            return OverlayInputAction.None
        }
        when (normalized) {
            "dpad_area" -> return OverlayInputAction.DpadArea
            "abxy_area" -> return OverlayInputAction.AbxyArea
            "analog_left" -> return OverlayInputAction.AnalogLeft
            "analog_right" -> return OverlayInputAction.AnalogRight
            "overlay_next" -> return OverlayInputAction.OverlayNext(nextTarget)
        }
        if (normalized in HOTKEY_NAMES) {
            val canonical =
                when (normalized) {
                    "toggle_fast_forward" -> "fast_forward"
                    "mute" -> "audio_mute"
                    "pause" -> "pause_toggle"
                    "disk_eject_toggle" -> "disk_next"
                    else -> normalized
                }
            return OverlayInputAction.Hotkey(canonical)
        }
        val tokens =
            normalized
                .split('|')
                .mapNotNull { token -> BUTTON_ALIASES[token.trim()] }
                .distinct()
        if (tokens.isNotEmpty()) {
            return OverlayInputAction.Buttons(tokens)
        }
        return OverlayInputAction.None
    }

    private fun parseRect(raw: String?): NormalizedRect {
        if (raw.isNullOrBlank()) return NormalizedRect(0f, 0f, 1f, 1f)
        val parts = raw.split(',').mapNotNull { it.trim().toFloatOrNull()?.takeIf(Float::isFinite) }
        if (parts.size < 4) return NormalizedRect(0f, 0f, 1f, 1f)
        val x = parts[0].coerceIn(0f, 1f)
        val y = parts[1].coerceIn(0f, 1f)
        val w = parts[2].coerceIn(0f, 1f - x)
        val h = parts[3].coerceIn(0f, 1f - y)
        return if (w > 0.01f && h > 0.01f) {
            NormalizedRect(x, y, x + w, y + h)
        } else {
            NormalizedRect(0f, 0f, 1f, 1f)
        }
    }

    private fun parseExplicitViewport(
        values: Map<String, String>,
        bgFile: File?,
    ): NormalizedRect? {
        val vx = values["custom_viewport_x"]?.toFloatOrNull()?.takeIf(Float::isFinite) ?: return null
        val vy = values["custom_viewport_y"]?.toFloatOrNull()?.takeIf(Float::isFinite) ?: return null
        val vw = values["custom_viewport_width"]?.toFloatOrNull()?.takeIf(Float::isFinite) ?: return null
        val vh = values["custom_viewport_height"]?.toFloatOrNull()?.takeIf(Float::isFinite) ?: return null
        if (vw <= 0f || vh <= 0f) return null

        val refWidth =
            values["video_fullscreen_x"]?.toFloatOrNull()?.takeIf { it > 0f }
                ?: bgFile?.let { readImageDimensions(it)?.first?.toFloat() }
                ?: if (vx <= 1f && vy <= 1f && vw <= 1f && vh <= 1f) 1f else return null
        val refHeight =
            values["video_fullscreen_y"]?.toFloatOrNull()?.takeIf { it > 0f }
                ?: bgFile?.let { readImageDimensions(it)?.second?.toFloat() }
                ?: if (vx <= 1f && vy <= 1f && vw <= 1f && vh <= 1f) 1f else return null

        val rect =
            NormalizedRect(
                left = (vx / refWidth).coerceIn(0f, 1f),
                top = (vy / refHeight).coerceIn(0f, 1f),
                right = ((vx + vw) / refWidth).coerceIn(0f, 1f),
                bottom = ((vy + vh) / refHeight).coerceIn(0f, 1f),
            )
        return rect.takeIf { it.isValid() }
    }

    internal fun resolveSafeFile(
        baseDir: File,
        rawPath: String?,
    ): File? {
        if (rawPath.isNullOrBlank()) return null
        val sanitized = rawPath.replace('\\', '/').trim()
        if (sanitized.startsWith("/") || sanitized.contains("..")) return null
        val canonicalBase = runCatching { baseDir.canonicalFile }.getOrNull() ?: return null
        val candidate = runCatching { File(canonicalBase, sanitized).canonicalFile }.getOrNull() ?: return null
        val basePath = canonicalBase.path.trimEnd(File.separatorChar) + File.separator
        if (!candidate.path.startsWith(basePath)) return null
        return candidate.takeIf { it.exists() && it.isFile }
    }

    private fun readImageDimensions(file: File): Pair<Int, Int>? {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                opts.outWidth to opts.outHeight
            } else {
                null
            }
        }.getOrNull()
    }

    private fun String.toBooleanLoose(): Boolean {
        return equals("true", ignoreCase = true) || this == "1"
    }

    private fun formatDisplayName(rawName: String): String {
        return rawName
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .split(' ')
            .joinToString(" ") { word ->
                if (word.isEmpty()) {
                    word
                } else {
                    word.replaceFirstChar { it.titlecase(Locale.US) }
                }
            }
            .ifBlank { rawName }
    }
}

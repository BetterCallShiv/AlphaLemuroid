package com.swordfish.lemuroid.lib.storage

import android.net.Uri
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.db.entity.GameDetails
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import timber.log.Timber
import java.io.File

object MediaUriRemapper {
    private val json = Json { ignoreUnknownKeys = true }

    class PrefixMapper(
        private val oldDir: File,
        private val newDir: File,
    ) {
        private val oldPathBases: List<String> =
            listOfNotNull(
                runCatching { oldDir.canonicalPath }.getOrNull()?.trimEnd(File.separatorChar),
                oldDir.absolutePath.trimEnd(File.separatorChar),
            ).distinct()

        private val encodedOldUriPrefixes: List<String> =
            oldPathBases.map { base -> Uri.fromFile(File(base)).toString().trimEnd('/') }.distinct()

        private val rawOldUriPrefixes: List<String> =
            oldPathBases.map { base -> "file://${base.replace(File.separatorChar, '/')}" }
                .filter { it !in encodedOldUriPrefixes }
                .distinct()

        private val newUriBase: String = Uri.fromFile(newDir).toString().trimEnd('/')

        fun remap(uriString: String?): String? = remapIfMatched(uriString) ?: uriString

        fun remapIfMatched(uriString: String?): String? {
            if (uriString.isNullOrBlank()) return null
            val isSlash = uriString.startsWith("/")
            val isFileUri = !isSlash && uriString.startsWith("file:", ignoreCase = true)
            if (!isSlash && !isFileUri) return null

            if (isFileUri) {
                for (prefix in encodedOldUriPrefixes) {
                    if (uriString == prefix) return newUriBase
                    if (uriString.startsWith("$prefix/")) {
                        return "$newUriBase/${uriString.substring(prefix.length + 1)}"
                    }
                }
                for (prefix in rawOldUriPrefixes) {
                    if (uriString == prefix) return newUriBase
                    if (uriString.startsWith("$prefix/")) {
                        val decodedPath = runCatching { Uri.parse(uriString).path }.getOrNull()
                        if (decodedPath != null) {
                            val rawBasePath = prefix.removePrefix("file://")
                            if (decodedPath.startsWith("$rawBasePath/")) {
                                val rel = decodedPath.substring(rawBasePath.length + 1)
                                return Uri.fromFile(File(newDir, rel)).toString()
                            }
                        }
                    }
                }
            } else {
                for (base in oldPathBases) {
                    if (uriString == base) return newUriBase
                    val sep = "$base${File.separatorChar}"
                    if (uriString.startsWith(sep)) {
                        val rel = uriString.substring(sep.length)
                        return Uri.fromFile(File(newDir, rel)).toString()
                    }
                }
            }

            val localPath = extractLocalFilePath(uriString) ?: return null
            val relative = extractRelativePathUnder(localPath, oldDir, oldPathBases) ?: return null
            val remappedFile = if (relative.isEmpty()) newDir else File(newDir, relative)
            return Uri.fromFile(remappedFile).toString()
        }
    }

    fun remapFileUriPrefix(
        uriString: String?,
        oldDir: File,
        newDir: File,
    ): String? {
        if (uriString.isNullOrBlank()) return uriString
        val localPath = extractLocalFilePath(uriString) ?: return uriString
        val relative = extractRelativePathUnder(localPath, oldDir) ?: return uriString
        val remappedFile = if (relative.isEmpty()) newDir else File(newDir, relative)
        return Uri.fromFile(remappedFile).toString()
    }

    private fun remapFileUriPrefix(
        uriString: String,
        oldDir: File,
        newDir: File,
        precomputedOldBases: List<String>,
    ): String {
        val localPath = extractLocalFilePath(uriString) ?: return uriString
        val relative = extractRelativePathUnder(localPath, oldDir, precomputedOldBases) ?: return uriString
        val remappedFile = if (relative.isEmpty()) newDir else File(newDir, relative)
        return Uri.fromFile(remappedFile).toString()
    }

    fun remapRestoredMediaUri(
        uriString: String?,
        targetMediaDir: File,
        onlyIfExistsOnTarget: Boolean = false,
    ): String? {
        if (uriString.isNullOrBlank()) return uriString
        val localPath = extractLocalFilePath(uriString) ?: return uriString

        val normalized = localPath.replace('\\', '/')
        val marker = "/${DirectoriesManager.DIR_MEDIA}/"
        var searchFrom = 0
        var chosenRelative: String? = null
        while (true) {
            val idx = normalized.indexOf(marker, startIndex = searchFrom)
            if (idx < 0) break
            val candidateRel = normalized.substring(idx + marker.length).trimStart('/')
            if (candidateRel.isNotEmpty()) {
                chosenRelative = candidateRel
                if (File(targetMediaDir, candidateRel).exists()) {
                    break
                }
            }
            searchFrom = idx + 1
        }
        val rel = chosenRelative ?: return if (onlyIfExistsOnTarget) null else uriString
        val targetFile = File(targetMediaDir, rel)
        if (onlyIfExistsOnTarget && !targetFile.exists()) {
            return null
        }
        return Uri.fromFile(targetFile).toString()
    }

    fun remapScreenshotsJson(
        screenshotsJson: String?,
        mapper: (String?) -> String?,
    ): String? {
        if (screenshotsJson.isNullOrBlank()) return screenshotsJson
        if (!screenshotsJson.contains("file:", ignoreCase = true) && !screenshotsJson.contains("\"/")) {
            return screenshotsJson
        }
        return runCatching {
            val element = json.parseToJsonElement(screenshotsJson) as? JsonArray ?: return screenshotsJson
            var changed = false
            val remappedItems =
                element.mapNotNull { item ->
                    val primitive = item as? JsonPrimitive
                    if (primitive != null && primitive.isString) {
                        val original = primitive.content
                        val mapped = mapper(original)
                        if (mapped == null) {
                            changed = true
                            null
                        } else {
                            if (mapped != original) changed = true
                            JsonPrimitive(mapped)
                        }
                    } else {
                        item
                    }
                }
            if (changed) json.encodeToString(JsonArray.serializer(), JsonArray(remappedItems)) else screenshotsJson
        }.onFailure {
            Timber.w(it, "Failed remapping screenshotUrlsJson")
        }.getOrDefault(screenshotsJson)
    }

    fun remapGameUrls(
        game: Game,
        oldMediaDir: File?,
        newMediaDir: File,
        oldCustomCoversDir: File?,
        newCustomCoversDir: File,
        onlyIfExistsOnTarget: Boolean = false,
        mediaMapper: PrefixMapper? = null,
        customCoverMapper: PrefixMapper? = null,
    ): Game {
        val mappedCoverFront =
            when {
                mediaMapper != null -> mediaMapper.remap(game.coverFrontUrl)
                oldMediaDir != null -> remapFileUriPrefix(game.coverFrontUrl, oldMediaDir, newMediaDir)
                else -> remapRestoredMediaUri(game.coverFrontUrl, newMediaDir, onlyIfExistsOnTarget)
            }

        val mappedCustomCover =
            when {
                customCoverMapper != null -> customCoverMapper.remap(game.customCoverUri)
                oldCustomCoversDir != null && !game.customCoverUri.isNullOrBlank() -> {
                    val localPath = extractLocalFilePath(game.customCoverUri)
                    val relative = localPath?.let { extractRelativePathUnder(it, oldCustomCoversDir) }
                    if (relative != null) {
                        val remappedFile =
                            if (relative.isEmpty()) newCustomCoversDir else File(newCustomCoversDir, relative)
                        if (onlyIfExistsOnTarget && !remappedFile.exists()) {
                            null
                        } else {
                            Uri.fromFile(remappedFile).toString()
                        }
                    } else {
                        game.customCoverUri
                    }
                }
                else -> game.customCoverUri
            }

        return if (mappedCoverFront == game.coverFrontUrl && mappedCustomCover == game.customCoverUri) {
            game
        } else {
            game.copy(
                coverFrontUrl = mappedCoverFront,
                customCoverUri = mappedCustomCover,
            )
        }
    }

    fun remapGameDetailsUrls(
        details: GameDetails,
        oldMediaDir: File?,
        newMediaDir: File,
        onlyIfExistsOnTarget: Boolean = false,
        mediaMapper: PrefixMapper? = null,
        oldCustomCoversDir: File? = null,
        newCustomCoversDir: File? = null,
        customCoverMapper: PrefixMapper? = null,
    ): GameDetails {
        val mapNonCustomMedia: (String?) -> String? = { value ->
            when {
                mediaMapper != null -> mediaMapper.remap(value)
                oldMediaDir != null -> remapFileUriPrefix(value, oldMediaDir, newMediaDir)
                else -> remapRestoredMediaUri(value, newMediaDir, onlyIfExistsOnTarget)
            }
        }
        val mapper: (String?) -> String? = { value ->
            val remappedCustom = customCoverMapper?.remapIfMatched(value)
            if (remappedCustom != null) {
                remappedCustom
            } else if (oldCustomCoversDir != null && newCustomCoversDir != null && !value.isNullOrBlank()) {
                val localPath = extractLocalFilePath(value)
                val relative = localPath?.let { extractRelativePathUnder(it, oldCustomCoversDir) }
                if (relative != null) {
                    val remappedFile =
                        if (relative.isEmpty()) newCustomCoversDir else File(newCustomCoversDir, relative)
                    if (onlyIfExistsOnTarget && !remappedFile.exists()) {
                        null
                    } else {
                        Uri.fromFile(remappedFile).toString()
                    }
                } else {
                    mapNonCustomMedia(value)
                }
            } else {
                mapNonCustomMedia(value)
            }
        }
        val mappedBanner = mapper(details.bannerUrl)
        val mappedLogo = mapper(details.logoUrl)
        val mappedBoxFront = mapper(details.boxArtFrontUrl)
        val mappedBoxBack = mapper(details.boxArtBackUrl)
        val mappedScreenshots = remapScreenshotsJson(details.screenshotUrlsJson, mapper)
        val mappedVideo = mapper(details.videoUrl)

        return if (
            mappedBanner == details.bannerUrl &&
            mappedLogo == details.logoUrl &&
            mappedBoxFront == details.boxArtFrontUrl &&
            mappedBoxBack == details.boxArtBackUrl &&
            mappedScreenshots == details.screenshotUrlsJson &&
            mappedVideo == details.videoUrl
        ) {
            details
        } else {
            details.copy(
                bannerUrl = mappedBanner,
                logoUrl = mappedLogo,
                boxArtFrontUrl = mappedBoxFront,
                boxArtBackUrl = mappedBoxBack,
                screenshotUrlsJson = mappedScreenshots,
                videoUrl = mappedVideo,
            )
        }
    }

    private fun extractLocalFilePath(uriString: String): String? {
        if (uriString.startsWith("/")) return uriString
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        return if (uri.scheme.equals("file", ignoreCase = true)) uri.path else null
    }

    private fun extractRelativePathUnder(
        filePath: String,
        rootDir: File,
        precomputedOldBases: List<String>? = null,
    ): String? {
        val normalizedFile = runCatching { File(filePath).canonicalPath }.getOrNull() ?: File(filePath).absolutePath
        val candidates =
            precomputedOldBases ?: listOfNotNull(
                runCatching { rootDir.canonicalPath }.getOrNull(),
                rootDir.absolutePath,
            ).distinct()

        for (base in candidates) {
            val cleanBase = base.trimEnd(File.separatorChar)
            if (normalizedFile == cleanBase) {
                return ""
            }
            val prefix = "$cleanBase${File.separatorChar}"
            if (normalizedFile.startsWith(prefix)) {
                return normalizedFile.removePrefix(prefix)
            }
        }
        val lexicalFile = File(filePath).absolutePath.trimEnd(File.separatorChar)
        val lexicalBase = rootDir.absolutePath.trimEnd(File.separatorChar)
        if (lexicalFile == lexicalBase) return ""
        val lexicalPrefix = "$lexicalBase${File.separatorChar}"
        if (lexicalFile.startsWith(lexicalPrefix)) {
            return lexicalFile.removePrefix(lexicalPrefix)
        }
        return null
    }
}

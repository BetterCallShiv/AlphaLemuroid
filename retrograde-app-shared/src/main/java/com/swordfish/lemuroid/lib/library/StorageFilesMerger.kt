package com.swordfish.lemuroid.lib.library

import android.net.Uri
import com.swordfish.lemuroid.common.files.readLines
import com.swordfish.lemuroid.lib.storage.BaseStorageFile
import com.swordfish.lemuroid.lib.storage.GroupedStorageFiles
import com.swordfish.lemuroid.lib.storage.StorageProvider
import com.swordfish.lemuroid.lib.storage.scanner.JavaScanner

object StorageFilesMerger {
    /** Merge files which belong to the same game. This includes bin/cue files and m3u playlists.*/
    fun mergeDataFiles(
        storageProvider: StorageProvider,
        files: List<BaseStorageFile>,
    ): List<GroupedStorageFiles> {
        val allFiles =
            files
                .associateWith { listOf<BaseStorageFile>() }
                .toMutableMap()

        mergeTrackDescriptorFiles(allFiles, "cue") { extractBinFiles(storageProvider, it) }
        removeInvalidTrackPairs(allFiles, "cue") { extractBinFiles(storageProvider, it) }
        mergeTrackDescriptorFiles(allFiles, "gdi") { extractGdiTrackFiles(storageProvider, it) }
        removeInvalidTrackPairs(allFiles, "gdi") { extractGdiTrackFiles(storageProvider, it) }
        mergeCompanionCcdFiles(allFiles)
        mergeCompanionSbiFiles(allFiles)
        mergeCompanionJadFiles(allFiles)
        mergeM3UPlaylists(allFiles, storageProvider)
        removeInvalidM3UPlaylists(allFiles, storageProvider)

        return allFiles.map { GroupedStorageFiles(it.key, it.value) }
    }

    private fun mergeCompanionCcdFiles(
        allFiles: MutableMap<BaseStorageFile, List<BaseStorageFile>>,
    ) {
        val ccdFiles =
            allFiles.keys
                .filter { it.extension.equals("ccd", ignoreCase = true) }
                .toList()

        if (ccdFiles.isEmpty()) return

        ccdFiles.forEach { ccdFile ->
            val targetStem = ccdFile.extensionlessName
            val imgFile =
                allFiles.keys.firstOrNull {
                    it.extension.equals("img", ignoreCase = true) &&
                        it.extensionlessName.equals(targetStem, ignoreCase = true)
                }
            val subFile =
                allFiles.keys.firstOrNull {
                    it.extension.equals("sub", ignoreCase = true) &&
                        it.extensionlessName.equals(targetStem, ignoreCase = true)
                }

            if (imgFile != null) {
                val companions = listOfNotNull(imgFile, subFile)
                allFiles[ccdFile] = allFiles[ccdFile].orEmpty() + companions
                companions.forEach { allFiles.remove(it) }
            } else {
                allFiles.remove(ccdFile)
            }
        }
    }

    private fun mergeCompanionSbiFiles(
        allFiles: MutableMap<BaseStorageFile, List<BaseStorageFile>>,
    ) {
        val sbiFiles =
            allFiles.keys
                .filter { it.extension.equals("sbi", ignoreCase = true) }
                .toList()

        if (sbiFiles.isEmpty()) return

        sbiFiles.forEach { sbiFile ->
            val targetStem = sbiFile.extensionlessName
            val parentEntry =
                allFiles.keys
                    .filter { !it.extension.equals("sbi", ignoreCase = true) }
                    .filter { it.extensionlessName.equals(targetStem, ignoreCase = true) }
                    .minByOrNull { primaryPriority(it.extension) }

            if (parentEntry != null) {
                allFiles[parentEntry] = allFiles[parentEntry].orEmpty() + sbiFile
            }
            allFiles.remove(sbiFile)
        }
    }

    private fun mergeCompanionJadFiles(
        allFiles: MutableMap<BaseStorageFile, List<BaseStorageFile>>,
    ) {
        val jadFiles = allFiles.keys.filter { it.extension.equals(JavaScanner.JAD_EXTENSION, ignoreCase = true) }
        if (jadFiles.isEmpty()) return

        val jarFiles =
            allFiles.keys
                .filter { it.extension.equals(JavaScanner.JAR_EXTENSION, ignoreCase = true) }
                .associateBy { it.extensionlessName.lowercase() }

        jadFiles.forEach { jadFile ->
            jarFiles[jadFile.extensionlessName.lowercase()]?.let { jarFile ->
                allFiles[jarFile] = allFiles[jarFile].orEmpty() + jadFile
            }
            allFiles.remove(jadFile)
        }
    }

    private fun primaryPriority(extension: String): Int =
        when (extension.lowercase()) {
            "m3u" -> 0
            "cue", "ccd" -> 1
            "chd" -> 2
            "pbp" -> 3
            "iso" -> 4
            "bin", "img" -> 5
            else -> 6
        }

    private fun removeInvalidM3UPlaylists(
        allFiles: MutableMap<BaseStorageFile, List<BaseStorageFile>>,
        storageProvider: StorageProvider,
    ) {
        val toBeRemoved = mutableListOf<BaseStorageFile>()

        allFiles.keys
            .asSequence()
            .filter { it.extension.equals("m3u", ignoreCase = true) }
            .forEach { m3uFile ->
                val m3uFiles = extractM3UFiles(storageProvider, m3uFile.uri)
                val filesNames = allFiles[m3uFile]?.map { it.name.lowercase() }?.toSet() ?: emptySet()

                if (m3uFiles.isEmpty() || !filesNames.containsAll(m3uFiles.map { it.lowercase() })) {
                    toBeRemoved.add(m3uFile)
                }
            }

        toBeRemoved.forEach { allFiles.remove(it) }
    }

    private fun mergeM3UPlaylists(
        allFiles: MutableMap<BaseStorageFile, List<BaseStorageFile>>,
        storageProvider: StorageProvider,
    ) {
        val toBeRemoved = mutableListOf<BaseStorageFile>()

        allFiles.keys
            .asSequence()
            .filter { it.extension.equals("m3u", ignoreCase = true) }
            .forEach { m3uFile ->
                val m3uFiles = extractM3UFiles(storageProvider, m3uFile.uri).map { it.lowercase() }.toSet()

                val dataFiles = allFiles.filter { it.key.name.lowercase() in m3uFiles }

                allFiles[m3uFile] = allFiles[m3uFile]!! +
                    dataFiles.flatMap {
                        listOf(it.key) + it.value
                    }
                toBeRemoved.addAll(dataFiles.keys)
            }

        toBeRemoved.forEach { allFiles.remove(it) }
    }

    private fun removeInvalidTrackPairs(
        allFiles: MutableMap<BaseStorageFile, List<BaseStorageFile>>,
        descriptorExtension: String,
        extractTracks: (Uri) -> List<String>,
    ) {
        val toBeRemoved = mutableListOf<BaseStorageFile>()

        allFiles.keys
            .asSequence()
            .filter { it.extension.equals(descriptorExtension, ignoreCase = true) }
            .forEach {
                val requestedFileNames = extractTracks(it.uri).map { name -> name.lowercase() }.toSet()
                val givenFileNames = allFiles[it]?.map { file -> file.name.lowercase() }?.toSet() ?: setOf()

                if (requestedFileNames.isEmpty() || requestedFileNames != givenFileNames) {
                    toBeRemoved.add(it)
                }
            }

        toBeRemoved.forEach { allFiles.remove(it) }
    }

    private fun mergeTrackDescriptorFiles(
        allFiles: MutableMap<BaseStorageFile, List<BaseStorageFile>>,
        descriptorExtension: String,
        extractTracks: (Uri) -> List<String>,
    ) {
        val toBeRemoved = mutableListOf<BaseStorageFile>()

        allFiles.keys
            .asSequence()
            .filter { it.extension.equals(descriptorExtension, ignoreCase = true) }
            .forEach { descriptorFile ->
                val requestedTrackFiles = extractTracks(descriptorFile.uri).map { it.lowercase() }.toSet()

                val trackFiles =
                    allFiles
                        .filter { it.key.name.lowercase() in requestedTrackFiles }

                allFiles[descriptorFile] = (allFiles[descriptorFile] ?: listOf()) +
                    trackFiles.flatMap {
                        listOf(it.key) + it.value
                    }
                toBeRemoved.addAll(trackFiles.keys)
            }

        toBeRemoved.forEach { allFiles.remove(it) }
    }

    private fun extractM3UFiles(
        storageProvider: StorageProvider,
        uri: Uri,
    ): List<String> {
        return runCatching {
            storageProvider.getInputStream(uri)?.readLines()?.let { parseM3ULines(it) } ?: listOf()
        }.getOrDefault(listOf())
    }

    internal fun parseM3ULines(lines: List<String>): List<String> {
        return lines.mapNotNull { rawLine ->
            val trimmed = rawLine.removePrefix("\uFEFF").trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                null
            } else {
                trimmed.substringAfterLast('/').substringAfterLast('\\').takeIf { it.isNotEmpty() }
            }
        }
    }

    private fun extractBinFiles(
        storageProvider: StorageProvider,
        uri: Uri,
    ): List<String> {
        return runCatching {
            storageProvider.getInputStream(uri)?.readLines()?.let { parseCueFileLines(it) } ?: listOf()
        }.getOrDefault(listOf())
    }

    internal fun parseCueFileLines(lines: List<String>): List<String> {
        val regex = Regex("""^\s*FILE\s+(?:"([^"]+)"|(\S+))""", RegexOption.IGNORE_CASE)
        return lines.mapNotNull { line ->
            val cleaned = line.removePrefix("\uFEFF")
            val match = regex.find(cleaned) ?: return@mapNotNull null
            val raw = match.groupValues[1].ifEmpty { match.groupValues[2] }.trim()
            raw.substringAfterLast('/').substringAfterLast('\\').takeIf { it.isNotEmpty() }
        }
    }

    private fun extractGdiTrackFiles(
        storageProvider: StorageProvider,
        uri: Uri,
    ): List<String> {
        return runCatching {
            val regex = Regex("""^\s*\d+\s+\d+\s+\d+\s+\d+\s+(?:"([^"]+)"|(\S+))""")
            storageProvider.getInputStream(uri)?.readLines()
                ?.drop(1)
                ?.mapNotNull { line ->
                    val match = regex.find(line) ?: return@mapNotNull null
                    val raw = match.groupValues[1].ifEmpty { match.groupValues[2] }
                    raw.substringAfterLast('/').substringAfterLast('\\')
                }
                ?: listOf()
        }.getOrDefault(listOf())
    }
}

package com.swordfish.lemuroid.lib.library

import android.net.Uri
import com.swordfish.lemuroid.common.files.readLines
import com.swordfish.lemuroid.lib.storage.BaseStorageFile
import com.swordfish.lemuroid.lib.storage.GroupedStorageFiles
import com.swordfish.lemuroid.lib.storage.StorageProvider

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
        mergeCompanionSbiFiles(allFiles)
        mergeM3UPlaylists(allFiles, storageProvider)
        removeInvalidM3UPlaylists(allFiles, storageProvider)

        return allFiles.map { GroupedStorageFiles(it.key, it.value) }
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

    private fun primaryPriority(extension: String): Int =
        when (extension.lowercase()) {
            "m3u" -> 0
            "cue" -> 1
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
            .filter { it.extension == "m3u" }
            .forEach { m3uFile ->
                val m3uFiles: List<String> =
                    runCatching {
                        storageProvider.getInputStream(m3uFile.uri)?.readLines()
                    }.getOrNull() ?: listOf()

                val filesNames = allFiles[m3uFile]?.map { it.name } ?: listOf()

                if (!filesNames.containsAll(m3uFiles)) {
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
            .filter { it.extension == "m3u" }
            .forEach { m3uFile ->
                val m3uFiles =
                    runCatching {
                        storageProvider.getInputStream(m3uFile.uri)?.readLines()
                    }.getOrNull() ?: listOf()

                val dataFiles = allFiles.filter { it.key.name in m3uFiles }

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
                val requestedFileNames = extractTracks(it.uri).toSet()
                val givenFileNames = allFiles[it]?.map { file -> file.name }?.toSet() ?: setOf()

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
                val requestedTrackFiles = extractTracks(descriptorFile.uri)

                val trackFiles =
                    allFiles
                        .filter { it.key.name in requestedTrackFiles }

                allFiles[descriptorFile] = (allFiles[descriptorFile] ?: listOf()) +
                    trackFiles.flatMap {
                        listOf(it.key) + it.value
                    }
                toBeRemoved.addAll(trackFiles.keys)
            }

        toBeRemoved.forEach { allFiles.remove(it) }
    }

    private fun extractBinFiles(
        storageProvider: StorageProvider,
        uri: Uri,
    ): List<String> {
        return runCatching {
            storageProvider.getInputStream(uri)?.readLines()
                ?.mapNotNull { Regex("FILE \"(.*)\"").find(it)?.groupValues?.get(1) }
                ?: listOf()
        }.getOrDefault(listOf())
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

package com.swordfish.lemuroid.app.shared.vulkan

import com.swordfish.lemuroid.lib.core.assetsmanager.Armsx2AssetsManager
import com.swordfish.lemuroid.lib.library.CoreID
import timber.log.Timber
import java.io.File

object VulkanShaderCacheCleaner {
    fun clearForCore(
        coreId: CoreID,
        systemDirectory: File,
        savesDirectory: File,
    ) {
        when (coreId) {
            CoreID.AZAHAR -> {
                deleteDirectoryIfExists(File(savesDirectory, "Azahar/shaders/vulkan"), coreId)
                deleteDirectoryIfExists(File(savesDirectory, "azahar/shaders/vulkan"), coreId)
                deleteDirectoryIfExists(File(savesDirectory, "Citra/shaders/vulkan"), coreId)
            }
            CoreID.ARMSX2 -> {
                Armsx2AssetsManager.clearPipelineCache(systemDirectory)
                deleteMatchingFiles(File(systemDirectory, "pcsx2/cache"), coreId) { file ->
                    file.name.startsWith("vulkan_shaders", ignoreCase = true)
                }
            }
            CoreID.VITA3K -> {
                listOf(
                    File(systemDirectory, "vita3k/cache"),
                    File(savesDirectory, "vita3k/cache"),
                ).forEach { cacheDir ->
                    deleteDirectoryIfExists(File(cacheDir, "shaders"), coreId)
                    deleteMatchingFiles(cacheDir, coreId) { file ->
                        file.name.contains("pipeline", ignoreCase = true) ||
                            file.name.contains("shader", ignoreCase = true)
                    }
                }
            }
            CoreID.DOLPHIN -> {
                listOf(
                    File(savesDirectory, "User/Cache"),
                    File(savesDirectory, "dolphin-emu/User/Cache"),
                ).forEach { cacheDir ->
                    deleteDirectoryIfExists(File(cacheDir, "Shaders"), coreId)
                    deleteMatchingFiles(cacheDir, coreId) { file ->
                        file.name.startsWith("Vulkan", ignoreCase = true) ||
                            file.name.startsWith("vk-", ignoreCase = true) ||
                            file.name.endsWith(".uidcache", ignoreCase = true)
                    }
                }
            }
            CoreID.PPSSPP -> {
                listOf(
                    File(savesDirectory, "PPSSPP/PSP/SYSTEM/CACHE"),
                    File(savesDirectory, "PSP/SYSTEM/CACHE"),
                ).forEach { cacheDir ->
                    deleteMatchingFiles(cacheDir, coreId) { file ->
                        file.name.endsWith(".vkshadercache", ignoreCase = true) ||
                            file.name.startsWith("vulkan", ignoreCase = true)
                    }
                }
            }
            CoreID.SWANSTATION -> {
                listOf(
                    File(systemDirectory, "swanstation"),
                    File(systemDirectory, "swanstation/cache"),
                    File(savesDirectory, "swanstation"),
                    File(savesDirectory, "swanstation/cache"),
                ).forEach { cacheDir ->
                    deleteMatchingFiles(cacheDir, coreId) { file ->
                        file.name.startsWith("vulkan_", ignoreCase = true)
                    }
                }
            }
            CoreID.FLYCAST -> {
                listOf(
                    File(systemDirectory, "dc"),
                    File(systemDirectory, "dc/data"),
                    File(savesDirectory, "dc"),
                    File(savesDirectory, "dc/data"),
                ).forEach { cacheDir ->
                    deleteMatchingFiles(cacheDir, coreId) { file ->
                        file.name.startsWith("vulkan_pipeline", ignoreCase = true)
                    }
                }
            }
            else -> Unit
        }
    }

    private fun deleteDirectoryIfExists(
        dir: File,
        coreId: CoreID,
    ) {
        if (!dir.exists()) return
        runCatching {
            val deleted = dir.deleteRecursively()
            if (deleted) {
                Timber.i("Cleared %s Vulkan shader cache at %s", coreId.name, dir.absolutePath)
            } else {
                Timber.w("Failed to fully clear %s Vulkan shader cache at %s", coreId.name, dir.absolutePath)
            }
        }.onFailure {
            Timber.w(it, "Failed to clear %s Vulkan shader cache at %s", coreId.name, dir.absolutePath)
        }
    }

    private fun deleteMatchingFiles(
        dir: File,
        coreId: CoreID,
        predicate: (File) -> Boolean,
    ) {
        if (!dir.isDirectory) return
        runCatching {
            dir.listFiles { file -> file.isFile && predicate(file) }
                ?.forEach { file ->
                    if (file.delete()) {
                        Timber.i("Removed %s Vulkan cache file %s", coreId.name, file.name)
                    } else {
                        Timber.w("Failed to remove %s Vulkan cache file %s", coreId.name, file.name)
                    }
                }
        }.onFailure {
            Timber.w(it, "Failed to clear %s Vulkan cache files in %s", coreId.name, dir.absolutePath)
        }
    }
}

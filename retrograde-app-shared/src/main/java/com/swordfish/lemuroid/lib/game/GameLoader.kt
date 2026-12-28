/*
 * GameLoader.kt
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

package com.swordfish.lemuroid.lib.game

import android.content.Context
import android.os.ParcelFileDescriptor
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.cheats.sync.NativeCheatSyncManager
import com.swordfish.lemuroid.lib.core.CoreUpdater
import com.swordfish.lemuroid.lib.core.CoresSelection
import com.swordfish.lemuroid.lib.core.CoreVariable
import com.swordfish.lemuroid.lib.core.CoreVariablesManager
import com.swordfish.lemuroid.lib.core.assetsmanager.Armsx2AssetsManager
import com.swordfish.lemuroid.lib.core.assetsmanager.BlueMSXAssetsManager
import com.swordfish.lemuroid.lib.core.assetsmanager.DolphinAssetsManager
import com.swordfish.lemuroid.lib.core.assetsmanager.PPSSPPAssetsManager
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.LemuroidLibrary
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.db.RetrogradeDatabase
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.migration.DesmumeMigrationHandler
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.saves.JavaGameSaveOwners
import com.swordfish.lemuroid.lib.saves.JavaGameSavePrograms
import com.swordfish.lemuroid.lib.saves.Ps2MemoryCards
import com.swordfish.lemuroid.lib.saves.SaveState
import com.swordfish.lemuroid.lib.saves.SavesCoherencyEngine
import com.swordfish.lemuroid.lib.saves.SavesManager
import com.swordfish.lemuroid.lib.saves.StatesManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.lemuroid.lib.storage.local.ArchivedGameIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import timber.log.Timber
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

class GameLoader(
    private val lemuroidLibrary: LemuroidLibrary,
    private val statesManager: StatesManager,
    private val savesManager: SavesManager,
    private val coreVariablesManager: CoreVariablesManager,
    private val retrogradeDatabase: RetrogradeDatabase,
    private val savesCoherencyEngine: SavesCoherencyEngine,
    private val directoriesManager: DirectoriesManager,
    private val biosManager: BiosManager,
    private val desmumeMigrationHandler: DesmumeMigrationHandler,
    private val coreUpdater: CoreUpdater,
) {
    sealed class LoadingState {
        object LoadingCore : LoadingState()

        object LoadingGame : LoadingState()

        class Ready(val gameData: GameData) : LoadingState()
    }

    fun load(
        appContext: Context,
        game: Game,
        loadSave: Boolean,
        systemCoreConfig: SystemCoreConfig,
        directLoad: Boolean,
    ): Flow<LoadingState> =
        flow {
            try {
                emit(LoadingState.LoadingCore)

                val system = GameSystem.findById(game.systemId)

                if (!isArchitectureSupported(systemCoreConfig)) {
                    throw GameLoaderException(GameLoaderError.UnsupportedArchitecture)
                }

                val coreLibrary =
                    runCatching {
                        val existing = resolveCoreLibrary(appContext, systemCoreConfig.coreID)
                        if (existing != null) {
                            existing.absolutePath
                        } else {
                            val downloadResult = coreUpdater.downloadCores(appContext, listOf(systemCoreConfig.coreID))
                            if (downloadResult.hasFailures) {
                                val failure = downloadResult.failures.first()
                                throw java.io.IOException("Failed downloading ${failure.coreID.coreName} (${failure.error}): ${failure.message}")
                            }
                            resolveCoreLibrary(appContext, systemCoreConfig.coreID)!!.absolutePath
                        }
                    }.getOrElse {
                        Timber.e(it, "Failed to resolve or download core ${systemCoreConfig.coreID}")
                        throw GameLoaderException(GameLoaderError.LoadCore)
                    }

                emit(LoadingState.LoadingGame)

                val missingBiosFiles = biosManager.getMissingBiosFiles(systemCoreConfig, game)
                if (missingBiosFiles.isNotEmpty()) {
                    throw GameLoaderException(GameLoaderError.MissingBiosFiles(missingBiosFiles))
                }

                biosManager.getMissingInstallSpace(systemCoreConfig)?.let { (required, available) ->
                    throw GameLoaderException(GameLoaderError.NotEnoughSpace(required, available))
                }

                val dataFiles = retrogradeDatabase.dataFileDao().selectDataFilesForGame(game.id)

                val gameFiles =
                    runCatching {
                        val useVFS = systemCoreConfig.supportsLibretroVFS && directLoad
                        val romFiles = lemuroidLibrary.getGameFiles(game, dataFiles, useVFS)
                        when (systemCoreConfig.coreID) {
                            CoreID.ARMSX2 -> Ps2DiscFiles.resolve(romFiles)
                            CoreID.NANO_J2ME -> JavaGameFiles.resolve(romFiles)
                            else -> romFiles
                        }
                    }.getOrElse { throw it }

                if (gameFiles is RomFiles.Standard) {
                    ArchivedGameIcons.remember(appContext, game, gameFiles.files)
                }

                var handedOffToView = false
                try {
                    val is3dsCore =
                        systemCoreConfig.coreID == CoreID.CITRA || systemCoreConfig.coreID == CoreID.AZAHAR
                    if (systemCoreConfig.coreID == CoreID.CITRA && isAzaharOnly3dsFormat(game, gameFiles)) {
                        throw GameLoaderException(GameLoaderError.AzaharRequired)
                    }
                    if (is3dsCore && isEncrypted3dsRom(gameFiles)) {
                        throw GameLoaderException(GameLoaderError.Encrypted3dsRom)
                    }

                    val saveRAM =
                        runCatching {
                            val data = savesManager.getSaveRAM(game, systemCoreConfig)
                            desmumeMigrationHandler.resolveSaveData(game, systemCoreConfig.coreID, data)
                        }.getOrElse { throw GameLoaderException(GameLoaderError.Saves) }
                    val saveRAMData = saveRAM.data
                    val rtcData = runCatching { savesManager.getRTC(game) }.getOrNull()

                    val javaSaveTimestamp =
                        if (systemCoreConfig.coreID == CoreID.NANO_J2ME) {
                            JavaGameSavePrograms.remember(appContext, game)
                            JavaGameSaveOwners.startSession(
                                SharedPreferencesHelper.getSharedPreferences(appContext),
                                directoriesManager.getSavesDirectory(),
                                game,
                            )
                        } else {
                            null
                        }

                    val quickSaveData =
                        runCatching {
                            val shouldDiscardSave =
                                !savesCoherencyEngine.shouldDiscardAutoSaveState(
                                    game,
                                    systemCoreConfig.coreID,
                                    saveRAM.timestampOverride ?: javaSaveTimestamp,
                                )

                            if (systemCoreConfig.autoSaveSupported && loadSave && shouldDiscardSave) {
                                statesManager.getAutoSave(game, systemCoreConfig.coreID)
                            } else {
                                null
                            }
                        }.getOrElse { throw GameLoaderException(GameLoaderError.Saves) }

                    val ps2BiosName =
                        if (systemCoreConfig.coreID == CoreID.ARMSX2) biosManager.findPs2BiosName(game) else null
                    val javaScreenSize =
                        if (systemCoreConfig.coreID == CoreID.NANO_J2ME) {
                            JavaGameFiles.detectScreenSize(game, gameFiles)
                        } else {
                            null
                        }
                    var coreVariables =
                        coreVariablesManager.getOptionsForCore(system.id, systemCoreConfig, gameId = game.id)
                            .plus(listOfNotNull(ps2BiosName?.let { CoreVariable("armsx2_bios", it) }))
                            .let { JavaGameFiles.withSessionValues(it, javaScreenSize, game.javaGameNumber) }
                            .toTypedArray()

                    val systemDirectory = directoriesManager.getSystemDirectory()
                    val savesDirectory = directoriesManager.getSavesDirectory()

                    if (is3dsCore) {
                        seed3dsUserData(savesDirectory, systemCoreConfig.coreID)
                        val cheats = retrogradeDatabase.cheatDao().getCheatsForGameSync(game.id)
                        val hardcoreActive = NativeCheatSyncManager.isRetroAchievementsHardcoreActive(appContext)
                        val syncResult =
                            NativeCheatSyncManager.syncForGame(
                                context = appContext,
                                game = game,
                                coreId = systemCoreConfig.coreID,
                                systemDir = systemDirectory,
                                savesDir = savesDirectory,
                                cheats = cheats,
                                hardcoreActive = hardcoreActive,
                                dataFiles = dataFiles,
                                romFiles = gameFiles,
                            )
                        coreVariables = NativeCheatSyncManager.mergeCoreVariables(coreVariables, syncResult.extraCoreVariables)
                    }

                    if (systemCoreConfig.coreID == CoreID.BLUEMSX) {
                        BlueMSXAssetsManager.ensureInstalled(appContext, systemDirectory)
                    }

                    if (systemCoreConfig.coreID == CoreID.DOLPHIN) {
                        DolphinAssetsManager.ensureInstalled(appContext, systemDirectory)
                        val cheats = retrogradeDatabase.cheatDao().getCheatsForGameSync(game.id)
                        val hardcoreActive = NativeCheatSyncManager.isRetroAchievementsHardcoreActive(appContext)
                        val syncResult =
                            NativeCheatSyncManager.syncForGame(
                                context = appContext,
                                game = game,
                                coreId = systemCoreConfig.coreID,
                                systemDir = systemDirectory,
                                savesDir = savesDirectory,
                                cheats = cheats,
                                hardcoreActive = hardcoreActive,
                                dataFiles = dataFiles,
                                romFiles = gameFiles,
                            )
                        coreVariables = NativeCheatSyncManager.mergeCoreVariables(coreVariables, syncResult.extraCoreVariables)
                    }

                    if (systemCoreConfig.coreID == CoreID.ARMSX2) {
                        Armsx2AssetsManager.ensureInstalled(appContext, systemDirectory)
                        Armsx2AssetsManager.hideCoreNotices(systemDirectory)
                        runCatching {
                            Ps2MemoryCards.insertCard(appContext, systemDirectory, game)
                        }.getOrElse {
                            Timber.e(it, "Failed to insert the PS2 memory card")
                            throw GameLoaderException(GameLoaderError.Saves)
                        }
                        val cheats = retrogradeDatabase.cheatDao().getCheatsForGameSync(game.id)
                        val hardcoreActive = NativeCheatSyncManager.isRetroAchievementsHardcoreActive(appContext)
                        val syncResult =
                            NativeCheatSyncManager.syncForGame(
                                context = appContext,
                                game = game,
                                coreId = systemCoreConfig.coreID,
                                systemDir = systemDirectory,
                                savesDir = savesDirectory,
                                cheats = cheats,
                                hardcoreActive = hardcoreActive,
                                dataFiles = dataFiles,
                                romFiles = gameFiles,
                            )
                        coreVariables = NativeCheatSyncManager.mergeCoreVariables(coreVariables, syncResult.extraCoreVariables)
                    }

                    if (systemCoreConfig.coreID == CoreID.PPSSPP) {
                        PPSSPPAssetsManager.ensureMemoryStickDirectories(savesDirectory)
                        val installed = PPSSPPAssetsManager.ensureInstalled(appContext, systemDirectory)
                        if (!installed) {
                            runCatching {
                                coreUpdater.downloadCores(appContext, listOf(CoreID.PPSSPP))
                            }.onFailure {
                                Timber.w(it, "Failed fallback download of PPSSPP assets")
                            }
                        }
                    }

                    val readyState =
                        LoadingState.Ready(
                            GameData(
                                game,
                                coreLibrary,
                                gameFiles,
                                quickSaveData,
                                saveRAMData,
                                coreVariables,
                                systemDirectory,
                                savesDirectory,
                                rtcData,
                                javaScreenSize,
                            ),
                        )
                    emit(readyState)
                    handedOffToView = true
                } finally {
                    if (!handedOffToView) {
                        closeVirtualFiles(gameFiles)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GameLoaderException) {
                Timber.e(e, "Error while preparing game")
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Error while preparing game")
                throw GameLoaderException(GameLoaderError.Generic)
            }
        }

    private fun seed3dsUserData(
        savesDirectory: File,
        targetCoreID: CoreID,
    ) {
        val toAzahar = targetCoreID == CoreID.AZAHAR
        val sourceRoot = File(savesDirectory, if (toAzahar) CITRA_USER_DIR else AZAHAR_USER_DIR)
        val targetRoot = File(savesDirectory, if (toAzahar) AZAHAR_USER_DIR else CITRA_USER_DIR)
        if (!sourceRoot.isDirectory) return
        runCatching {
            for (subdirectory in THREE_DS_USER_SUBDIRS) {
                val sourceDir = File(sourceRoot, subdirectory)
                if (!sourceDir.isDirectory) continue
                val targetDir = File(targetRoot, subdirectory)
                sourceDir.walkTopDown()
                    .filter { it.isFile }
                    .forEach { sourceFile ->
                        val targetFile = File(targetDir, sourceFile.relativeTo(sourceDir).path)
                        if (!targetFile.exists()) {
                            sourceFile.copyTo(targetFile)
                        }
                    }
            }
        }.onFailure {
            Timber.w(it, "Failed to seed 3DS user data for $targetCoreID")
        }
    }

    private fun isArchitectureSupported(systemCoreConfig: SystemCoreConfig): Boolean {
        return CoresSelection.isCoreConfigSupportedOnDevice(systemCoreConfig)
    }

    private suspend fun resolveCoreLibrary(
        context: Context,
        coreID: CoreID,
    ): File? {
        return CoreUpdater.resolveActiveLibrary(context, directoriesManager, coreID)
    }

    private fun isAzaharOnly3dsFormat(
        game: Game,
        romFiles: RomFiles,
    ): Boolean {
        val gameExt = game.fileName.substringAfterLast('.', "").lowercase()
        val resolvedExt =
            when (romFiles) {
                is RomFiles.Standard -> romFiles.files.firstOrNull()?.extension?.lowercase()
                is RomFiles.Virtual -> romFiles.files.firstOrNull()?.filePath?.substringAfterLast('.', "")?.lowercase()
            }
        return gameExt in AZAHAR_ONLY_3DS_EXTENSIONS || resolvedExt in AZAHAR_ONLY_3DS_EXTENSIONS
    }

    private fun isEncrypted3dsRom(romFiles: RomFiles): Boolean {
        return runCatching {
            when (romFiles) {
                is RomFiles.Standard -> {
                    val file = romFiles.files.firstOrNull() ?: return false
                    RandomAccessFile(file, "r").channel.use { ch ->
                        isEncrypted3dsChannel { offset, size -> readExact(ch, offset, size) }
                    }
                }
                is RomFiles.Virtual -> {
                    val entry = romFiles.files.firstOrNull() ?: return false
                    ParcelFileDescriptor.dup(entry.fd.fileDescriptor).use { dup ->
                        ParcelFileDescriptor.AutoCloseInputStream(dup).channel.use { ch ->
                            isEncrypted3dsChannel { offset, size -> readExact(ch, offset, size) }
                        }
                    }
                }
            }
        }.getOrDefault(false)
    }

    private fun readExact(
        channel: FileChannel,
        offset: Long,
        size: Int,
    ): ByteArray? {
        if (offset < 0 || size <= 0) return null
        val fileSize = channel.size()
        if (offset + size > fileSize) return null
        val buf = ByteBuffer.allocate(size)
        var pos = offset
        while (buf.hasRemaining()) {
            val read = channel.read(buf, pos)
            if (read <= 0) return null
            pos += read
        }
        return buf.array()
    }

    internal companion object {
        private const val MAGIC_OFFSET = 0x100L
        private const val NCSD_PART0_OFFSET = 0x20
        private const val NCCH_FLAG7_REL_OFFSET = 0x8F
        private const val NCCH_NO_CRYPTO_FLAG = 0x04
        private const val MEDIA_UNIT_BYTES = 0x200L
        private const val CITRA_USER_DIR = "Citra"
        private const val AZAHAR_USER_DIR = "Azahar"
        private val AZAHAR_ONLY_3DS_EXTENSIONS = setOf("zcci", "zcxi", "z3dsx", "bcci", "bcxi")
        private val THREE_DS_USER_SUBDIRS = listOf("sdmc", "nand", "sysdata")

        internal fun isEncrypted3dsChannel(readAt: (offset: Long, size: Int) -> ByteArray?): Boolean {
            val header = readAt(MAGIC_OFFSET, 0x90) ?: return false
            val magic = String(header, 0, 4, Charsets.US_ASCII)
            val ncchHeader =
                when (magic) {
                    "NCCH" -> header
                    "NCSD" -> {
                        val part0Units =
                            ByteBuffer.wrap(header, NCSD_PART0_OFFSET, 4)
                                .order(ByteOrder.LITTLE_ENDIAN)
                                .int
                                .toLong() and 0xFFFFFFFFL
                        val ncchOffset = part0Units * MEDIA_UNIT_BYTES + MAGIC_OFFSET
                        val partHeader = readAt(ncchOffset, 0x90) ?: return false
                        if (String(partHeader, 0, 4, Charsets.US_ASCII) != "NCCH") return false
                        partHeader
                    }
                    else -> return false
                }
            val flag7 = ncchHeader[NCCH_FLAG7_REL_OFFSET].toInt() and 0xFF
            return (flag7 and NCCH_NO_CRYPTO_FLAG) == 0
        }
    }

    private fun closeVirtualFiles(gameFiles: RomFiles) {
        if (gameFiles is RomFiles.Virtual) {
            gameFiles.files.forEach { entry -> runCatching { entry.fd.close() } }
        }
    }

    @Suppress("ArrayInDataClass")
    data class GameData(
        val game: Game,
        val coreLibrary: String,
        val gameFiles: RomFiles,
        val quickSaveData: SaveState?,
        val saveRAMData: ByteArray?,
        val coreVariables: Array<CoreVariable>,
        val systemDirectory: File,
        val savesDirectory: File,
        val rtcData: ByteArray? = null,
        val javaScreenSize: String? = null,
    )
}

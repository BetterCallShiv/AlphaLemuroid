package com.swordfish.lemuroid.lib.game

import android.net.Uri
import com.swordfish.lemuroid.lib.core.CoreVariable
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.RomFiles
import com.swordfish.lemuroid.lib.storage.local.DocumentFileParser
import com.swordfish.lemuroid.lib.storage.scanner.JavaScanner
import com.swordfish.lemuroid.lib.storage.scanner.JavaScreenSize
import timber.log.Timber
import java.io.File
import java.io.FileInputStream

object JavaGameFiles {
    const val SCREEN_KEY = "nano_j2me_screen"
    private const val MIDLET_KEY = "nano_j2me_midlet"
    private const val SCREEN_AUTO = "auto"

    internal fun resolve(romFiles: RomFiles): RomFiles {
        if (romFiles !is RomFiles.Standard) return romFiles
        val jar = romFiles.files.firstOrNull() ?: return romFiles
        val jad =
            romFiles.files.drop(1).firstOrNull { file ->
                file.extension.equals(JavaScanner.JAD_EXTENSION, ignoreCase = true) &&
                    runCatching { JavaScanner.isDescriptorOf(file, jar, Uri::decode) }
                        .onFailure { Timber.w(it, "Failed reading Java descriptor: %s", file.name) }
                        .getOrDefault(false)
            } ?: return romFiles
        Timber.i("Starting %s with its descriptor %s", jar.name, jad.name)
        return RomFiles.Standard(listOf(jad) + romFiles.files.filter { it != jad })
    }

    internal fun detectScreenSize(
        game: Game,
        romFiles: RomFiles,
    ): String? {
        val jar =
            (romFiles as? RomFiles.Standard)
                ?.files
                ?.firstOrNull { it.extension.equals(JavaScanner.JAR_EXTENSION, ignoreCase = true) }
                ?: return null
        val path = DocumentFileParser.javaGamePath(Uri.parse(game.fileUri), game.fileName)
        return runCatching { FileInputStream(jar).use { JavaScreenSize.detect(it.channel, path) } }
            .onSuccess { Timber.i("Detected screen size of %s: %s", game.fileName, it) }
            .onFailure { Timber.w(it, "Failed detecting the screen size of %s", game.fileName) }
            .getOrNull()
    }

    fun withSessionValues(
        variables: List<CoreVariable>,
        screenSize: String?,
        gameNumber: Int,
    ): List<CoreVariable> =
        if (screenSize == null && gameNumber <= 1) {
            variables
        } else {
            variables.map {
                when {
                    screenSize != null && it.key == SCREEN_KEY && it.value == SCREEN_AUTO ->
                        CoreVariable(SCREEN_KEY, screenSize)
                    gameNumber > 1 && it.key == MIDLET_KEY -> CoreVariable(MIDLET_KEY, gameNumber.toString())
                    else -> it
                }
            }
        }
}

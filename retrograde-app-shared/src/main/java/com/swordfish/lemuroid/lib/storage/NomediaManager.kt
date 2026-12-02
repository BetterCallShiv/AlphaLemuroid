package com.swordfish.lemuroid.lib.storage

import android.content.Context
import android.media.MediaScannerConnection
import timber.log.Timber
import java.io.File

object NomediaManager {
    const val NOMEDIA_FILE_NAME = ".nomedia"

    fun isNomediaFile(file: File): Boolean = file.name == NOMEDIA_FILE_NAME

    fun ensureNomediaInDirectory(directory: File): Boolean {
        return runCatching {
            if (!directory.exists() && !directory.mkdirs()) {
                return false
            }
            if (!directory.isDirectory) return false
            val nomediaFile = File(directory, NOMEDIA_FILE_NAME)
            if (nomediaFile.exists()) {
                false
            } else {
                nomediaFile.createNewFile()
            }
        }.onFailure {
            Timber.w(it, "Failed creating .nomedia in ${directory.absolutePath}")
        }.getOrDefault(false)
    }

    fun ensureAllProtectedNomedia(
        context: Context,
        forceMediaScan: Boolean = false,
    ) {
        val directoriesManager = DirectoriesManager(context)
        val managed = directoriesManager.getActiveManagedDirectories()
        val protectedDirs = buildList {
            managed.root?.let { add(it) }
            add(managed.systemDir)
            add(managed.savesDir)
            add(managed.statesDir)
            add(managed.statePreviewsDir)
            add(managed.mediaDir)
            add(managed.customCoversDir)
            add(File(context.filesDir, "archived-covers"))
            add(context.cacheDir)
            add(File(context.cacheDir, "image_cache"))
        }

        val pathsToScan = linkedSetOf<String>()
        protectedDirs.forEach { dir ->
            val created = ensureNomediaInDirectory(dir)
            if (created || (forceMediaScan && dir.exists())) {
                pathsToScan.add(dir.absolutePath)
                val marker = File(dir, NOMEDIA_FILE_NAME)
                if (marker.exists()) {
                    pathsToScan.add(marker.absolutePath)
                }
            }
        }

        if (pathsToScan.isNotEmpty()) {
            scanPaths(context, pathsToScan)
        }
    }

    fun scanPaths(
        context: Context,
        paths: Collection<String>,
    ) {
        if (paths.isEmpty()) return
        runCatching {
            MediaScannerConnection.scanFile(
                context.applicationContext,
                paths.toTypedArray(),
                null,
                null,
            )
        }.onFailure {
            Timber.w(it, "Failed triggering MediaScannerConnection for .nomedia cleanup")
        }
    }
}

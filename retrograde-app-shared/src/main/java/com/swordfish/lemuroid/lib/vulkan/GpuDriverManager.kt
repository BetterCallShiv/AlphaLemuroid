package com.swordfish.lemuroid.lib.vulkan

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

class GpuDriverManager(
    private val internalFilesDir: File,
    private val internalCacheDir: File,
    private val nativeLibraryDirProvider: () -> String,
    private val contentResolverProvider: (() -> android.content.ContentResolver)? = null,
    private val deviceSdkInt: Int = Build.VERSION.SDK_INT,
) {
    constructor(context: Context) : this(
        internalFilesDir = context.applicationContext.filesDir,
        internalCacheDir = context.applicationContext.cacheDir,
        nativeLibraryDirProvider = { context.applicationContext.applicationInfo?.nativeLibraryDir.orEmpty() },
        contentResolverProvider = { context.applicationContext.contentResolver },
        deviceSdkInt = Build.VERSION.SDK_INT,
    )

    private val rootDir: File
        get() = File(internalFilesDir, ROOT_DIR_NAME)

    private val installedRootDir: File
        get() = File(rootDir, INSTALLED_DIR_NAME)

    private val fileRedirectRootDir: File
        get() = File(rootDir, FILE_REDIRECT_DIR_NAME)

    private val tmpLibDir: File
        get() = File(internalCacheDir, TMP_LIB_DIR_NAME)

    private val catalogFile: File
        get() = File(rootDir, CATALOG_FILE_NAME)

    fun listDrivers(): List<InstalledGpuDriver> {
        val catalog = readCatalog()
        val drivers =
            if (catalog != null && catalog.all { isDriverInstalledOnDisk(it) }) {
                catalog
            } else {
                withCatalogLock { repairCatalogLocked() }
            }
        return drivers.sortedByDescending { it.importedAtMs }
    }

    fun findDriver(id: String?): InstalledGpuDriver? {
        if (id.isNullOrBlank() || id == GameProfileConfig.GPU_DRIVER_SYSTEM) return null
        return listDrivers().firstOrNull { it.id == id }
    }

    fun importDriverZip(uri: Uri): GpuDriverImportResult {
        val resolver = contentResolverProvider?.invoke()
            ?: return GpuDriverImportResult.IoError("ContentResolver unavailable")
        return try {
            resolver.openInputStream(uri)?.use { stream ->
                importDriverStream(stream)
            } ?: GpuDriverImportResult.IoError("Unable to open selected file")
        } catch (e: Exception) {
            GpuDriverImportResult.IoError(e.message ?: "Failed to read selected file")
        }
    }

    fun importDriverStream(inputStream: InputStream): GpuDriverImportResult {
        val stagingDir = File(internalCacheDir, "gpu_driver_import_${UUID.randomUUID()}")
        try {
            if (!stagingDir.mkdirs() && !stagingDir.isDirectory) {
                return GpuDriverImportResult.IoError("Unable to create temporary import directory")
            }

            val extractionError = extractZipSafely(inputStream, stagingDir)
            if (extractionError != null) {
                return extractionError
            }

            val metaFile = locateMetaJson(stagingDir)
                ?: return GpuDriverImportResult.InvalidArchive("Missing or ambiguous meta.json in archive")

            val meta =
                try {
                    JSON.decodeFromString(AdrenoToolsMeta.serializer(), metaFile.readText(Charsets.UTF_8))
                } catch (e: Exception) {
                    return GpuDriverImportResult.InvalidArchive("Invalid meta.json: ${e.message ?: "parse error"}")
                }

            if (meta.schemaVersion != EXPECTED_SCHEMA_VERSION) {
                return GpuDriverImportResult.InvalidArchive(
                    "Unsupported meta.json schemaVersion=${meta.schemaVersion} (expected $EXPECTED_SCHEMA_VERSION)",
                )
            }
            if (meta.name.isBlank()) {
                return GpuDriverImportResult.InvalidArchive("meta.json is missing driver name")
            }
            if (!isSafeLibraryFileName(meta.libraryName)) {
                return GpuDriverImportResult.InvalidArchive("meta.json has invalid libraryName: ${meta.libraryName}")
            }
            if (meta.minApi > deviceSdkInt) {
                return GpuDriverImportResult.UnsupportedApi(minApi = meta.minApi, deviceApi = deviceSdkInt)
            }

            val metaDir = metaFile.parentFile ?: stagingDir
            val primaryLib = File(metaDir, meta.libraryName)
            val metaDirCanonical = metaDir.canonicalFile
            if (!primaryLib.isFile || primaryLib.canonicalFile.parentFile != metaDirCanonical) {
                return GpuDriverImportResult.InvalidArchive("Driver library '${meta.libraryName}' not found in archive")
            }

            val binaryError = validateArm64SharedObject(primaryLib)
            if (binaryError != null) {
                return GpuDriverImportResult.UnsupportedBinary(binaryError)
            }

            val sha256 = computeSha256(primaryLib)

            withCatalogLock {
                val existingCatalog = readCatalogLocked()
                val duplicate = existingCatalog.firstOrNull { it.sha256 == sha256 && isDriverInstalledOnDisk(it) }
                if (duplicate != null) {
                    return GpuDriverImportResult.Duplicate(duplicate)
                }

                val id = buildDriverId(meta.name, sha256, existingCatalog.map { it.id }.toSet())
                val installDir = File(installedRootDir, id)
                if (installDir.exists()) {
                    installDir.deleteRecursively()
                }
                if (!installDir.mkdirs() && !installDir.isDirectory) {
                    return GpuDriverImportResult.IoError("Unable to create driver directory")
                }

                val filesToInstall =
                    buildList {
                        add(metaFile)
                        add(primaryLib)
                        metaDir.listFiles()
                            ?.filter { file ->
                                file.isFile &&
                                    file.name != metaFile.name &&
                                    file.name != primaryLib.name &&
                                    isCompanionSharedLibrary(file.name)
                            }
                            ?.forEach { add(it) }
                    }

                for (src in filesToInstall) {
                    val dst = File(installDir, src.name)
                    src.copyTo(dst, overwrite = true)
                    dst.setReadable(true, false)
                    if (src.name == primaryLib.name || isCompanionSharedLibrary(src.name)) {
                        dst.setExecutable(true, false)
                    }
                }
                ensureDirTraversable(rootDir)
                ensureDirTraversable(installedRootDir)
                ensureDirTraversable(installDir)

                val installed = createDriver(meta, id, sha256, System.currentTimeMillis())
                val updated = existingCatalog.filter { isDriverInstalledOnDisk(it) && it.id != id } + installed
                writeCatalogLocked(updated)
                return GpuDriverImportResult.Success(installed)
            }
        } catch (e: Exception) {
            return GpuDriverImportResult.IoError(e.message ?: "Failed to import GPU driver")
        } finally {
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    fun deleteDriver(
        id: String,
        prefs: SharedPreferences? = null,
        globalGpuDriverKey: String? = null,
    ): Boolean {
        withCatalogLock {
            val existing = readCatalogLocked()
            val target = existing.firstOrNull { it.id == id }
            if (target != null) {
                runCatching { File(installedRootDir, target.installDirName).deleteRecursively() }
            }
            runCatching { File(installedRootDir, id).deleteRecursively() }
            runCatching { File(fileRedirectRootDir, id).deleteRecursively() }
            val updated = existing.filterNot { it.id == id }
            writeCatalogLocked(updated)
            if (prefs != null && !globalGpuDriverKey.isNullOrBlank()) {
                GameProfileConfig.clearGpuDriverOverridesMatching(prefs, globalGpuDriverKey, id)
            }
            return target != null
        }
    }

    fun updateTestResult(
        id: String,
        status: GpuDriverTestStatus,
        apiVersion: Int = 0,
        driverName: String = "",
        driverInfo: String = "",
        failureReason: String = "",
    ): InstalledGpuDriver? {
        withCatalogLock {
            val catalog = readCatalogLocked()
            var updatedDriver: InstalledGpuDriver? = null
            val next =
                catalog.map { driver ->
                    if (driver.id == id) {
                        driver.copy(
                            testStatus = status,
                            testedApiVersion = apiVersion,
                            testedDriverName = driverName,
                            testedDriverInfo = driverInfo,
                            testedFailureReason = failureReason,
                        ).also { updatedDriver = it }
                    } else {
                        driver
                    }
                }
            if (updatedDriver != null) {
                writeCatalogLocked(next)
            }
            return updatedDriver
        }
    }

    fun resolveNativeLaunchConfig(driverId: String?): NativeGpuDriverLaunchConfig? {
        val driver = findDriver(driverId) ?: return null
        val hookLibDir = nativeLibraryDirProvider().trim()
        if (hookLibDir.isEmpty()) return null

        val installDir = File(installedRootDir, driver.installDirName)
        val primaryLib = File(installDir, driver.libraryName)
        if (!primaryLib.isFile) return null

        val redirectDir = File(fileRedirectRootDir, driver.id)
        if (!redirectDir.exists()) {
            redirectDir.mkdirs()
        }
        if (!tmpLibDir.exists()) {
            tmpLibDir.mkdirs()
        }
        ensureDirTraversable(rootDir)
        ensureDirTraversable(installedRootDir)
        ensureDirTraversable(installDir)
        ensureDirTraversable(fileRedirectRootDir)
        ensureDirTraversable(redirectDir)

        val customDriverDirWithSlash = installDir.absolutePath.trimEnd('/', '\\') + "/"
        return NativeGpuDriverLaunchConfig(
            driver = driver,
            hookLibDir = hookLibDir,
            tmpLibDir = tmpLibDir.absolutePath,
            customDriverDir = customDriverDirWithSlash,
            customDriverName = driver.libraryName,
            fileRedirectDir = redirectDir.absolutePath.trimEnd('/', '\\'),
        )
    }

    private fun isDriverInstalledOnDisk(driver: InstalledGpuDriver): Boolean {
        val installDir = File(installedRootDir, driver.installDirName)
        val primaryLib = File(installDir, driver.libraryName)
        return primaryLib.isFile && primaryLib.length() > 0L
    }

    private inline fun <T> withCatalogLock(block: () -> T): T =
        synchronized(CATALOG_LOCK) {
            rootDir.mkdirs()
            val lockFile = runCatching { RandomAccessFile(File(rootDir, LOCK_FILE_NAME), "rw") }.getOrNull()
            lockFile.use {
                runCatching { lockFile?.channel?.lock() }
                block()
            }
        }

    private fun readCatalog(): List<InstalledGpuDriver>? {
        if (!catalogFile.isFile) return emptyList()
        return runCatching {
            JSON.decodeFromString(CATALOG_SERIALIZER, catalogFile.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    private fun readCatalogLocked(): List<InstalledGpuDriver> = readCatalog() ?: rebuildCatalog()

    private fun repairCatalogLocked(): List<InstalledGpuDriver> {
        val catalog = readCatalog()
        val valid = (catalog ?: rebuildCatalog()).filter { isDriverInstalledOnDisk(it) }
        if (valid != catalog) {
            runCatching { writeCatalogLocked(valid) }
        }
        return valid
    }

    private fun rebuildCatalog(): List<InstalledGpuDriver> =
        installedRootDir.listFiles().orEmpty().mapNotNull { dir ->
            runCatching {
                val metaText = File(dir, META_FILE_NAME).readText(Charsets.UTF_8)
                val meta = JSON.decodeFromString(AdrenoToolsMeta.serializer(), metaText)
                val sha256 = computeSha256(File(dir, meta.libraryName.trim()))
                createDriver(meta, dir.name, sha256, dir.lastModified())
                    .takeIf { dir.name.contains("_${sha256.take(8)}") }
            }.getOrNull()
        }

    private fun createDriver(
        meta: AdrenoToolsMeta,
        id: String,
        sha256: String,
        importedAtMs: Long,
    ): InstalledGpuDriver =
        InstalledGpuDriver(
            id = id,
            name = meta.name.trim(),
            description = meta.description.trim(),
            author = meta.author.trim(),
            vendor = meta.vendor.trim(),
            driverVersion = meta.driverVersion.trim(),
            packageVersion = meta.packageVersion.trim(),
            minApi = meta.minApi,
            libraryName = meta.libraryName.trim(),
            installDirName = id,
            sha256 = sha256,
            importedAtMs = importedAtMs,
        )

    private fun writeCatalogLocked(drivers: List<InstalledGpuDriver>) {
        val tmpFile = File(rootDir, "$CATALOG_FILE_NAME.tmp")
        tmpFile.writeText(JSON.encodeToString(CATALOG_SERIALIZER, drivers), Charsets.UTF_8)
        if (!tmpFile.renameTo(catalogFile)) {
            tmpFile.copyTo(catalogFile, overwrite = true)
            tmpFile.delete()
        }
    }

    private fun extractZipSafely(
        inputStream: InputStream,
        stagingDir: File,
    ): GpuDriverImportResult? {
        val canonicalStaging = stagingDir.canonicalPath
        val canonicalPrefix = canonicalStaging + File.separator
        var entryCount = 0
        var totalBytes = 0L
        val buffer = ByteArray(16 * 1024)

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    return GpuDriverImportResult.InvalidArchive("Archive contains too many entries (max $MAX_ZIP_ENTRIES)")
                }

                val rawName = entry.name
                if (rawName.isBlank() ||
                    rawName.startsWith("/") ||
                    rawName.startsWith("\\") ||
                    rawName.contains("\\") ||
                    rawName.split("/").any { it == ".." }
                ) {
                    return GpuDriverImportResult.InvalidArchive("Unsafe archive entry path: $rawName")
                }

                val targetFile = File(stagingDir, rawName)
                val targetCanonical = targetFile.canonicalPath
                if (targetCanonical != canonicalStaging && !targetCanonical.startsWith(canonicalPrefix)) {
                    return GpuDriverImportResult.InvalidArchive("Archive entry escapes target directory: $rawName")
                }

                if (entry.isDirectory) {
                    targetFile.mkdirs()
                } else {
                    targetFile.parentFile?.mkdirs()
                    FileOutputStream(targetFile).use { fos ->
                        while (true) {
                            val read = zis.read(buffer)
                            if (read <= 0) break
                            totalBytes += read
                            if (totalBytes > MAX_UNCOMPRESSED_BYTES) {
                                return GpuDriverImportResult.InvalidArchive("Archive exceeds 150 MB uncompressed limit")
                            }
                            fos.write(buffer, 0, read)
                        }
                    }
                }
                zis.closeEntry()
            }
        }

        if (entryCount == 0) {
            return GpuDriverImportResult.InvalidArchive("Archive is empty or not a valid ZIP file")
        }
        return null
    }

    private fun locateMetaJson(stagingDir: File): File? {
        val rootMeta = File(stagingDir, META_FILE_NAME)
        if (rootMeta.isFile) {
            return rootMeta
        }
        val topChildren =
            stagingDir.listFiles()
                ?.filter { it.isDirectory && it.name != "__MACOSX" }
                .orEmpty()
        val matches =
            topChildren.mapNotNull { dir ->
                File(dir, META_FILE_NAME).takeIf { it.isFile }
            }
        return if (matches.size == 1) matches.first() else null
    }

    private fun validateArm64SharedObject(file: File): String? {
        if (!file.isFile || file.length() < ELF_HEADER_MIN_BYTES) {
            return "Driver binary is truncated or not a valid ELF file"
        }
        val header = ByteArray(ELF_HEADER_MIN_BYTES)
        FileInputStream(file).use { fis ->
            var offset = 0
            while (offset < header.size) {
                val read = fis.read(header, offset, header.size - offset)
                if (read <= 0) break
                offset += read
            }
            if (offset < header.size) {
                return "Unable to read ELF header"
            }
        }

        if (header[0] != 0x7F.toByte() ||
            header[1] != 'E'.code.toByte() ||
            header[2] != 'L'.code.toByte() ||
            header[3] != 'F'.code.toByte()
        ) {
            return "Driver library is not an ELF binary"
        }
        if (header[4].toInt() != ELFCLASS64) {
            return "Driver library must be 64-bit ELF64 (arm64-v8a)"
        }
        if (header[5].toInt() != ELFDATA2LSB) {
            return "Driver library must be little-endian ELF"
        }
        val eType = (header[16].toInt() and 0xFF) or ((header[17].toInt() and 0xFF) shl 8)
        if (eType != ET_DYN) {
            return "Driver library is not a shared object (ET_DYN)"
        }
        val eMachine = (header[18].toInt() and 0xFF) or ((header[19].toInt() and 0xFF) shl 8)
        if (eMachine != EM_AARCH64) {
            return "Driver library architecture is not arm64-v8a (EM_AARCH64)"
        }
        return null
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(32 * 1024)
        FileInputStream(file).use { fis ->
            while (true) {
                val read = fis.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
    }

    private fun buildDriverId(
        name: String,
        sha256: String,
        existingIds: Set<String>,
    ): String {
        val slug =
            name.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(32)
                .ifEmpty { "driver" }
        val base = "${slug}_${sha256.take(8)}"
        if (base !in existingIds) return base
        var counter = 2
        while ("${base}_$counter" in existingIds) {
            counter++
        }
        return "${base}_$counter"
    }

    private fun isSafeLibraryFileName(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.contains('/') || trimmed.contains('\\') || trimmed.contains("..") || trimmed.contains('\u0000')) {
            return false
        }
        return trimmed.endsWith(".so") || trimmed.contains(".so.")
    }

    private fun isCompanionSharedLibrary(fileName: String): Boolean =
        fileName.endsWith(".so") || fileName.contains(".so.")

    private fun ensureDirTraversable(dir: File) {
        if (!dir.exists()) return
        dir.setReadable(true, false)
        dir.setExecutable(true, false)
    }

    companion object {
        private const val ROOT_DIR_NAME = "gpu_drivers"
        private const val INSTALLED_DIR_NAME = "installed"
        private const val FILE_REDIRECT_DIR_NAME = "file_redirect"
        private const val TMP_LIB_DIR_NAME = "adrenotools_tmp"
        private const val CATALOG_FILE_NAME = "catalog.json"
        private const val LOCK_FILE_NAME = "catalog.lock"
        private const val META_FILE_NAME = "meta.json"
        private const val EXPECTED_SCHEMA_VERSION = 1
        private const val MAX_ZIP_ENTRIES = 64
        private const val MAX_UNCOMPRESSED_BYTES = 150L * 1024L * 1024L
        private const val ELF_HEADER_MIN_BYTES = 20
        private const val ELFCLASS64 = 2
        private const val ELFDATA2LSB = 1
        private const val ET_DYN = 3
        private const val EM_AARCH64 = 183

        private val CATALOG_LOCK = Any()
        private val CATALOG_SERIALIZER = ListSerializer(InstalledGpuDriver.serializer())
        private val JSON =
            Json {
                ignoreUnknownKeys = true
                isLenient = true
                encodeDefaults = true
            }
    }
}

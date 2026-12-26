package com.swordfish.lemuroid.lib.vulkan

import kotlinx.serialization.Serializable

@Serializable
data class AdrenoToolsMeta(
    val schemaVersion: Int = 0,
    val name: String = "",
    val description: String = "",
    val author: String = "",
    val packageVersion: String = "",
    val vendor: String = "",
    val driverVersion: String = "",
    val minApi: Int = 0,
    val libraryName: String = "",
)

@Serializable
enum class GpuDriverTestStatus {
    UNTESTED,
    PASSED,
    FAILED,
    CRASHED,
}

@Serializable
data class InstalledGpuDriver(
    val id: String,
    val name: String,
    val description: String = "",
    val author: String = "",
    val vendor: String = "",
    val driverVersion: String = "",
    val packageVersion: String = "",
    val minApi: Int = 0,
    val libraryName: String,
    val installDirName: String,
    val sha256: String,
    val importedAtMs: Long,
    val testStatus: GpuDriverTestStatus = GpuDriverTestStatus.UNTESTED,
    val testedApiVersion: Int = 0,
    val testedDriverName: String = "",
    val testedDriverInfo: String = "",
    val testedFailureReason: String = "",
) {
    val cacheKey: String
        get() = "custom_${id}_${sha256.take(12)}"
}

data class NativeGpuDriverLaunchConfig(
    val driver: InstalledGpuDriver,
    val hookLibDir: String,
    val tmpLibDir: String,
    val customDriverDir: String,
    val customDriverName: String,
    val fileRedirectDir: String,
)

sealed class GpuDriverImportResult {
    data class Success(val driver: InstalledGpuDriver) : GpuDriverImportResult()

    data class Duplicate(val existing: InstalledGpuDriver) : GpuDriverImportResult()

    data class InvalidArchive(val reason: String) : GpuDriverImportResult()

    data class UnsupportedApi(val minApi: Int, val deviceApi: Int) : GpuDriverImportResult()

    data class UnsupportedBinary(val reason: String) : GpuDriverImportResult()

    data class IoError(val message: String) : GpuDriverImportResult()
}

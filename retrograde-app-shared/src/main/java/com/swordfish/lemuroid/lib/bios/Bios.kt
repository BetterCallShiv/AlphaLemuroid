package com.swordfish.lemuroid.lib.bios

import com.swordfish.lemuroid.lib.library.SystemID

data class Bios(
    val libretroFileName: String,
    val md5: String,
    val description: String,
    val systemID: SystemID,
    val externalCRC32: String? = null,
    val externalName: String? = null,
    val externalAliases: Set<String> = emptySet(),
    val alternativeCRC32s: Set<String> = emptySet(),
    val mirrorFileNames: Set<String> = emptySet(),
    val matchByCRC32Only: Boolean = false,
) {
    fun displayName() = externalName ?: libretroFileName

    fun installedFileNames() = setOf(libretroFileName) + mirrorFileNames
}

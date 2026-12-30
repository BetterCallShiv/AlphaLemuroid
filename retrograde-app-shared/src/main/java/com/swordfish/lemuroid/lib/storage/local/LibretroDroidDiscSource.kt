package com.swordfish.lemuroid.lib.storage.local

import android.os.ParcelFileDescriptor
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.lemuroid.lib.storage.scanner.DiscSource
import com.swordfish.libretrodroid.LibretroDroid

internal class LibretroDroidDiscSource(private val descriptor: ParcelFileDescriptor) : DiscSource {
    init {
        AppLoggingManager.ensureNativeLoggingConfigured()
    }

    override fun read(
        offset: Long,
        size: Int,
    ): ByteArray? = LibretroDroid.readDiscImage(descriptor.fd, offset, size)
}

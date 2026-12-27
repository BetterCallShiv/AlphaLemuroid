package com.swordfish.lemuroid.app.shared.vulkan

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.annotation.RequiresApi
import com.swordfish.lemuroid.lib.library.CoreID
import timber.log.Timber
import java.io.File
import java.util.concurrent.TimeUnit

object VulkanDeviceState {
    const val SYSTEM_DRIVER_KEY = "system"
    const val BLOCK_REASON_MISMATCH = "MISMATCH"
    const val BLOCK_REASON_INIT = "INIT"
    const val BLOCK_REASON_CRASH = "CRASH"
    const val PROBE_TIMED_OUT_REASON = "timeout"
    private const val BLOCK_REASON_DEVICE_LOST = "DEVICE_LOST"
    private const val BLOCK_REASON_TIMEOUT = "TIMEOUT"
    private const val PREFS_NAME = "vulkan_device_state"
    private const val KEY_VULKAN_DISABLED = "vulkan_disabled"
    private const val KEY_PENDING_PROBE = "pending_probe"
    private const val PROBE_PREFIX = "probe_"
    private const val BLOCK_PREFIX = "block_"
    private const val PENDING_PREFIX = "pending_"
    private const val SESSION_PREFIX = "session_"
    private const val LAST_DRIVER_PREFIX = "last_driver_"
    private const val PROBE_CRASHED_REASON = "probe crashed"
    private const val FIELD_SEPARATOR = '|'
    private const val FEATURE_SEPARATOR = ","
    private const val FEATURE_STORAGE8 = "storage8"
    private const val FEATURE_STORAGE16 = "storage16"
    private const val FEATURE_EXTERNAL_MEMORY_HOST = "externalMemoryHost"
    private const val QUALCOMM_VENDOR_ID = 0x5143
    private const val VULKAN_1_2 = (1 shl 22) or (2 shl 12)
    private const val TIMEOUT_MAX_LAUNCHES = 3
    private const val KILL_SWITCH_BLOCK_COUNT = 3
    private const val GAME_PROCESS_SUFFIX = ":game"
    private val TIMEOUT_MAX_AGE_MS = TimeUnit.DAYS.toMillis(7)
    private val sessionCrashReasons = setOf(ApplicationExitInfo.REASON_CRASH_NATIVE)
    private val launchCrashReasons =
        setOf(
            ApplicationExitInfo.REASON_CRASH,
            ApplicationExitInfo.REASON_CRASH_NATIVE,
            ApplicationExitInfo.REASON_ANR,
        )

    data class CachedProbeDriverInfo(
        val available: Boolean,
        val failureReason: String,
        val deviceName: String,
        val driverName: String,
        val driverInfo: String,
        val vendorId: Int?,
        val effectiveApiVersion: Int?,
        val deviceApiVersion: Int?,
        val customDriverLoaded: Boolean,
    )

    @Suppress("DEPRECATION")
    internal var prefsProvider: (Context) -> SharedPreferences = { context ->
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_MULTI_PROCESS)
    }

    internal var fingerprintProvider: () -> String = { Build.FINGERPRINT }
    internal var sdkIntProvider: () -> Int = { Build.VERSION.SDK_INT }
    internal var nowProvider: () -> Long = { System.currentTimeMillis() }

    private class BlockRecord(
        val reason: String,
        val fingerprint: String,
        val driverVersion: Long?,
        val coreIdentity: String,
        val timestamp: Long,
        val launches: Int,
        val driverKey: String = SYSTEM_DRIVER_KEY,
    ) {
        fun serialize(): String =
            listOf(
                reason,
                fingerprint,
                driverVersion?.toString() ?: "",
                coreIdentity,
                timestamp.toString(),
                launches.toString(),
                driverKey.replace(FIELD_SEPARATOR, '/'),
            ).joinToString(FIELD_SEPARATOR.toString())

        companion object {
            fun parse(record: String): BlockRecord {
                val fields = record.split(FIELD_SEPARATOR)
                return BlockRecord(
                    reason = fields.getOrNull(0) ?: "",
                    fingerprint = fields.getOrNull(1) ?: "",
                    driverVersion = fields.getOrNull(2)?.toLongOrNull(),
                    coreIdentity = fields.getOrNull(3) ?: "",
                    timestamp = fields.getOrNull(4)?.toLongOrNull() ?: 0L,
                    launches = fields.getOrNull(5)?.toIntOrNull() ?: 0,
                    driverKey = fields.getOrNull(6)?.takeIf { it.isNotEmpty() } ?: SYSTEM_DRIVER_KEY,
                )
            }
        }
    }

    private class Marker(
        val timestamp: Long,
        val fingerprint: String,
        val strikes: Int,
        val driverKey: String = SYSTEM_DRIVER_KEY,
    ) {
        fun serialize(): String =
            listOf(
                timestamp.toString(),
                fingerprint,
                strikes.toString(),
                driverKey.replace(FIELD_SEPARATOR, '/'),
            ).joinToString(FIELD_SEPARATOR.toString())

        companion object {
            fun parse(record: String): Marker {
                val fields = record.split(FIELD_SEPARATOR)
                return Marker(
                    timestamp = fields.getOrNull(0)?.toLongOrNull() ?: 0L,
                    fingerprint = fields.getOrNull(1) ?: "",
                    strikes = fields.getOrNull(2)?.toIntOrNull() ?: 0,
                    driverKey = fields.getOrNull(3)?.takeIf { it.isNotEmpty() } ?: SYSTEM_DRIVER_KEY,
                )
            }

            fun now(
                strikes: Int,
                driverKey: String = SYSTEM_DRIVER_KEY,
            ): Marker = Marker(nowProvider(), fingerprintProvider(), strikes, driverKey)
        }
    }

    private fun prefs(context: Context): SharedPreferences = prefsProvider(context)

    private fun probeKey(driverKey: String = SYSTEM_DRIVER_KEY): String {
        val fp = fingerprintProvider()
        return if (driverKey == SYSTEM_DRIVER_KEY) {
            "$PROBE_PREFIX$fp"
        } else {
            "$PROBE_PREFIX${fp}_$driverKey"
        }
    }

    private fun pendingProbeKey(driverKey: String = SYSTEM_DRIVER_KEY): String =
        if (driverKey == SYSTEM_DRIVER_KEY) {
            KEY_PENDING_PROBE
        } else {
            "${KEY_PENDING_PROBE}_$driverKey"
        }

    private fun blockKey(
        coreId: CoreID,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ): String =
        if (driverKey == SYSTEM_DRIVER_KEY) {
            "$BLOCK_PREFIX${coreId.name}"
        } else {
            "$BLOCK_PREFIX${coreId.name}_$driverKey"
        }

    private fun pendingKey(
        coreId: CoreID,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ): String =
        if (driverKey == SYSTEM_DRIVER_KEY) {
            "$PENDING_PREFIX${coreId.name}"
        } else {
            "$PENDING_PREFIX${coreId.name}_$driverKey"
        }

    private fun sessionKey(
        coreId: CoreID,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ): String =
        if (driverKey == SYSTEM_DRIVER_KEY) {
            "$SESSION_PREFIX${coreId.name}"
        } else {
            "$SESSION_PREFIX${coreId.name}_$driverKey"
        }

    private fun lastDriverKey(coreId: CoreID): String = "$LAST_DRIVER_PREFIX${coreId.name}"

    private fun readString(
        context: Context,
        key: String,
    ): String? = runCatching { prefs(context).getString(key, null) }.getOrNull()

    private fun edit(
        context: Context,
        block: SharedPreferences.Editor.() -> Unit,
    ) {
        runCatching { prefs(context).edit().apply(block).commit() }
            .onFailure { Timber.e(it, "Cannot write the Vulkan device state") }
    }

    fun coreIdentity(
        coreLibraryPath: String?,
        context: Context? = null,
    ): String {
        val parts =
            buildList {
                coreLibraryPath
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { fileIdentity(File(it)) }
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { add(it) }
                appBinaryIdentity(context)?.let { add(it) }
            }
        return parts.joinToString(":")
    }

    private fun appBinaryIdentity(context: Context?): String? {
        if (context == null) return null
        val nativeDir = runCatching { context.applicationInfo?.nativeLibraryDir }.getOrNull()
        val libretroDroid = nativeDir?.let { File(it, "liblibretrodroid.so") }
        val sourceDir = runCatching { context.applicationInfo?.sourceDir }.getOrNull()
        val appBinary =
            when {
                libretroDroid != null && libretroDroid.isFile -> libretroDroid
                !sourceDir.isNullOrEmpty() -> File(sourceDir)
                else -> null
            }
        return appBinary?.let { fileIdentity(it) }?.takeIf { it.isNotEmpty() }
    }

    private fun fileIdentity(file: File): String =
        runCatching { if (file.isFile) "${file.length()}-${file.lastModified()}" else "" }.getOrDefault("")

    fun isVulkanDisabled(context: Context): Boolean =
        runCatching { prefs(context).getBoolean(KEY_VULKAN_DISABLED, false) }.getOrDefault(false)

    private fun probeFields(
        context: Context,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ): List<String>? = readString(context, probeKey(driverKey))?.split(FIELD_SEPARATOR)

    fun cachedProbeAvailable(
        context: Context,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ): Boolean? {
        val fields = probeFields(context, driverKey) ?: return null
        return fields.getOrNull(0) == "1"
    }

    internal fun cachedProbeDriverVersion(
        context: Context,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ): Long? = probeFields(context, driverKey)?.getOrNull(2)?.toLongOrNull()

    fun cachedSystemVendorId(context: Context): Int? =
        probeFields(context, SYSTEM_DRIVER_KEY)?.getOrNull(5)?.toIntOrNull()?.takeIf { it != 0 }

    fun cachedProbeDriverInfo(
        context: Context,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ): CachedProbeDriverInfo? {
        val fields = probeFields(context, driverKey) ?: return null
        return CachedProbeDriverInfo(
            available = fields.getOrNull(0) == "1",
            failureReason = fields.getOrNull(1).orEmpty(),
            vendorId = fields.getOrNull(5)?.toIntOrNull(),
            deviceName = fields.getOrNull(6).orEmpty(),
            driverName = fields.getOrNull(7).orEmpty(),
            driverInfo = fields.getOrNull(8).orEmpty(),
            customDriverLoaded = fields.getOrNull(9) == "1",
            effectiveApiVersion = fields.getOrNull(3)?.toIntOrNull(),
            deviceApiVersion = fields.getOrNull(10)?.toIntOrNull(),
        )
    }

    fun isProprietaryAdreno(
        context: Context,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ): Boolean {
        val fields = probeFields(context, driverKey) ?: return false
        if (fields.getOrNull(0) != "1") return false
        val vendorId = fields.getOrNull(5)?.toIntOrNull() ?: return false
        val deviceName = fields.getOrNull(6).orEmpty()
        val driverName = fields.getOrNull(7).orEmpty()
        val driverInfo = fields.getOrNull(8).orEmpty()
        val isTurnip =
            deviceName.contains("turnip", ignoreCase = true) ||
                driverName.contains("turnip", ignoreCase = true) ||
                driverInfo.contains("turnip", ignoreCase = true) ||
                driverInfo.contains("mesa", ignoreCase = true)
        return vendorId == QUALCOMM_VENDOR_ID && !isTurnip
    }

    fun isOlderProprietaryAdreno(
        context: Context,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ): Boolean {
        if (!isProprietaryAdreno(context, driverKey)) return false
        val info = cachedProbeDriverInfo(context, driverKey)
        val apiVersion =
            info?.deviceApiVersion?.takeIf { it > 0 }
                ?: cachedProbeFeatures(context, driverKey)?.effectiveApiVersion
                ?: return false
        return apiVersion < VULKAN_1_2
    }

    fun cachedProbeFeatures(
        context: Context,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ): VulkanCoreRegistry.DeviceFeatures? {
        val fields = probeFields(context, driverKey) ?: return null
        if (fields.getOrNull(0) != "1") return null
        val effectiveApiVersion = fields.getOrNull(3)?.toIntOrNull() ?: return null
        val flags = fields.getOrNull(4)?.split(FEATURE_SEPARATOR)?.toSet() ?: return null
        return VulkanCoreRegistry.DeviceFeatures(
            effectiveApiVersion = effectiveApiVersion,
            storage8 = FEATURE_STORAGE8 in flags,
            storage16 = FEATURE_STORAGE16 in flags,
            externalMemoryHost = FEATURE_EXTERNAL_MEMORY_HOST in flags,
        )
    }

    fun hasProbeCrashed(
        context: Context,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ): Boolean = hasProbeFailedWith(context, driverKey, PROBE_CRASHED_REASON)

    fun hasProbeTimedOut(
        context: Context,
        driverKey: String,
    ): Boolean = hasProbeFailedWith(context, driverKey, PROBE_TIMED_OUT_REASON)

    private fun hasProbeFailedWith(
        context: Context,
        driverKey: String,
        reason: String,
    ): Boolean {
        val fields = probeFields(context, driverKey) ?: return false
        return fields.getOrNull(0) == "0" && fields.getOrNull(1) == reason
    }

    fun storeProbe(
        context: Context,
        available: Boolean,
        reason: String,
        driverVersion: Long?,
        features: VulkanCoreRegistry.DeviceFeatures?,
        vendorId: Int? = null,
        deviceName: String? = null,
        driverName: String? = null,
        driverInfo: String? = null,
        customDriverLoaded: Boolean = false,
        deviceApiVersion: Int? = null,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ) {
        val flags =
            features?.let {
                listOfNotNull(
                    FEATURE_STORAGE8.takeIf { _ -> it.storage8 },
                    FEATURE_STORAGE16.takeIf { _ -> it.storage16 },
                    FEATURE_EXTERNAL_MEMORY_HOST.takeIf { _ -> it.externalMemoryHost },
                ).joinToString(FEATURE_SEPARATOR)
            }
        val record =
            listOf(
                if (available) "1" else "0",
                reason.replace(FIELD_SEPARATOR, '/'),
                driverVersion?.toString() ?: "",
                features?.effectiveApiVersion?.toString() ?: "",
                flags ?: "",
                vendorId?.toString() ?: "",
                deviceName?.replace(FIELD_SEPARATOR, '/') ?: "",
                driverName?.replace(FIELD_SEPARATOR, '/') ?: "",
                driverInfo?.replace(FIELD_SEPARATOR, '/') ?: "",
                if (customDriverLoaded) "1" else "0",
                deviceApiVersion?.takeIf { it > 0 }?.toString() ?: "",
            ).joinToString(FIELD_SEPARATOR.toString())
        edit(context) { putString(probeKey(driverKey), record) }
    }

    fun clearProbe(
        context: Context,
        driverKey: String,
    ) {
        edit(context) {
            remove(probeKey(driverKey))
            remove(pendingProbeKey(driverKey))
        }
    }

    fun clearDriverState(
        context: Context,
        driverKey: String,
    ) {
        val allKeys = runCatching { prefs(context).all.keys.toList() }.getOrDefault(emptyList())
        edit(context) {
            remove(probeKey(driverKey))
            remove(pendingProbeKey(driverKey))
            if (driverKey == SYSTEM_DRIVER_KEY) {
                CoreID.entries.forEach { coreId ->
                    remove(blockKey(coreId, SYSTEM_DRIVER_KEY))
                    remove(pendingKey(coreId, SYSTEM_DRIVER_KEY))
                    remove(sessionKey(coreId, SYSTEM_DRIVER_KEY))
                }
            } else {
                val suffix = "_$driverKey"
                allKeys.forEach { key ->
                    if ((key.startsWith(BLOCK_PREFIX) || key.startsWith(PENDING_PREFIX) || key.startsWith(SESSION_PREFIX)) &&
                        key.endsWith(suffix)
                    ) {
                        remove(key)
                    }
                }
            }
        }
    }

    fun lastVulkanDriverKey(
        context: Context,
        coreId: CoreID,
    ): String? = readString(context, lastDriverKey(coreId))

    fun recordVulkanDriverKey(
        context: Context,
        coreId: CoreID,
        driverKey: String,
    ) {
        edit(context) { putString(lastDriverKey(coreId), driverKey) }
    }

    fun beginProbe(
        context: Context,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ): Boolean {
        val key = pendingProbeKey(driverKey)
        val marker = readString(context, key)?.let { Marker.parse(it) }
        var strikes = 0
        val fp = fingerprintProvider()
        if (marker != null && marker.fingerprint == fp) {
            if (previousRunCrashed(context, marker)) {
                Timber.w("Vulkan probe did not finish last time ($driverKey) and the game process crashed, not probing again")
                edit(context) { remove(key) }
                storeProbe(context, false, PROBE_CRASHED_REASON, null, null, driverKey = driverKey)
                return false
            }
            strikes = marker.strikes + 1
        }
        edit(context) { putString(key, Marker.now(strikes, driverKey).serialize()) }
        return true
    }

    fun endProbe(
        context: Context,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ) {
        edit(context) { remove(pendingProbeKey(driverKey)) }
    }

    fun isBlocked(
        context: Context,
        coreId: CoreID,
        activeDriverKey: String = SYSTEM_DRIVER_KEY,
    ): Boolean {
        val record = readString(context, blockKey(coreId, activeDriverKey))?.let { BlockRecord.parse(it) } ?: return false
        return isActive(
            record = record,
            driverVersion = cachedProbeDriverVersion(context, activeDriverKey),
            coreIdentity = null,
            appIdentity = appBinaryIdentity(context),
            activeDriverKey = activeDriverKey,
        )
    }

    fun checkBlockForLaunch(
        context: Context,
        coreId: CoreID,
        driverVersion: Long,
        coreIdentity: String,
        activeDriverKey: String = SYSTEM_DRIVER_KEY,
    ): Boolean {
        val key = blockKey(coreId, activeDriverKey)
        val record = readString(context, key)?.let { BlockRecord.parse(it) } ?: return false
        if (!isActive(record, driverVersion, coreIdentity, appBinaryIdentity(context), activeDriverKey)) {
            Timber.i("Vulkan block for $coreId (${record.reason}, driver=${record.driverKey}) expired, trying Vulkan again")
            edit(context) { remove(key) }
            return false
        }
        if (record.reason == BLOCK_REASON_TIMEOUT) {
            val updated =
                BlockRecord(
                    record.reason,
                    record.fingerprint,
                    record.driverVersion,
                    record.coreIdentity,
                    record.timestamp,
                    record.launches + 1,
                    record.driverKey,
                )
            edit(context) { putString(key, updated.serialize()) }
        }
        return true
    }

    private fun isActive(
        record: BlockRecord,
        driverVersion: Long?,
        coreIdentity: String?,
        appIdentity: String? = null,
        activeDriverKey: String = SYSTEM_DRIVER_KEY,
    ): Boolean {
        if (record.fingerprint != fingerprintProvider()) return false
        if (record.driverKey != activeDriverKey) return false
        if (record.driverVersion != null && driverVersion != null && record.driverVersion != driverVersion) return false
        if (record.coreIdentity.isNotEmpty()) {
            if (!coreIdentity.isNullOrEmpty()) {
                if (record.coreIdentity != coreIdentity) return false
            } else if (!appIdentity.isNullOrEmpty() &&
                !record.coreIdentity.endsWith(":$appIdentity") &&
                record.coreIdentity != appIdentity
            ) {
                return false
            }
        }
        if (record.reason == BLOCK_REASON_TIMEOUT) {
            if (record.launches >= TIMEOUT_MAX_LAUNCHES) return false
            if (nowProvider() - record.timestamp > TIMEOUT_MAX_AGE_MS) return false
        }
        return true
    }

    fun block(
        context: Context,
        coreId: CoreID,
        reason: String,
        driverVersion: Long,
        coreIdentity: String,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ) {
        val record =
            BlockRecord(
                reason = reason,
                fingerprint = fingerprintProvider(),
                driverVersion = driverVersion,
                coreIdentity = coreIdentity,
                timestamp = nowProvider(),
                launches = 0,
                driverKey = driverKey,
            )
        edit(context) {
            putString(blockKey(coreId, driverKey), record.serialize())
            remove(pendingKey(coreId, driverKey))
            remove(sessionKey(coreId, driverKey))
        }
        Timber.w("Vulkan blocked for $coreId ($reason, driver=$driverKey)")
        updateKillSwitch(context)
    }

    private fun updateKillSwitch(context: Context) {
        val fp = fingerprintProvider()
        val severeBlocks =
            runCatching { prefs(context).all }.getOrDefault(emptyMap<String, Any?>())
                .filterKeys { it.startsWith(BLOCK_PREFIX) }
                .values
                .mapNotNull { (it as? String)?.let { record -> BlockRecord.parse(record) } }
                .count {
                    it.driverKey == SYSTEM_DRIVER_KEY &&
                        it.fingerprint == fp &&
                        (it.reason == BLOCK_REASON_DEVICE_LOST || it.reason == BLOCK_REASON_CRASH)
                }
        if (severeBlocks >= KILL_SWITCH_BLOCK_COUNT && !isVulkanDisabled(context)) {
            Timber.w("Vulkan stopped working for $severeBlocks cores on system driver, turning Vulkan off on this device")
            edit(context) { putBoolean(KEY_VULKAN_DISABLED, true) }
        }
    }

    fun clearBlock(
        context: Context,
        coreId: CoreID,
        driverKey: String? = null,
    ) {
        if (driverKey != null) {
            edit(context) {
                remove(blockKey(coreId, driverKey))
                remove(pendingKey(coreId, driverKey))
                remove(sessionKey(coreId, driverKey))
            }
            return
        }
        val allKeys = runCatching { prefs(context).all.keys.toList() }.getOrDefault(emptyList())
        val blockBase = "$BLOCK_PREFIX${coreId.name}"
        val pendingBase = "$PENDING_PREFIX${coreId.name}"
        val sessionBase = "$SESSION_PREFIX${coreId.name}"
        edit(context) {
            remove(blockBase)
            remove(pendingBase)
            remove(sessionBase)
            allKeys.forEach { key ->
                if (key.startsWith("${blockBase}_") ||
                    key.startsWith("${pendingBase}_") ||
                    key.startsWith("${sessionBase}_")
                ) {
                    remove(key)
                }
            }
        }
    }

    fun previousLaunchCrashed(
        context: Context,
        coreId: CoreID,
        activeDriverKey: String = SYSTEM_DRIVER_KEY,
    ): Boolean {
        val pKey = pendingKey(coreId, activeDriverKey)
        val sKey = sessionKey(coreId, activeDriverKey)
        val pending = readString(context, pKey)?.let { Marker.parse(it) }
        val session = readString(context, sKey)?.let { Marker.parse(it) }
        if (pending == null && session == null) return false
        val fp = fingerprintProvider()
        val sdk = sdkIntProvider()
        val pendingMatchesDriver = pending != null && pending.driverKey == activeDriverKey
        val sessionMatchesDriver = session != null && session.driverKey == activeDriverKey
        val pendingCrashed =
            pendingMatchesDriver && pending!!.fingerprint == fp && previousRunCrashed(context, pending)
        val sessionCrashed =
            sessionMatchesDriver && session!!.fingerprint == fp &&
                sdk >= Build.VERSION_CODES.R &&
                gameProcessCrashedAfter(context, session.timestamp, sessionCrashReasons)
        val keepPending =
            pendingMatchesDriver && pending!!.fingerprint == fp && sdk < Build.VERSION_CODES.R
        edit(context) {
            remove(sKey)
            if (!keepPending) remove(pKey)
        }
        if (pendingCrashed) Timber.w("Previous Vulkan launch of $coreId ($activeDriverKey) did not finish")
        if (sessionCrashed) Timber.w("Previous Vulkan session of $coreId ($activeDriverKey) crashed")
        return pendingCrashed || sessionCrashed
    }

    fun markLaunchPending(
        context: Context,
        coreId: CoreID,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ) {
        val key = pendingKey(coreId, driverKey)
        val previous = readString(context, key)?.let { Marker.parse(it) }
        val strikes =
            if (previous != null && previous.fingerprint == fingerprintProvider() && previous.driverKey == driverKey) {
                previous.strikes + 1
            } else {
                0
            }
        edit(context) { putString(key, Marker.now(strikes, driverKey).serialize()) }
    }

    fun markLaunchFinished(
        context: Context,
        coreId: CoreID,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ) {
        edit(context) {
            remove(pendingKey(coreId, driverKey))
            putString(sessionKey(coreId, driverKey), Marker.now(0, driverKey).serialize())
        }
    }

    fun markSessionStarted(
        context: Context,
        coreId: CoreID,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ) {
        edit(context) { putString(sessionKey(coreId, driverKey), Marker.now(0, driverKey).serialize()) }
    }

    fun clearSessionMarker(
        context: Context,
        coreId: CoreID,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ) {
        edit(context) { remove(sessionKey(coreId, driverKey)) }
    }

    fun clearLaunchMarkers(
        context: Context,
        coreId: CoreID,
        driverKey: String = SYSTEM_DRIVER_KEY,
    ) {
        edit(context) {
            remove(pendingKey(coreId, driverKey))
            remove(sessionKey(coreId, driverKey))
        }
    }

    private fun previousRunCrashed(
        context: Context,
        marker: Marker,
    ): Boolean =
        if (sdkIntProvider() >= Build.VERSION_CODES.R) {
            gameProcessCrashedAfter(context, marker.timestamp, launchCrashReasons)
        } else {
            marker.strikes >= 1
        }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun gameProcessCrashedAfter(
        context: Context,
        timestamp: Long,
        crashReasons: Set<Int>,
    ): Boolean {
        val activityManager = context.getSystemService(ActivityManager::class.java) ?: return false
        val processName = context.packageName + GAME_PROCESS_SUFFIX
        return runCatching {
            activityManager.getHistoricalProcessExitReasons(context.packageName, 0, 0).any {
                it.processName == processName && it.timestamp > timestamp && it.reason in crashReasons
            }
        }.getOrDefault(false)
    }
}

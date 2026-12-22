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
    const val BLOCK_REASON_MISMATCH = "MISMATCH"
    const val BLOCK_REASON_INIT = "INIT"
    const val BLOCK_REASON_CRASH = "CRASH"
    private const val BLOCK_REASON_DEVICE_LOST = "DEVICE_LOST"
    private const val BLOCK_REASON_TIMEOUT = "TIMEOUT"
    private const val PREFS_NAME = "vulkan_device_state"
    private const val KEY_VULKAN_DISABLED = "vulkan_disabled"
    private const val KEY_PENDING_PROBE = "pending_probe"
    private const val PROBE_PREFIX = "probe_"
    private const val BLOCK_PREFIX = "block_"
    private const val PENDING_PREFIX = "pending_"
    private const val SESSION_PREFIX = "session_"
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

    private class BlockRecord(
        val reason: String,
        val fingerprint: String,
        val driverVersion: Long?,
        val coreIdentity: String,
        val timestamp: Long,
        val launches: Int,
    ) {
        fun serialize(): String =
            listOf(
                reason,
                fingerprint,
                driverVersion?.toString() ?: "",
                coreIdentity,
                timestamp.toString(),
                launches.toString(),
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
                )
            }
        }
    }

    private class Marker(
        val timestamp: Long,
        val fingerprint: String,
        val strikes: Int,
    ) {
        fun serialize(): String =
            listOf(timestamp.toString(), fingerprint, strikes.toString()).joinToString(FIELD_SEPARATOR.toString())

        companion object {
            fun parse(record: String): Marker {
                val fields = record.split(FIELD_SEPARATOR)
                return Marker(
                    timestamp = fields.getOrNull(0)?.toLongOrNull() ?: 0L,
                    fingerprint = fields.getOrNull(1) ?: "",
                    strikes = fields.getOrNull(2)?.toIntOrNull() ?: 0,
                )
            }

            fun now(strikes: Int): Marker = Marker(System.currentTimeMillis(), Build.FINGERPRINT, strikes)
        }
    }

    @Suppress("DEPRECATION")
    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_MULTI_PROCESS)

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
        val nativeDir = context.applicationInfo?.nativeLibraryDir
        val libretroDroid = nativeDir?.let { File(it, "liblibretrodroid.so") }
        val appBinary =
            when {
                libretroDroid != null && libretroDroid.isFile -> libretroDroid
                !context.applicationInfo?.sourceDir.isNullOrEmpty() -> File(context.applicationInfo.sourceDir)
                else -> null
            }
        return appBinary?.let { fileIdentity(it) }?.takeIf { it.isNotEmpty() }
    }

    private fun fileIdentity(file: File): String =
        runCatching { if (file.isFile) "${file.length()}-${file.lastModified()}" else "" }.getOrDefault("")

    fun isVulkanDisabled(context: Context): Boolean =
        runCatching { prefs(context).getBoolean(KEY_VULKAN_DISABLED, false) }.getOrDefault(false)

    private fun probeFields(context: Context): List<String>? =
        readString(context, "$PROBE_PREFIX${Build.FINGERPRINT}")?.split(FIELD_SEPARATOR)

    fun cachedProbeAvailable(context: Context): Boolean? {
        val fields = probeFields(context) ?: return null
        return fields.getOrNull(0) == "1"
    }

    internal fun cachedProbeDriverVersion(context: Context): Long? = probeFields(context)?.getOrNull(2)?.toLongOrNull()

    fun isProprietaryAdreno(context: Context): Boolean {
        val fields = probeFields(context) ?: return false
        if (fields.getOrNull(0) != "1") return false
        val vendorId = fields.getOrNull(5)?.toIntOrNull() ?: return false
        val deviceName = fields.getOrNull(6).orEmpty()
        return vendorId == QUALCOMM_VENDOR_ID && !deviceName.contains("turnip", ignoreCase = true)
    }

    fun isOlderProprietaryAdreno(context: Context): Boolean {
        val apiVersion = cachedProbeFeatures(context)?.effectiveApiVersion ?: return false
        return isProprietaryAdreno(context) && apiVersion < VULKAN_1_2
    }

    fun cachedProbeFeatures(context: Context): VulkanCoreRegistry.DeviceFeatures? {
        val fields = probeFields(context) ?: return null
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

    fun hasProbeCrashed(context: Context): Boolean {
        val fields = probeFields(context) ?: return false
        return fields.getOrNull(0) == "0" && fields.getOrNull(1) == PROBE_CRASHED_REASON
    }

    fun storeProbe(
        context: Context,
        available: Boolean,
        reason: String,
        driverVersion: Long?,
        features: VulkanCoreRegistry.DeviceFeatures?,
        vendorId: Int? = null,
        deviceName: String? = null,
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
            ).joinToString(FIELD_SEPARATOR.toString())
        edit(context) { putString("$PROBE_PREFIX${Build.FINGERPRINT}", record) }
    }

    fun beginProbe(context: Context): Boolean {
        val marker = readString(context, KEY_PENDING_PROBE)?.let { Marker.parse(it) }
        var strikes = 0
        if (marker != null && marker.fingerprint == Build.FINGERPRINT) {
            if (previousRunCrashed(context, marker)) {
                Timber.w("Vulkan probe did not finish last time and the game process crashed, not probing again")
                edit(context) { remove(KEY_PENDING_PROBE) }
                storeProbe(context, false, PROBE_CRASHED_REASON, null, null)
                return false
            }
            strikes = marker.strikes + 1
        }
        edit(context) { putString(KEY_PENDING_PROBE, Marker.now(strikes).serialize()) }
        return true
    }

    fun endProbe(context: Context) {
        edit(context) { remove(KEY_PENDING_PROBE) }
    }

    fun isBlocked(
        context: Context,
        coreId: CoreID,
    ): Boolean {
        val record = readString(context, "$BLOCK_PREFIX${coreId.name}")?.let { BlockRecord.parse(it) } ?: return false
        return isActive(record, cachedProbeDriverVersion(context), null, appBinaryIdentity(context))
    }

    fun checkBlockForLaunch(
        context: Context,
        coreId: CoreID,
        driverVersion: Long,
        coreIdentity: String,
    ): Boolean {
        val key = "$BLOCK_PREFIX${coreId.name}"
        val record = readString(context, key)?.let { BlockRecord.parse(it) } ?: return false
        if (!isActive(record, driverVersion, coreIdentity, appBinaryIdentity(context))) {
            Timber.i("Vulkan block for $coreId (${record.reason}) expired, trying Vulkan again")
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
    ): Boolean {
        if (record.fingerprint != Build.FINGERPRINT) return false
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
            if (System.currentTimeMillis() - record.timestamp > TIMEOUT_MAX_AGE_MS) return false
        }
        return true
    }

    fun block(
        context: Context,
        coreId: CoreID,
        reason: String,
        driverVersion: Long,
        coreIdentity: String,
    ) {
        val record = BlockRecord(reason, Build.FINGERPRINT, driverVersion, coreIdentity, System.currentTimeMillis(), 0)
        edit(context) {
            putString("$BLOCK_PREFIX${coreId.name}", record.serialize())
            remove("$PENDING_PREFIX${coreId.name}")
            remove("$SESSION_PREFIX${coreId.name}")
        }
        Timber.w("Vulkan blocked for $coreId ($reason)")
        updateKillSwitch(context)
    }

    private fun updateKillSwitch(context: Context) {
        val severeBlocks =
            runCatching { prefs(context).all }.getOrDefault(emptyMap<String, Any?>())
                .filterKeys { it.startsWith(BLOCK_PREFIX) }
                .values
                .mapNotNull { (it as? String)?.let { record -> BlockRecord.parse(record) } }
                .count {
                    it.fingerprint == Build.FINGERPRINT &&
                        (it.reason == BLOCK_REASON_DEVICE_LOST || it.reason == BLOCK_REASON_CRASH)
                }
        if (severeBlocks >= KILL_SWITCH_BLOCK_COUNT && !isVulkanDisabled(context)) {
            Timber.w("Vulkan stopped working for $severeBlocks cores, turning Vulkan off on this device")
            edit(context) { putBoolean(KEY_VULKAN_DISABLED, true) }
        }
    }

    fun clearBlock(
        context: Context,
        coreId: CoreID,
    ) {
        edit(context) { remove("$BLOCK_PREFIX${coreId.name}") }
    }

    fun previousLaunchCrashed(
        context: Context,
        coreId: CoreID,
    ): Boolean {
        val pendingKey = "$PENDING_PREFIX${coreId.name}"
        val sessionKey = "$SESSION_PREFIX${coreId.name}"
        val pending = readString(context, pendingKey)?.let { Marker.parse(it) }
        val session = readString(context, sessionKey)?.let { Marker.parse(it) }
        if (pending == null && session == null) return false
        val pendingCrashed =
            pending != null && pending.fingerprint == Build.FINGERPRINT && previousRunCrashed(context, pending)
        val sessionCrashed =
            session != null && session.fingerprint == Build.FINGERPRINT &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                gameProcessCrashedAfter(context, session.timestamp)
        val keepPending =
            pending != null && pending.fingerprint == Build.FINGERPRINT && Build.VERSION.SDK_INT < Build.VERSION_CODES.R
        edit(context) {
            remove(sessionKey)
            if (!keepPending) remove(pendingKey)
        }
        if (pendingCrashed) Timber.w("Previous Vulkan launch of $coreId did not finish")
        if (sessionCrashed) Timber.w("Previous Vulkan session of $coreId crashed")
        return pendingCrashed || sessionCrashed
    }

    fun markLaunchPending(
        context: Context,
        coreId: CoreID,
    ) {
        val key = "$PENDING_PREFIX${coreId.name}"
        val previous = readString(context, key)?.let { Marker.parse(it) }
        val strikes = if (previous != null && previous.fingerprint == Build.FINGERPRINT) previous.strikes + 1 else 0
        edit(context) { putString(key, Marker.now(strikes).serialize()) }
    }

    fun markLaunchFinished(
        context: Context,
        coreId: CoreID,
    ) {
        edit(context) {
            remove("$PENDING_PREFIX${coreId.name}")
            putString("$SESSION_PREFIX${coreId.name}", Marker.now(0).serialize())
        }
    }

    fun markSessionStarted(
        context: Context,
        coreId: CoreID,
    ) {
        edit(context) { putString("$SESSION_PREFIX${coreId.name}", Marker.now(0).serialize()) }
    }

    fun clearSessionMarker(
        context: Context,
        coreId: CoreID,
    ) {
        edit(context) { remove("$SESSION_PREFIX${coreId.name}") }
    }

    fun clearLaunchMarkers(
        context: Context,
        coreId: CoreID,
    ) {
        edit(context) {
            remove("$PENDING_PREFIX${coreId.name}")
            remove("$SESSION_PREFIX${coreId.name}")
        }
    }

    private fun previousRunCrashed(
        context: Context,
        marker: Marker,
    ): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            gameProcessCrashedAfter(context, marker.timestamp)
        } else {
            marker.strikes >= 1
        }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun gameProcessCrashedAfter(
        context: Context,
        timestamp: Long,
    ): Boolean {
        val activityManager = context.getSystemService(ActivityManager::class.java) ?: return false
        val processName = context.packageName + GAME_PROCESS_SUFFIX
        val crashReasons =
            setOf(
                ApplicationExitInfo.REASON_CRASH,
                ApplicationExitInfo.REASON_CRASH_NATIVE,
                ApplicationExitInfo.REASON_ANR,
            )
        return runCatching {
            activityManager.getHistoricalProcessExitReasons(context.packageName, 0, 0).any {
                it.processName == processName && it.timestamp > timestamp && it.reason in crashReasons
            }
        }.getOrDefault(false)
    }
}

package com.swordfish.lemuroid.lib.logging

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.util.Log
import com.swordfish.lemuroid.lib.R
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.libretrodroid.LibretroDroid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.logging.Logger

object AppLoggingManager {
    data class LoggingStatus(
        val isLoggingEnabled: Boolean = false,
        val isVerboseNativeEnabled: Boolean = false,
        val storedBytes: Long = 0L,
        val revision: Int = 0,
    )

    private const val TAG = "AppLogger"
    private const val PREF_KEY_LOGS_CLEAR_EPOCH = "internal_logs_clear_epoch"

    private val initLock = Any()
    private val stateLock = Any()
    private val revisionCounter = AtomicInteger(0)
    private val ioExecutor =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "AppLoggerIO").apply { isDaemon = true }
        }

    @Volatile
    private var prefsLoaded = false

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var isMainProcess = true

    @Volatile
    private var loggingEnabled = false

    @Volatile
    private var verboseNativeEnabled = false

    @Volatile
    private var nativeLibraryTouched = false

    @Volatile
    private var activeTree: RollingFileTimberTree? = null

    @Volatile
    private var julHandler: TimberLoggingHandler? = null

    private var lastObservedClearEpoch: Long = 0L
    private var prefKeyLogging: String = ""
    private var prefKeyVerboseNative: String = ""
    private var sharedPreferences: SharedPreferences? = null

    private val preferenceChangeListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null ||
                key == prefKeyLogging ||
                key == prefKeyVerboseNative ||
                key == PREF_KEY_LOGS_CLEAR_EPOCH
            ) {
                ioExecutor.execute {
                    syncFromPreferences(reason = "preference_change")
                }
            }
        }

    private val _statusFlow = MutableStateFlow(LoggingStatus())
    val statusFlow: StateFlow<LoggingStatus> = _statusFlow.asStateFlow()

    fun init(
        context: Context,
        isMainProcess: Boolean,
    ) {
        val app = context.applicationContext
        synchronized(initLock) {
            if (appContext != null) return
            appContext = app
            this.isMainProcess = isMainProcess
            prefKeyLogging = app.getString(R.string.pref_key_enable_in_app_logging)
            prefKeyVerboseNative = app.getString(R.string.pref_key_enable_verbose_native_logging)
            installCrashHandlerLocked()
        }
        ioExecutor.execute {
            ensurePreferencesInitialized(app)
            syncFromPreferences(reason = "startup")
        }
    }

    fun isLoggingEnabled(): Boolean = loggingEnabled

    fun isVerboseNativeEnabled(): Boolean = verboseNativeEnabled

    fun setLoggingEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        val app = context.applicationContext
        ioExecutor.execute {
            val prefs = ensurePreferencesInitialized(app)
            val key = app.getString(R.string.pref_key_enable_in_app_logging)
            prefs.edit().putBoolean(key, enabled).commit()
            syncFromPreferences(reason = if (enabled) "user_start" else "user_stop")
        }
    }

    fun setVerboseNativeEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        val app = context.applicationContext
        ioExecutor.execute {
            val prefs = ensurePreferencesInitialized(app)
            val key = app.getString(R.string.pref_key_enable_verbose_native_logging)
            prefs.edit().putBoolean(key, enabled).commit()
            syncFromPreferences(reason = "verbose_toggle")
        }
    }

    fun ensureNativeLoggingConfigured(context: Context? = null) {
        val resolvedContext = context?.applicationContext ?: appContext ?: return
        if (!prefsLoaded) {
            ensurePreferencesInitialized(resolvedContext)
            syncFromPreferences(reason = "native_lazy_init")
        }
        val enabled = loggingEnabled
        val verbose = verboseNativeEnabled
        if (!enabled && !nativeLibraryTouched) {
            return
        }
        synchronized(stateLock) {
            nativeLibraryTouched = true
            applyNativeConfig(resolvedContext, loggingEnabled, verboseNativeEnabled)
        }
    }

    fun flushAll() {
        activeTree?.flush()
        if (nativeLibraryTouched) {
            runCatching { LibretroDroid.flushLogs() }
        }
    }

    fun clearAllLogs(context: Context? = null) {
        val resolvedContext = context?.applicationContext ?: appContext ?: return
        ioExecutor.execute {
            val prefs = ensurePreferencesInitialized(resolvedContext)
            synchronized(stateLock) {
                val wasEnabled = loggingEnabled
                if (wasEnabled) {
                    activeTree?.close()
                    uprootActiveTreeLocked()
                    if (nativeLibraryTouched) {
                        runCatching { LibretroDroid.configureLogging(null, false, false, false) }
                    }
                }
                LogProcessPaths.clearAllLogs(resolvedContext)
                val nextEpoch = maxOf(lastObservedClearEpoch + 1L, System.currentTimeMillis())
                lastObservedClearEpoch = nextEpoch
                prefs.edit().putLong(PREF_KEY_LOGS_CLEAR_EPOCH, nextEpoch).commit()
                if (wasEnabled) {
                    val appLog = LogProcessPaths.appLogFile(resolvedContext, isMainProcess)
                    val newTree = RollingFileTimberTree(appLog)
                    activeTree = newTree
                    Timber.plant(newTree)
                    newTree.writeRawBanner(
                        TAG,
                        "--- Logs cleared; recording continues (process=${processLabel()}, pid=${Process.myPid()}) ---",
                    )
                    if (nativeLibraryTouched) {
                        applyNativeConfig(resolvedContext, true, verboseNativeEnabled)
                    }
                }
            }
            publishStatus(resolvedContext)
        }
    }

    fun refreshStatus(context: Context? = null) {
        val resolvedContext = context?.applicationContext ?: appContext ?: return
        ioExecutor.execute {
            ensurePreferencesInitialized(resolvedContext)
            publishStatus(resolvedContext)
        }
    }

    fun recordExternalUncaughtCrash(
        thread: Thread,
        throwable: Throwable,
    ) {
        recordUncaughtCrash(thread, throwable)
    }

    private fun ensurePreferencesInitialized(context: Context): SharedPreferences {
        synchronized(initLock) {
            if (prefKeyLogging.isEmpty()) {
                appContext = context.applicationContext
                prefKeyLogging = context.getString(R.string.pref_key_enable_in_app_logging)
                prefKeyVerboseNative = context.getString(R.string.pref_key_enable_verbose_native_logging)
            }
            val existing = sharedPreferences
            if (existing != null) {
                if (!prefsLoaded) {
                    lastObservedClearEpoch = existing.getLong(PREF_KEY_LOGS_CLEAR_EPOCH, 0L)
                    prefsLoaded = true
                }
                return existing
            }
            val prefs = SharedPreferencesHelper.getSharedPreferences(context)
            sharedPreferences = prefs
            lastObservedClearEpoch = prefs.getLong(PREF_KEY_LOGS_CLEAR_EPOCH, 0L)
            prefs.registerOnSharedPreferenceChangeListener(preferenceChangeListener)
            prefsLoaded = true
            return prefs
        }
    }

    private fun syncFromPreferences(reason: String) {
        val ctx = appContext ?: return
        val prefs = ensurePreferencesInitialized(ctx)
        val wantEnabled = prefs.getBoolean(prefKeyLogging, false)
        val wantVerbose = prefs.getBoolean(prefKeyVerboseNative, false)
        val remoteClearEpoch = prefs.getLong(PREF_KEY_LOGS_CLEAR_EPOCH, 0L)

        var stateChanged = false
        synchronized(stateLock) {
            val prevEnabled = loggingEnabled
            val prevVerbose = verboseNativeEnabled
            val remoteCleared = remoteClearEpoch != lastObservedClearEpoch
            if (remoteCleared) {
                lastObservedClearEpoch = remoteClearEpoch
            }
            loggingEnabled = wantEnabled
            verboseNativeEnabled = wantVerbose

            if (remoteCleared && prevEnabled) {
                activeTree?.close()
                uprootActiveTreeLocked()
                if (nativeLibraryTouched) {
                    runCatching { LibretroDroid.configureLogging(null, false, false, false) }
                }
                if (wantEnabled) {
                    attachJulBridgeLocked()
                    val appLog = LogProcessPaths.appLogFile(ctx, isMainProcess)
                    val newTree = RollingFileTimberTree(appLog)
                    activeTree = newTree
                    Timber.plant(newTree)
                    newTree.writeRawBanner(
                        TAG,
                        "--- Logs cleared; recording continues (process=${processLabel()}, pid=${Process.myPid()}) ---",
                    )
                    if (nativeLibraryTouched) {
                        applyNativeConfig(ctx, true, wantVerbose)
                    }
                } else {
                    detachJulBridgeLocked()
                }
                stateChanged = true
            } else if (wantEnabled && !prevEnabled) {
                attachJulBridgeLocked()
                val appLog = LogProcessPaths.appLogFile(ctx, isMainProcess)
                val tree = RollingFileTimberTree(appLog)
                activeTree = tree
                Timber.plant(tree)
                tree.writeRawBanner(
                    TAG,
                    "=== Logging started ($reason, process=${processLabel()}, pid=${Process.myPid()}, " +
                        "version=${versionLabel(ctx)}, verbose=$wantVerbose) ===",
                )
                if (nativeLibraryTouched) {
                    applyNativeConfig(ctx, true, wantVerbose)
                }
                stateChanged = true
            } else if (!wantEnabled && prevEnabled) {
                activeTree?.writeRawBanner(
                    TAG,
                    "=== Logging stopped ($reason, process=${processLabel()}, pid=${Process.myPid()}) ===",
                )
                activeTree?.close()
                uprootActiveTreeLocked()
                detachJulBridgeLocked()
                if (nativeLibraryTouched) {
                    applyNativeConfig(ctx, false, false)
                }
                stateChanged = true
            } else if (wantEnabled && prevVerbose != wantVerbose) {
                activeTree?.writeRawBanner(
                    TAG,
                    "--- Verbose native/GLES logging ${if (wantVerbose) "ENABLED" else "DISABLED"} ($reason) ---",
                )
                if (nativeLibraryTouched) {
                    applyNativeConfig(ctx, true, wantVerbose)
                }
                stateChanged = true
            } else if (prevEnabled != wantEnabled || prevVerbose != wantVerbose || reason == "startup") {
                stateChanged = true
            }
        }
        if (stateChanged) {
            publishStatus(ctx)
        }
    }

    private fun applyNativeConfig(
        context: Context,
        enabled: Boolean,
        verbose: Boolean,
    ) {
        runCatching {
            val nativePath =
                if (enabled) {
                    val file = LogProcessPaths.nativeLogFile(context, isMainProcess)
                    file.parentFile?.mkdirs()
                    file.absolutePath
                } else {
                    null
                }
            LibretroDroid.configureLogging(
                nativePath,
                enabled,
                enabled && verbose,
                enabled && verbose,
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to configure native LibretroDroid logging", err)
        }
    }

    private fun uprootActiveTreeLocked() {
        val tree = activeTree ?: return
        runCatching {
            if (Timber.forest().contains(tree)) {
                Timber.uproot(tree)
            }
        }
        activeTree = null
    }

    private fun attachJulBridgeLocked() {
        if (julHandler != null) return
        val handler = TimberLoggingHandler()
        julHandler = handler
        runCatching {
            Logger.getLogger("").addHandler(handler)
        }
    }

    private fun detachJulBridgeLocked() {
        val handler = julHandler ?: return
        runCatching {
            Logger.getLogger("").removeHandler(handler)
        }
        julHandler = null
    }

    private fun installCrashHandlerLocked() {
        val current = Thread.getDefaultUncaughtExceptionHandler()
        if (current is CrashCapturingExceptionHandler) return
        Thread.setDefaultUncaughtExceptionHandler(CrashCapturingExceptionHandler(current))
    }

    private fun recordUncaughtCrash(
        thread: Thread,
        throwable: Throwable,
    ) {
        val ctx = appContext ?: return
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val pid = Process.myPid()
        val tid = Process.myTid()
        val process = processLabel()
        val stack = Log.getStackTraceString(throwable)
        val header =
            "=== UNCAUGHT EXCEPTION $timestamp ($process, pid=$pid, tid=$tid, thread=${thread.name}) ===\n$stack\n"

        runCatching {
            synchronized(initLock) {
                val crashFile = LogProcessPaths.crashLogFile(ctx)
                crashFile.parentFile?.mkdirs()
                rotateCrashFileIfNeeded(crashFile)
                FileOutputStream(crashFile, true).use { fos ->
                    fos.write(header.toByteArray(StandardCharsets.UTF_8))
                    fos.flush()
                }
            }
        }

        if (loggingEnabled) {
            runCatching {
                val summary = "${throwable.javaClass.simpleName}: ${throwable.message.orEmpty()}"
                activeTree?.writeRawBanner(
                    "CrashHandler",
                    "Uncaught crash on thread ${thread.name}: $summary",
                )
            }
        }
        flushAll()
    }

    private fun rotateCrashFileIfNeeded(crashFile: File) {
        if (!crashFile.exists() || crashFile.length() < 2L * 1024L * 1024L) return
        val backup = File("${crashFile.absolutePath}.1")
        if (backup.exists()) backup.delete()
        crashFile.renameTo(backup)
    }

    private fun processLabel(): String = if (isMainProcess) "main" else ":game"

    private fun versionLabel(context: Context): String {
        return runCatching {
            val pkgInfo =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(
                        context.packageName,
                        PackageManager.PackageInfoFlags.of(0L),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(context.packageName, 0)
                }
            val code =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pkgInfo.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    pkgInfo.versionCode.toLong()
                }
            "${pkgInfo.versionName ?: "?"} ($code)"
        }.getOrDefault("unknown")
    }

    private fun publishStatus(context: Context) {
        _statusFlow.value =
            LoggingStatus(
                isLoggingEnabled = loggingEnabled,
                isVerboseNativeEnabled = verboseNativeEnabled,
                storedBytes = LogProcessPaths.totalLogBytes(context),
                revision = revisionCounter.incrementAndGet(),
            )
    }

    private class CrashCapturingExceptionHandler(
        private val delegate: Thread.UncaughtExceptionHandler?,
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(
            thread: Thread,
            throwable: Throwable,
        ) {
            recordUncaughtCrash(thread, throwable)
            delegate?.uncaughtException(thread, throwable)
        }
    }
}

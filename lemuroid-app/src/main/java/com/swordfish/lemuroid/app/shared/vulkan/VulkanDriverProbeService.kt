package com.swordfish.lemuroid.app.shared.vulkan

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.lib.logging.AppLoggingManager
import com.swordfish.lemuroid.lib.vulkan.GpuDriverManager
import com.swordfish.lemuroid.lib.vulkan.GpuDriverTestStatus
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.VulkanSupportInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.util.concurrent.Executors

class VulkanDriverProbeService : Service() {
    private val workerExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val incomingHandler =
        object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(msg: Message) {
                if (msg.what != MSG_PROBE_DRIVER) {
                    super.handleMessage(msg)
                    return
                }
                val replyTo = msg.replyTo
                val driverId = msg.data?.getString(EXTRA_DRIVER_ID)
                workerExecutor.execute {
                    val replyBundle = runProbeInProcess(driverId)
                    runCatching {
                        val reply =
                            Message.obtain(null, MSG_PROBE_RESULT).apply {
                                data = replyBundle
                            }
                        replyTo?.send(reply)
                    }.onFailure {
                        Timber.w(it, "Failed to send Vulkan probe reply")
                    }
                    AppLoggingManager.flushAll()
                    mainHandler.postDelayed({ Process.killProcess(Process.myPid()) }, PROCESS_EXIT_DELAY_MS)
                }
            }
        }

    private val serviceMessenger = Messenger(incomingHandler)

    override fun onBind(intent: Intent?): IBinder = serviceMessenger.binder

    override fun onUnbind(intent: Intent?): Boolean {
        mainHandler.post { Process.killProcess(Process.myPid()) }
        return false
    }

    private fun runProbeInProcess(driverId: String?): Bundle {
        AppLoggingManager.ensureNativeLoggingConfigured(applicationContext)
        val isCustom = !driverId.isNullOrBlank() && driverId != GameProfileConfig.GPU_DRIVER_SYSTEM
        if (isCustom) {
            val config = GpuDriverManager(applicationContext).resolveNativeLaunchConfig(driverId)
            if (config == null) {
                return Bundle().apply {
                    putBoolean(KEY_HAS_INFO, false)
                    putString(KEY_ERROR, "driver-not-found")
                }
            }
            val configured =
                runCatching {
                    LibretroDroid.configureCustomVulkanDriver(
                        config.hookLibDir,
                        config.tmpLibDir,
                        config.customDriverDir,
                        config.customDriverName,
                        config.fileRedirectDir,
                        true,
                    )
                }.getOrDefault(false)
            if (!configured) {
                return Bundle().apply {
                    putBoolean(KEY_HAS_INFO, false)
                    putString(KEY_ERROR, "configure-failed")
                }
            }
        }

        val info = runCatching { LibretroDroid.queryVulkanSupport() }.getOrNull()
            ?: return Bundle().apply {
                putBoolean(KEY_HAS_INFO, false)
                putString(KEY_ERROR, "probe-null")
            }

        return Bundle().apply {
            putBoolean(KEY_HAS_INFO, true)
            putBoolean(KEY_AVAILABLE, info.available)
            putString(KEY_FAILURE_REASON, info.failureReason)
            putInt(KEY_LOADER_VERSION, info.loaderVersion)
            putInt(KEY_INSTANCE_VERSION, info.instanceVersion)
            putInt(KEY_DEVICE_API_VERSION, info.deviceApiVersion)
            putInt(KEY_EFFECTIVE_API_VERSION, info.effectiveApiVersion)
            putLong(KEY_DRIVER_VERSION, info.driverVersion)
            putInt(KEY_VENDOR_ID, info.vendorId)
            putInt(KEY_DEVICE_ID, info.deviceId)
            putInt(KEY_DEVICE_TYPE, info.deviceType)
            putString(KEY_DEVICE_NAME, info.deviceName)
            putBoolean(KEY_SWAPCHAIN, info.swapchain)
            putBoolean(KEY_STORAGE16, info.storage16)
            putBoolean(KEY_STORAGE8, info.storage8)
            putBoolean(KEY_FLOAT16_INT8, info.float16Int8)
            putBoolean(KEY_TIMELINE_SEMAPHORE, info.timelineSemaphore)
            putBoolean(KEY_EXTERNAL_MEMORY_HOST, info.externalMemoryHost)
            putString(KEY_FLAG_SOURCES, info.flagSources)
            putString(KEY_DRIVER_NAME, info.driverName)
            putString(KEY_DRIVER_INFO, info.driverInfo)
            putBoolean(KEY_CUSTOM_REQUESTED, info.customDriverRequested)
            putBoolean(KEY_CUSTOM_LOADED, info.customDriverLoaded)
        }
    }

    companion object {
        internal const val MSG_PROBE_DRIVER = 1
        internal const val MSG_PROBE_RESULT = 2
        internal const val EXTRA_DRIVER_ID = "driver_id"
        private const val PROCESS_EXIT_DELAY_MS = 150L

        internal const val KEY_HAS_INFO = "has_info"
        internal const val KEY_ERROR = "error"
        internal const val KEY_AVAILABLE = "available"
        internal const val KEY_FAILURE_REASON = "failure_reason"
        internal const val KEY_LOADER_VERSION = "loader_version"
        internal const val KEY_INSTANCE_VERSION = "instance_version"
        internal const val KEY_DEVICE_API_VERSION = "device_api_version"
        internal const val KEY_EFFECTIVE_API_VERSION = "effective_api_version"
        internal const val KEY_DRIVER_VERSION = "driver_version"
        internal const val KEY_VENDOR_ID = "vendor_id"
        internal const val KEY_DEVICE_ID = "device_id"
        internal const val KEY_DEVICE_TYPE = "device_type"
        internal const val KEY_DEVICE_NAME = "device_name"
        internal const val KEY_SWAPCHAIN = "swapchain"
        internal const val KEY_STORAGE16 = "storage16"
        internal const val KEY_STORAGE8 = "storage8"
        internal const val KEY_FLOAT16_INT8 = "float16_int8"
        internal const val KEY_TIMELINE_SEMAPHORE = "timeline_semaphore"
        internal const val KEY_EXTERNAL_MEMORY_HOST = "external_memory_host"
        internal const val KEY_FLAG_SOURCES = "flag_sources"
        internal const val KEY_DRIVER_NAME = "driver_name"
        internal const val KEY_DRIVER_INFO = "driver_info"
        internal const val KEY_CUSTOM_REQUESTED = "custom_requested"
        internal const val KEY_CUSTOM_LOADED = "custom_loaded"
    }
}

object VulkanDriverProbeClient {
    internal const val PROBE_TIMEOUT_MS = 8_000L
    private const val PROBE_EXIT_SETTLE_MS = 220L
    private val probeMutex = Mutex()

    sealed class ProbeOutcome {
        data class Success(val info: VulkanSupportInfo) : ProbeOutcome()

        data class Failed(val reason: String, val info: VulkanSupportInfo? = null) : ProbeOutcome()

        data object Crashed : ProbeOutcome()

        data object TimedOut : ProbeOutcome()
    }

    suspend fun probeDriver(
        context: Context,
        driverId: String?,
    ): ProbeOutcome =
        probeMutex.withLock {
            withContext(Dispatchers.IO) {
                val appContext = context.applicationContext
                val isCustom = !driverId.isNullOrBlank() && driverId != GameProfileConfig.GPU_DRIVER_SYSTEM
                val manager = GpuDriverManager(appContext)
                val driver = if (isCustom) manager.findDriver(driverId) else null
                if (isCustom && driver == null) {
                    return@withContext ProbeOutcome.Failed("driver-not-found")
                }

                var outcome = executeIsolatedProbe(appContext, driverId)
                if (outcome is ProbeOutcome.Failed && outcome.reason == "configure-failed") {
                    delay(PROBE_EXIT_SETTLE_MS)
                    outcome = executeIsolatedProbe(appContext, driverId)
                }
                persistOutcome(
                    appContext,
                    manager,
                    driver?.id,
                    driver?.cacheKey ?: VulkanDeviceState.SYSTEM_DRIVER_KEY,
                    outcome,
                )
                delay(PROBE_EXIT_SETTLE_MS)
                outcome
            }
        }

    private suspend fun executeIsolatedProbe(
        appContext: Context,
        driverId: String?,
    ): ProbeOutcome {
        val resultDeferred = CompletableDeferred<ProbeOutcome>()
        val isCustom = !driverId.isNullOrBlank() && driverId != GameProfileConfig.GPU_DRIVER_SYSTEM

        val replyHandler =
            object : Handler(Looper.getMainLooper()) {
                override fun handleMessage(msg: Message) {
                    if (msg.what != VulkanDriverProbeService.MSG_PROBE_RESULT) {
                        super.handleMessage(msg)
                        return
                    }
                    val bundle = msg.data
                    if (bundle == null || !bundle.getBoolean(VulkanDriverProbeService.KEY_HAS_INFO, false)) {
                        val err = bundle?.getString(VulkanDriverProbeService.KEY_ERROR) ?: "probe-failed"
                        resultDeferred.complete(ProbeOutcome.Failed(err))
                        return
                    }
                    val info =
                        VulkanSupportInfo(
                            available = bundle.getBoolean(VulkanDriverProbeService.KEY_AVAILABLE, false),
                            failureReason = bundle.getString(VulkanDriverProbeService.KEY_FAILURE_REASON).orEmpty(),
                            loaderVersion = bundle.getInt(VulkanDriverProbeService.KEY_LOADER_VERSION, 0),
                            instanceVersion = bundle.getInt(VulkanDriverProbeService.KEY_INSTANCE_VERSION, 0),
                            deviceApiVersion = bundle.getInt(VulkanDriverProbeService.KEY_DEVICE_API_VERSION, 0),
                            effectiveApiVersion = bundle.getInt(VulkanDriverProbeService.KEY_EFFECTIVE_API_VERSION, 0),
                            driverVersion = bundle.getLong(VulkanDriverProbeService.KEY_DRIVER_VERSION, 0L),
                            vendorId = bundle.getInt(VulkanDriverProbeService.KEY_VENDOR_ID, 0),
                            deviceId = bundle.getInt(VulkanDriverProbeService.KEY_DEVICE_ID, 0),
                            deviceType = bundle.getInt(VulkanDriverProbeService.KEY_DEVICE_TYPE, -1),
                            deviceName = bundle.getString(VulkanDriverProbeService.KEY_DEVICE_NAME).orEmpty(),
                            swapchain = bundle.getBoolean(VulkanDriverProbeService.KEY_SWAPCHAIN, false),
                            storage16 = bundle.getBoolean(VulkanDriverProbeService.KEY_STORAGE16, false),
                            storage8 = bundle.getBoolean(VulkanDriverProbeService.KEY_STORAGE8, false),
                            float16Int8 = bundle.getBoolean(VulkanDriverProbeService.KEY_FLOAT16_INT8, false),
                            timelineSemaphore = bundle.getBoolean(VulkanDriverProbeService.KEY_TIMELINE_SEMAPHORE, false),
                            externalMemoryHost = bundle.getBoolean(VulkanDriverProbeService.KEY_EXTERNAL_MEMORY_HOST, false),
                            flagSources = bundle.getString(VulkanDriverProbeService.KEY_FLAG_SOURCES).orEmpty(),
                            driverName = bundle.getString(VulkanDriverProbeService.KEY_DRIVER_NAME).orEmpty(),
                            driverInfo = bundle.getString(VulkanDriverProbeService.KEY_DRIVER_INFO).orEmpty(),
                            customDriverRequested = bundle.getBoolean(VulkanDriverProbeService.KEY_CUSTOM_REQUESTED, false),
                            customDriverLoaded = bundle.getBoolean(VulkanDriverProbeService.KEY_CUSTOM_LOADED, false),
                        )
                    if (info.available && (!isCustom || info.customDriverLoaded)) {
                        resultDeferred.complete(ProbeOutcome.Success(info))
                    } else {
                        val reason =
                            info.failureReason.ifBlank {
                                if (isCustom && !info.customDriverLoaded) "custom-driver-fallback" else "unavailable"
                            }
                        resultDeferred.complete(ProbeOutcome.Failed(reason, info))
                    }
                }
            }
        val replyMessenger = Messenger(replyHandler)

        val connection =
            object : ServiceConnection {
                override fun onServiceConnected(
                    name: ComponentName?,
                    service: IBinder?,
                ) {
                    if (service == null) {
                        resultDeferred.complete(ProbeOutcome.Failed("null-binder"))
                        return
                    }
                    runCatching {
                        val msg =
                            Message.obtain(null, VulkanDriverProbeService.MSG_PROBE_DRIVER).apply {
                                replyTo = replyMessenger
                                data =
                                    Bundle().apply {
                                        putString(VulkanDriverProbeService.EXTRA_DRIVER_ID, driverId)
                                    }
                            }
                        Messenger(service).send(msg)
                    }.onFailure {
                        Timber.w(it, "Failed sending probe message to :vkprobe")
                        resultDeferred.complete(ProbeOutcome.Crashed)
                    }
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    if (!resultDeferred.isCompleted) {
                        Timber.w(":vkprobe disconnected before replying (native driver crash)")
                        resultDeferred.complete(ProbeOutcome.Crashed)
                    }
                }

                override fun onBindingDied(name: ComponentName?) {
                    if (!resultDeferred.isCompleted) {
                        Timber.w(":vkprobe binding died before replying (native driver crash)")
                        resultDeferred.complete(ProbeOutcome.Crashed)
                    }
                }
            }

        val intent = Intent(appContext, VulkanDriverProbeService::class.java)
        val bound =
            runCatching {
                appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            }.getOrDefault(false)
        if (!bound) {
            return ProbeOutcome.Failed("bind-failed")
        }

        return try {
            withTimeoutOrNull(PROBE_TIMEOUT_MS) {
                resultDeferred.await()
            } ?: ProbeOutcome.TimedOut
        } finally {
            runCatching { appContext.unbindService(connection) }
        }
    }

    private fun persistOutcome(
        appContext: Context,
        manager: GpuDriverManager,
        driverId: String?,
        driverKey: String,
        outcome: ProbeOutcome,
    ) {
        when (outcome) {
            is ProbeOutcome.Success -> {
                val info = outcome.info
                VulkanDeviceState.storeProbe(
                    context = appContext,
                    available = true,
                    reason = "",
                    driverVersion = info.driverVersion,
                    features = VulkanCoreRegistry.DeviceFeatures.from(info),
                    vendorId = info.vendorId,
                    deviceName = info.deviceName,
                    driverName = info.driverName,
                    driverInfo = info.driverInfo,
                    customDriverLoaded = info.customDriverLoaded,
                    deviceApiVersion = info.deviceApiVersion,
                    driverKey = driverKey,
                )
                if (driverId != null) {
                    manager.updateTestResult(
                        id = driverId,
                        status = GpuDriverTestStatus.PASSED,
                        apiVersion = info.deviceApiVersion.takeIf { it > 0 } ?: info.effectiveApiVersion,
                        driverName = info.driverName.ifBlank { info.deviceName },
                        driverInfo = info.driverInfo,
                        failureReason = "",
                    )
                }
            }

            is ProbeOutcome.Failed -> {
                val info = outcome.info
                VulkanDeviceState.storeProbe(
                    context = appContext,
                    available = false,
                    reason = outcome.reason,
                    driverVersion = info?.driverVersion,
                    features = info?.let { VulkanCoreRegistry.DeviceFeatures.from(it) },
                    vendorId = info?.vendorId,
                    deviceName = info?.deviceName,
                    driverName = info?.driverName,
                    driverInfo = info?.driverInfo,
                    customDriverLoaded = info?.customDriverLoaded == true,
                    deviceApiVersion = info?.deviceApiVersion,
                    driverKey = driverKey,
                )
                if (driverId != null) {
                    manager.updateTestResult(
                        id = driverId,
                        status = GpuDriverTestStatus.FAILED,
                        apiVersion = info?.deviceApiVersion ?: 0,
                        driverName = info?.driverName.orEmpty(),
                        driverInfo = info?.driverInfo.orEmpty(),
                        failureReason = outcome.reason,
                    )
                }
            }

            ProbeOutcome.Crashed -> {
                VulkanDeviceState.storeProbe(
                    context = appContext,
                    available = false,
                    reason = "probe crashed",
                    driverVersion = null,
                    features = null,
                    driverKey = driverKey,
                )
                if (driverId != null) {
                    manager.updateTestResult(
                        id = driverId,
                        status = GpuDriverTestStatus.CRASHED,
                        failureReason = "native-crash",
                    )
                }
            }

            ProbeOutcome.TimedOut -> {
                if (driverId != null) {
                    val reason = VulkanDeviceState.PROBE_TIMED_OUT_REASON
                    VulkanDeviceState.storeProbe(
                        context = appContext,
                        available = false,
                        reason = reason,
                        driverVersion = null,
                        features = null,
                        driverKey = driverKey,
                    )
                    manager.updateTestResult(
                        id = driverId,
                        status = GpuDriverTestStatus.FAILED,
                        failureReason = reason,
                    )
                }
            }
        }
    }
}

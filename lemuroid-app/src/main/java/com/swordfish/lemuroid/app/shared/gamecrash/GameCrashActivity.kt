package com.swordfish.lemuroid.app.shared.gamecrash

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.bios.BiosSettingsViewModel
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.shared.logging.DiagnosticsExporter
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.shared.settings.ScreenRotation
import com.swordfish.lemuroid.app.shared.vulkan.VulkanDeviceState
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.bios.VitaFirmware
import com.swordfish.lemuroid.lib.library.CoreID
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import com.swordfish.lemuroid.lib.vulkan.GpuDriverManager
import kotlinx.coroutines.launch
import timber.log.Timber

class GameCrashActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ScreenRotation.apply(this)

        val initialMessage = intent.getStringExtra(EXTRA_MESSAGE)
        val messageDetail = intent.getStringExtra(EXTRA_MESSAGE_DETAIL)
        val isMissingBios = intent.getBooleanExtra(EXTRA_IS_MISSING_BIOS, false)
        val vulkanBlockedCore =
            intent.getStringExtra(EXTRA_VULKAN_BLOCKED_CORE)
                ?.let { name -> runCatching { CoreID.valueOf(name) }.getOrNull() }
        val customGpuDriverId = intent.getStringExtra(EXTRA_CUSTOM_GPU_DRIVER_ID)?.takeIf { it.isNotBlank() }
        val customGpuDriverName = intent.getStringExtra(EXTRA_CUSTOM_GPU_DRIVER_NAME)?.takeIf { it.isNotBlank() }
        val systemId = intent.getStringExtra(EXTRA_SYSTEM_ID)?.takeIf { it.isNotBlank() }
        val gameId =
            if (intent.hasExtra(EXTRA_GAME_ID)) {
                intent.getIntExtra(EXTRA_GAME_ID, -1).takeIf { it >= 0 }
            } else {
                null
            }
        Timber.e(
            "GameCrashActivity displayed (missingBios=%b, customDriver=%s): %s | %s",
            isMissingBios,
            customGpuDriverName ?: "none",
            initialMessage,
            messageDetail,
        )

        setContent {
            AppTheme {
                GameCrashScreen(
                    initialMessage = initialMessage,
                    messageDetail = messageDetail,
                    isMissingBios = isMissingBios,
                    vulkanBlockedCore = vulkanBlockedCore,
                    customGpuDriverId = customGpuDriverId,
                    systemId = systemId,
                    gameId = gameId,
                )
            }
        }
    }

    companion object {
        private const val EXTRA_MESSAGE = "EXTRA_MESSAGE"
        private const val EXTRA_MESSAGE_DETAIL = "EXTRA_MESSAGE_DETAIL"
        private const val EXTRA_IS_MISSING_BIOS = "EXTRA_IS_MISSING_BIOS"
        private const val EXTRA_VULKAN_BLOCKED_CORE = "EXTRA_VULKAN_BLOCKED_CORE"
        private const val EXTRA_CUSTOM_GPU_DRIVER_ID = "EXTRA_CUSTOM_GPU_DRIVER_ID"
        private const val EXTRA_CUSTOM_GPU_DRIVER_NAME = "EXTRA_CUSTOM_GPU_DRIVER_NAME"
        private const val EXTRA_SYSTEM_ID = "EXTRA_SYSTEM_ID"
        private const val EXTRA_GAME_ID = "EXTRA_GAME_ID"

        fun launch(
            activity: Activity,
            message: String,
            messageDetail: String?,
            isMissingBios: Boolean = false,
            vulkanBlockedCore: String? = null,
            customGpuDriverId: String? = null,
            customGpuDriverName: String? = null,
            systemId: String? = null,
            gameId: Int? = null,
        ) {
            val intent =
                Intent(activity, GameCrashActivity::class.java).apply {
                    putExtra(EXTRA_MESSAGE, message)
                    putExtra(EXTRA_MESSAGE_DETAIL, messageDetail)
                    putExtra(EXTRA_IS_MISSING_BIOS, isMissingBios)
                    putExtra(EXTRA_VULKAN_BLOCKED_CORE, vulkanBlockedCore)
                    putExtra(EXTRA_CUSTOM_GPU_DRIVER_ID, customGpuDriverId)
                    putExtra(EXTRA_CUSTOM_GPU_DRIVER_NAME, customGpuDriverName)
                    putExtra(EXTRA_SYSTEM_ID, systemId)
                    if (gameId != null) {
                        putExtra(EXTRA_GAME_ID, gameId)
                    }
                }
            activity.startActivity(intent)
        }
    }
}

private val LINK_REGEX = Regex("https://\\S+")

@Composable
private fun LinkedMessage(message: String) {
    val uriHandler = LocalUriHandler.current
    val linkStyle =
        SpanStyle(
            color = MaterialTheme.colorScheme.primary,
            textDecoration = TextDecoration.Underline,
        )
    val text =
        buildAnnotatedString {
            var start = 0
            LINK_REGEX.findAll(message).forEach { match ->
                val url = match.value.trimEnd('.', ',', ')', ';')
                append(message.substring(start, match.range.first))
                pushStringAnnotation(LINK_TAG, url)
                withStyle(linkStyle) { append(url) }
                pop()
                start = match.range.first + url.length
            }
            append(message.substring(start))
        }
    ClickableText(
        text = text,
        style =
            MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            ),
        onClick = { offset ->
            text.getStringAnnotations(LINK_TAG, offset, offset).firstOrNull()?.let {
                runCatching { uriHandler.openUri(it.item) }
            }
        },
    )
}

private const val LINK_TAG = "link"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameCrashScreen(
    initialMessage: String?,
    messageDetail: String?,
    isMissingBios: Boolean,
    vulkanBlockedCore: CoreID?,
    customGpuDriverId: String?,
    systemId: String?,
    gameId: Int?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var primaryMessage by rememberSaveable(initialMessage) { mutableStateOf(initialMessage) }
    var importProgressNote by rememberSaveable(initialMessage) { mutableStateOf<String?>(null) }
    var isImporting by remember { mutableStateOf(false) }
    var vulkanRetryAllowed by rememberSaveable(vulkanBlockedCore) { mutableStateOf(false) }
    var switchedToSystemDriver by rememberSaveable(customGpuDriverId) { mutableStateOf(false) }
    var isExportingLogs by remember { mutableStateOf(false) }
    var pendingLogFileName by rememberSaveable { mutableStateOf(DiagnosticsExporter.defaultZipFileName()) }

    val saveLogsLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/zip"),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            isExportingLogs = true
            scope.launch {
                runCatching {
                    DiagnosticsExporter.exportZipToUri(context.applicationContext, uri, pendingLogFileName)
                }.onSuccess { summary ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.logging_saved_toast, summary.fileName),
                        Toast.LENGTH_SHORT,
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.logging_export_failed, err.message ?: context.getString(R.string.backup_unknown_error)),
                        Toast.LENGTH_LONG,
                    ).show()
                }
                isExportingLogs = false
            }
        }

    val importBiosLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isEmpty()) return@rememberLauncherForActivityResult
            isImporting = true
            scope.launch {
                val biosManager = BiosManager(DirectoriesManager(context.applicationContext))
                val result = biosManager.importBiosFromUris(context.applicationContext, uris)
                val imported = result.imported
                isImporting = false

                val isPs2Prompt =
                    initialMessage == context.getString(R.string.ps2_error_missing_bios) ||
                        initialMessage == context.getString(R.string.ps2_error_not_started)
                val feedback =
                    BiosSettingsViewModel.formatImportMessage(
                        context,
                        if (isPs2Prompt) result else result.copy(ps2Refusal = null),
                    )
                Toast.makeText(context, feedback, Toast.LENGTH_LONG).show()
                if (isPs2Prompt && imported.none { it.systemID == SystemID.PS2 }) {
                    importProgressNote = BiosSettingsViewModel.formatPs2ImportProblem(context, result)
                } else if (imported.isNotEmpty()) {
                    val names =
                        imported.joinToString(", ") {
                            if (it.systemID == SystemID.PS2) it.description else it.libretroFileName
                        }
                    val importedVita = imported.any { VitaFirmware.isFirmwareFile(it.libretroFileName) }
                    val isVitaFirmwarePrompt = LINK_REGEX.containsMatchIn(initialMessage.orEmpty())
                    val remainingVita =
                        if (importedVita || isVitaFirmwarePrompt) {
                            val systemDir = DirectoriesManager(context.applicationContext).getSystemDirectory()
                            VitaFirmware.ALL.filterNot { VitaFirmware.isAvailable(systemDir, it) }
                        } else {
                            emptyList()
                        }
                    if (remainingVita.isEmpty()) {
                        importProgressNote = null
                        primaryMessage = context.getString(R.string.game_crash_import_bios_done, names)
                    } else {
                        val readyCount = VitaFirmware.ALL.size - remainingVita.size
                        importProgressNote =
                            context.getString(
                                R.string.game_crash_import_vita_progress,
                                feedback,
                                readyCount,
                                VitaFirmware.ALL.size,
                            )
                    }
                }
            }
        }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_warning),
                contentDescription = null,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
                modifier = Modifier.size(64.dp),
            )

            if (!primaryMessage.isNullOrEmpty() && LINK_REGEX.containsMatchIn(primaryMessage.orEmpty())) {
                Spacer(modifier = Modifier.height(16.dp))
                LinkedMessage(primaryMessage.orEmpty())
            } else if (!primaryMessage.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = primaryMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
            }

            if (!importProgressNote.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = importProgressNote.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }

            if (!messageDetail.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = messageDetail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            if (isMissingBios) {
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    enabled = !isImporting,
                    onClick = {
                        runCatching {
                            importBiosLauncher.launch(arrayOf("*/*"))
                        }.onFailure {
                            Toast.makeText(
                                context,
                                R.string.settings_bios_picker_unavailable,
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                ) {
                    Text(
                        text =
                            stringResource(
                                id =
                                    if (isImporting) {
                                        R.string.settings_bios_importing
                                    } else {
                                        R.string.game_crash_import_bios
                                    },
                            ),
                    )
                }
            }

            if (customGpuDriverId != null) {
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    enabled = !switchedToSystemDriver,
                    onClick = {
                        val prefs = SharedPreferencesHelper.getSharedPreferences(context.applicationContext)
                        GameProfileConfig.resetEffectiveGpuDriverToSystem(
                            prefs = prefs,
                            gameId = gameId,
                            systemId = systemId,
                            globalKey = context.getString(R.string.pref_key_gpu_driver),
                            failingDriverId = customGpuDriverId,
                            commit = true,
                        )
                        if (vulkanBlockedCore != null) {
                            val failingDriverKey =
                                GpuDriverManager(context.applicationContext)
                                    .findDriver(customGpuDriverId)
                                    ?.cacheKey
                            if (failingDriverKey != null) {
                                VulkanDeviceState.clearBlock(
                                    context.applicationContext,
                                    vulkanBlockedCore,
                                    failingDriverKey,
                                )
                            }
                        }
                        switchedToSystemDriver = true
                        primaryMessage = context.getString(R.string.game_crash_switched_to_system_driver_done)
                    },
                ) {
                    Text(text = stringResource(id = R.string.game_crash_switch_to_system_driver))
                }
            } else if (vulkanBlockedCore != null) {
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    enabled = !vulkanRetryAllowed,
                    onClick = {
                        VulkanDeviceState.clearBlock(
                            context.applicationContext,
                            vulkanBlockedCore,
                            VulkanDeviceState.SYSTEM_DRIVER_KEY,
                        )
                        vulkanRetryAllowed = true
                        primaryMessage =
                            context.getString(
                                R.string.game_crash_vulkan_try_again_done,
                                vulkanBlockedCore.coreDisplayName,
                            )
                    },
                ) {
                    Text(text = stringResource(id = R.string.settings_graphics_api_try_again))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    enabled = !isExportingLogs,
                    onClick = {
                        val fileName = DiagnosticsExporter.defaultZipFileName()
                        pendingLogFileName = fileName
                        runCatching {
                            saveLogsLauncher.launch(fileName)
                        }.onFailure { err ->
                            Toast.makeText(
                                context,
                                context.getString(R.string.logging_export_failed, err.message ?: "picker unavailable"),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                ) {
                    Text(text = stringResource(id = R.string.logging_save_zip))
                }
                OutlinedButton(
                    enabled = !isExportingLogs,
                    onClick = {
                        isExportingLogs = true
                        scope.launch {
                            runCatching {
                                DiagnosticsExporter.createShareIntent(context.applicationContext)
                            }.onSuccess { (intent, _) ->
                                runCatching {
                                    context.startActivity(intent)
                                }.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        context.getString(
                                            R.string.logging_export_failed,
                                            err.message ?: "share unavailable",
                                        ),
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.logging_export_failed, err.message ?: "share failed"),
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                            isExportingLogs = false
                        }
                    },
                ) {
                    Text(text = stringResource(id = R.string.logging_share_logs))
                }
            }
        }
    }
}

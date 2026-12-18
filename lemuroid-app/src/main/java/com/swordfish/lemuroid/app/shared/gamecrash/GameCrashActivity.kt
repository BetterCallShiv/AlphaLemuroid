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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.bios.BiosSettingsViewModel
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.shared.logging.DiagnosticsExporter
import com.swordfish.lemuroid.lib.bios.BiosManager
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.launch
import timber.log.Timber

class GameCrashActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val initialMessage = intent.getStringExtra(EXTRA_MESSAGE)
        val messageDetail = intent.getStringExtra(EXTRA_MESSAGE_DETAIL)
        val isMissingBios = intent.getBooleanExtra(EXTRA_IS_MISSING_BIOS, false)
        Timber.e("GameCrashActivity displayed (missingBios=%b): %s | %s", isMissingBios, initialMessage, messageDetail)

        setContent {
            AppTheme {
                GameCrashScreen(
                    initialMessage = initialMessage,
                    messageDetail = messageDetail,
                    isMissingBios = isMissingBios,
                )
            }
        }
    }

    companion object {
        private const val EXTRA_MESSAGE = "EXTRA_MESSAGE"
        private const val EXTRA_MESSAGE_DETAIL = "EXTRA_MESSAGE_DETAIL"
        private const val EXTRA_IS_MISSING_BIOS = "EXTRA_IS_MISSING_BIOS"

        fun launch(
            activity: Activity,
            message: String,
            messageDetail: String?,
            isMissingBios: Boolean = false,
        ) {
            val intent =
                Intent(activity, GameCrashActivity::class.java).apply {
                    putExtra(EXTRA_MESSAGE, message)
                    putExtra(EXTRA_MESSAGE_DETAIL, messageDetail)
                    putExtra(EXTRA_IS_MISSING_BIOS, isMissingBios)
                }
            activity.startActivity(intent)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameCrashScreen(
    initialMessage: String?,
    messageDetail: String?,
    isMissingBios: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var primaryMessage by remember(initialMessage) { mutableStateOf(initialMessage) }
    var isImporting by remember { mutableStateOf(false) }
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
                        context.getString(R.string.logging_export_failed, err.message ?: "unknown error"),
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
                val imported = biosManager.importBiosFromUris(context.applicationContext, uris)
                isImporting = false

                val feedback = BiosSettingsViewModel.formatImportMessage(context, imported)
                Toast.makeText(context, feedback, Toast.LENGTH_LONG).show()
                if (imported.isNotEmpty()) {
                    val names = imported.joinToString(", ") { it.libretroFileName }
                    primaryMessage = context.getString(R.string.game_crash_import_bios_done, names)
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

            if (!primaryMessage.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = primaryMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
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

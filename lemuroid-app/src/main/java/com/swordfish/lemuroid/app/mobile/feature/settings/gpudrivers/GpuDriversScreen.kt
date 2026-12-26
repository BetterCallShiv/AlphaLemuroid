package com.swordfish.lemuroid.app.mobile.feature.settings.gpudrivers

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.shared.settings.GameProfileConfig
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.lib.vulkan.GpuDriverTestStatus
import com.swordfish.lemuroid.lib.vulkan.InstalledGpuDriver
import com.swordfish.libretrodroid.VulkanSupportInfo

@Composable
fun GpuDriversScreen(
    modifier: Modifier = Modifier,
    viewModel: GpuDriversViewModel,
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var pendingDeleteDriver by remember { mutableStateOf<InstalledGpuDriver?>(null) }

    val importLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.importDriver(uri)
            }
        }

    LaunchedEffect(uiState.toastMessage) {
        val message = uiState.toastMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        viewModel.consumeToast()
    }

    LemuroidSettingsPage(modifier = modifier) {
        if (!uiState.isDeviceEligible) {
            LemuroidCardSettingsGroup(
                title = { Text(text = stringResource(R.string.settings_gpu_driver_device_gpu_header)) },
            ) {
                Text(
                    text = stringResource(R.string.settings_gpu_driver_unsupported_banner),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            return@LemuroidSettingsPage
        }

        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(R.string.settings_gpu_driver_device_gpu_header)) },
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = uiState.systemGpuName.ifBlank { stringResource(R.string.settings_gpu_driver_system) },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (uiState.systemGpuDetail.isNotBlank()) {
                            Text(
                                text = uiState.systemGpuDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (uiState.isProbingSystem) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                }
                Button(
                    enabled = !uiState.isImporting,
                    onClick = {
                        runCatching {
                            importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        }.onFailure {
                            Toast.makeText(
                                context,
                                R.string.settings_gpu_driver_picker_unavailable,
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (uiState.isImporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.settings_gpu_driver_importing))
                    } else {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.settings_gpu_driver_import_button))
                    }
                }
            }
        }

        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(R.string.settings_gpu_driver_installed_header)) },
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.selectGlobalDriver(GameProfileConfig.GPU_DRIVER_SYSTEM) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = uiState.selectedGlobalDriverId == GameProfileConfig.GPU_DRIVER_SYSTEM,
                    onClick = { viewModel.selectGlobalDriver(GameProfileConfig.GPU_DRIVER_SYSTEM) },
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_gpu_driver_system_default),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    if (uiState.systemDriverShortLabel.isNotBlank()) {
                        Text(
                            text = uiState.systemDriverShortLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            uiState.drivers.forEach { driver ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                InstalledGpuDriverRow(
                    driver = driver,
                    selected = uiState.selectedGlobalDriverId == driver.id,
                    isTestingThis = uiState.testingDriverId == driver.id,
                    isAnyTesting = uiState.testingDriverId != null,
                    onSelect = { viewModel.selectGlobalDriver(driver.id) },
                    onTest = { viewModel.testDriver(driver) },
                    onDelete = { pendingDeleteDriver = driver },
                )
            }
        }

        Text(
            text = stringResource(R.string.settings_gpu_driver_footer_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
    }

    pendingDeleteDriver?.let { driver ->
        val refCount = remember(driver.id) { viewModel.countDriverReferences(driver.id) }
        val message =
            if (refCount > 0) {
                stringResource(R.string.settings_gpu_driver_delete_message_with_refs, driver.name, refCount)
            } else {
                stringResource(R.string.settings_gpu_driver_delete_message, driver.name)
            }
        LemuroidAlertDialog(
            onDismissRequest = { pendingDeleteDriver = null },
            title = { Text(text = stringResource(R.string.settings_gpu_driver_delete_title)) },
            text = { Text(text = message) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteDriver(driver)
                        pendingDeleteDriver = null
                    },
                ) {
                    Text(text = stringResource(R.string.overlay_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDriver = null }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun InstalledGpuDriverRow(
    driver: InstalledGpuDriver,
    selected: Boolean,
    isTestingThis: Boolean,
    isAnyTesting: Boolean,
    onSelect: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    val metaSubtitle =
        remember(driver) {
            listOfNotNull(
                driver.vendor.takeIf { it.isNotBlank() },
                driver.driverVersion.takeIf { it.isNotBlank() },
            ).joinToString(" ").ifBlank { driver.libraryName }
        }
    val statusText =
        when (driver.testStatus) {
            GpuDriverTestStatus.UNTESTED -> stringResource(R.string.settings_gpu_driver_status_untested)
            GpuDriverTestStatus.PASSED -> {
                val ver = VulkanSupportInfo.versionName(driver.testedApiVersion)
                if (driver.testedDriverName.isNotBlank()) {
                    stringResource(
                        R.string.settings_gpu_driver_status_verified_with_name,
                        ver,
                        driver.testedDriverName,
                    )
                } else {
                    stringResource(R.string.settings_gpu_driver_status_verified, ver)
                }
            }
            GpuDriverTestStatus.FAILED ->
                stringResource(
                    R.string.settings_gpu_driver_status_failed,
                    driver.testedFailureReason.ifBlank { "unknown" },
                )
            GpuDriverTestStatus.CRASHED -> stringResource(R.string.settings_gpu_driver_status_crashed)
        }
    val statusColor =
        when (driver.testStatus) {
            GpuDriverTestStatus.PASSED -> MaterialTheme.colorScheme.primary
            GpuDriverTestStatus.FAILED, GpuDriverTestStatus.CRASHED -> MaterialTheme.colorScheme.error
            GpuDriverTestStatus.UNTESTED -> MaterialTheme.colorScheme.onSurfaceVariant
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onSelect)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = selected,
                onClick = onSelect,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = driver.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = metaSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 52.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                enabled = !isAnyTesting,
                onClick = onTest,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 34.dp),
            ) {
                if (isTestingThis) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.settings_gpu_driver_testing),
                        style = MaterialTheme.typography.labelMedium,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.settings_gpu_driver_test),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            TextButton(
                enabled = !isTestingThis,
                onClick = onDelete,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 34.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.overlay_delete_confirm),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

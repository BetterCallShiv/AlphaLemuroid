package com.swordfish.lemuroid.app.mobile.feature.settings.coreselection

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alorma.compose.settings.storage.memory.rememberMemoryIntSettingState
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.settings.coreselection.CoresSelectionViewModel.RemoteCoreStatus
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.lib.core.CoresSelection

@Composable
fun CoresSelectionScreen(
    modifier: Modifier = Modifier,
    viewModel: CoresSelectionViewModel,
) {
    val applicationContext = LocalContext.current.applicationContext

    val cores = viewModel.getSelectedCores().collectAsState(emptyList()).value
    val remoteCoreStates = viewModel.remoteCoreStates.collectAsState().value
    val indexingInProgress = viewModel.indexingInProgress.collectAsState(false).value

    LemuroidSettingsPage(modifier = modifier.fillMaxWidth()) {
        LemuroidCardSettingsGroup {
            cores.forEach { (system, core) ->
                val coreConfigs = CoresSelection.supportedCoreConfigs(system)
                val state = rememberMemoryIntSettingState(coreConfigs.indexOf(core))
                val remoteCoreId = coreConfigs.map { it.coreID }.firstOrNull { it.remoteRepoZipPath != null }

                LemuroidSettingsList(
                    state = state,
                    title = { Text(text = stringResource(system.titleResId)) },
                    items = coreConfigs.map { it.coreID.coreDisplayName },
                    enabled = !indexingInProgress,
                    action =
                        remoteCoreId?.let { coreID ->
                            {
                                RemoteCoreAction(
                                    status = remoteCoreStates[coreID] ?: RemoteCoreStatus.NotDownloaded,
                                    enabled = !indexingInProgress,
                                    onDownloadClick = { viewModel.downloadRemoteCore(coreID, applicationContext) },
                                    onDeleteClick = { viewModel.deleteRemoteCore(coreID) },
                                )
                            }
                        },
                    onItemSelected = { index, _ ->
                        viewModel.changeCore(system, coreConfigs[index], applicationContext)
                    },
                )
            }
        }
    }
}

@Composable
private fun RemoteCoreAction(
    status: RemoteCoreStatus,
    enabled: Boolean,
    onDownloadClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    when (status) {
        RemoteCoreStatus.Downloading -> {
            CircularProgressIndicator(
                modifier = Modifier.padding(horizontal = 12.dp).size(20.dp),
                strokeWidth = 2.dp,
            )
        }
        RemoteCoreStatus.Downloaded -> {
            TextButton(enabled = enabled, onClick = onDeleteClick) {
                Text(text = stringResource(R.string.settings_core_action_delete))
            }
        }
        RemoteCoreStatus.NotDownloaded -> {
            TextButton(enabled = enabled, onClick = onDownloadClick) {
                Text(text = stringResource(R.string.settings_core_action_download))
            }
        }
        RemoteCoreStatus.Error -> {
            TextButton(enabled = enabled, onClick = onDownloadClick) {
                Text(text = stringResource(R.string.settings_core_action_retry))
            }
        }
    }
}

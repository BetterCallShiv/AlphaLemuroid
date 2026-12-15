package com.swordfish.lemuroid.app.mobile.feature.settings.system

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.MainRoute
import com.swordfish.lemuroid.app.mobile.feature.main.navigateToRoute
import com.swordfish.lemuroid.app.mobile.feature.settings.general.SettingsViewModel
import com.swordfish.lemuroid.app.mobile.feature.settings.search.SettingsSearchIds
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsPage
import com.swordfish.lemuroid.app.utils.android.settings.settingsHighlightTarget

@Composable
fun SystemSettingsScreen(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel,
    navController: NavController,
    highlightKey: String? = null,
) {
    val indexingInProgress = viewModel.indexingInProgress.collectAsState(false).value

    LemuroidSettingsPage(modifier = modifier) {
        LemuroidCardSettingsGroup(
            title = { Text(text = stringResource(id = R.string.settings_category_system)) },
        ) {
            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.CORES_SELECTION, highlightKey),
                icon = { Icon(imageVector = Icons.Outlined.Extension, contentDescription = null) },
                title = { Text(text = stringResource(id = R.string.settings_title_open_cores_selection)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_open_cores_selection)) },
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_CORES_SELECTION) },
            )
            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.CORE_SETTINGS, highlightKey),
                icon = { Icon(imageVector = Icons.Outlined.Tune, contentDescription = null) },
                title = { Text(text = stringResource(id = R.string.settings_title_core_settings)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_core_settings)) },
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_CORE_SETTINGS) },
            )
            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.BIOS_INFO, highlightKey),
                icon = { Icon(imageVector = Icons.Outlined.Memory, contentDescription = null) },
                title = { Text(text = stringResource(id = R.string.settings_title_display_bios_info)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_display_bios_info)) },
                enabled = !indexingInProgress,
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_BIOS) },
            )
            LemuroidSettingsMenuLink(
                modifier = Modifier.settingsHighlightTarget(SettingsSearchIds.ADVANCED_SETTINGS, highlightKey),
                icon = { Icon(imageVector = Icons.Outlined.Tune, contentDescription = null) },
                title = { Text(text = stringResource(id = R.string.settings_title_advanced_settings)) },
                subtitle = { Text(text = stringResource(id = R.string.settings_description_advanced_settings)) },
                onClick = { navController.navigateToRoute(MainRoute.SETTINGS_ADVANCED) },
            )
        }
    }
}

package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.systems.MetaSystemInfo

@Composable
fun LemuroidSystemCard(
    modifier: Modifier = Modifier,
    system: MetaSystemInfo,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val amoledSystemTray = LocalAmoledSystemTray.current

    val title =
        remember(system.metaSystem.titleResId) {
            system.getName(context)
        }

    val subtitle =
        remember(system.metaSystem.titleResId, system.count) {
            context.resources.getQuantityString(
                R.plurals.system_grid_details,
                system.count,
                system.count.toString(),
            )
        }

    val cardShape = CardDefaults.elevatedShape
    val interactionSource = remember { MutableInteractionSource() }
    ElevatedCard(
        modifier =
            modifier
                .lemuroidFocusPopOut(
                    focusedScale = 1.07f,
                    focusedElevation = if (amoledSystemTray) 0.dp else 10.dp,
                    shape = cardShape,
                    useHasFocus = true,
                )
                .lemuroidPressBounce(interactionSource),
        shape = cardShape,
        colors =
            if (amoledSystemTray) {
                CardDefaults.elevatedCardColors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
            } else {
                CardDefaults.elevatedCardColors()
            },
        elevation =
            if (amoledSystemTray) {
                CardDefaults.elevatedCardElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    focusedElevation = 0.dp,
                )
            } else {
                CardDefaults.elevatedCardElevation()
            },
        interactionSource = interactionSource,
        onClick = onClick,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth(),
        ) {
            LemuroidSystemImage(system, amoledTrayStyle = amoledSystemTray)
            LemuroidTexts(title = title, subtitle = subtitle)
        }
    }
}

@Composable
fun LemuroidAllSystemsCard(
    modifier: Modifier = Modifier,
    totalCount: Int,
    onClick: () -> Unit,
) {
    val amoledSystemTray = LocalAmoledSystemTray.current
    val title = stringResource(R.string.system_all_title)
    val subtitle = pluralStringResource(R.plurals.system_grid_details, totalCount, totalCount.toString())

    val cardShape = CardDefaults.elevatedShape
    val interactionSource = remember { MutableInteractionSource() }
    ElevatedCard(
        modifier =
            modifier
                .lemuroidFocusPopOut(
                    focusedScale = 1.07f,
                    focusedElevation = if (amoledSystemTray) 0.dp else 10.dp,
                    shape = cardShape,
                    useHasFocus = true,
                )
                .lemuroidPressBounce(interactionSource),
        shape = cardShape,
        colors =
            if (amoledSystemTray) {
                CardDefaults.elevatedCardColors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
            } else {
                CardDefaults.elevatedCardColors()
            },
        elevation =
            if (amoledSystemTray) {
                CardDefaults.elevatedCardElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    focusedElevation = 0.dp,
                )
            } else {
                CardDefaults.elevatedCardElevation()
            },
        interactionSource = interactionSource,
        onClick = onClick,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth(),
        ) {
            LemuroidAllSystemsImage(amoledTrayStyle = amoledSystemTray)
            LemuroidTexts(title = title, subtitle = subtitle)
        }
    }
}

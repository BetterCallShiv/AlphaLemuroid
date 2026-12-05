package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.shared.settings.DisplayFilterCatalog
import com.swordfish.lemuroid.app.shared.settings.DisplayFilterCategory
import com.swordfish.lemuroid.app.shared.settings.DisplayFilterOption

private sealed interface FilterSheetItem {
    val stableKey: String

    data class CategoryHeader(
        val category: DisplayFilterCategory,
        val showDivider: Boolean,
    ) : FilterSheetItem {
        override val stableKey: String = "header_${category.name}"
    }

    data class OptionRow(
        val option: DisplayFilterOption,
    ) : FilterSheetItem {
        override val stableKey: String = "option_${option.key}"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisplayFilterSheet(
    selectedKey: String,
    isGles3: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val configuration = LocalConfiguration.current
    val isLandscape =
        configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
            configuration.screenWidthDp >= 560
    val isImmersive = LocalImmersiveUi.current
    val baseInsets = if (isImmersive) WindowInsets.displayCutout else WindowInsets.safeDrawing
    val topSafeInset = baseInsets.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
    val bottomSafeInset = baseInsets.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
    val maxSheetHeight =
        if (isLandscape) {
            (configuration.screenHeightDp.dp - topSafeInset - 12.dp).coerceAtLeast(220.dp)
        } else {
            (configuration.screenHeightDp.dp * 0.85f).coerceAtLeast(300.dp)
        }
    val columnCount = if (isLandscape) 2 else 1

    val sheetItems =
        remember {
            buildList {
                DisplayFilterCatalog.groupedByCategory.entries.forEachIndexed { index, (category, options) ->
                    add(FilterSheetItem.CategoryHeader(category = category, showDivider = index > 0))
                    options.forEach { option ->
                        add(FilterSheetItem.OptionRow(option))
                    }
                }
            }
        }
    val initialIndex =
        remember(selectedKey, sheetItems) {
            val matchIndex =
                sheetItems.indexOfFirst {
                    it is FilterSheetItem.OptionRow && it.option.key == selectedKey
                }
            if (matchIndex > 0 && sheetItems[matchIndex - 1] is FilterSheetItem.CategoryHeader) {
                matchIndex - 1
            } else {
                matchIndex.coerceAtLeast(0)
            }
        }
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = initialIndex)

    val absorbSheetOverscroll =
        remember {
            object : NestedScrollConnection {
                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset = Offset(0f, available.y)

                override suspend fun onPostFling(
                    consumed: Velocity,
                    available: Velocity,
                ): Velocity = Velocity(0f, available.y)
            }
        }

    val sheetMaxWidth = if (isLandscape) 720.dp else BottomSheetDefaults.SheetMaxWidth
    val dragHandleContent: (@Composable () -> Unit)? =
        if (isLandscape) {
            null
        } else {
            @Composable { BottomSheetDefaults.DragHandle() }
        }

    LemuroidModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = sheetMaxWidth,
        dragHandle = dragHandleContent,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .windowInsetsPadding(baseInsets.only(WindowInsetsSides.Horizontal)),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 24.dp,
                            end = 12.dp,
                            top = if (isLandscape) 12.dp else 4.dp,
                            bottom = 8.dp,
                        ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(id = R.string.display_filter),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(id = R.string.close),
                    )
                }
            }

            HorizontalDivider()

            LazyVerticalGrid(
                columns = GridCells.Fixed(columnCount),
                state = gridState,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .nestedScroll(absorbSheetOverscroll)
                        .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding =
                    PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 4.dp,
                        bottom = 20.dp + bottomSafeInset,
                    ),
            ) {
                items(
                    items = sheetItems,
                    key = { it.stableKey },
                    span = { item ->
                        when (item) {
                            is FilterSheetItem.CategoryHeader -> GridItemSpan(maxLineSpan)
                            is FilterSheetItem.OptionRow -> GridItemSpan(1)
                        }
                    },
                ) { item ->
                    when (item) {
                        is FilterSheetItem.CategoryHeader -> {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (item.showDivider) {
                                    HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
                                }
                                Text(
                                    text = stringResource(id = item.category.titleRes),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier =
                                        Modifier.padding(
                                            start = 12.dp,
                                            end = 12.dp,
                                            top = if (item.showDivider) 12.dp else 8.dp,
                                            bottom = 4.dp,
                                        ),
                                )
                            }
                        }

                        is FilterSheetItem.OptionRow -> {
                            val option = item.option
                            DisplayFilterOptionRow(
                                option = option,
                                isSelected = selectedKey == option.key,
                                supported = !option.requiresGles3 || isGles3,
                                onClick = {
                                    onSelect(option.key)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
                item(
                    key = "bottom_spacer",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun DisplayFilterOptionRow(
    option: DisplayFilterOption,
    isSelected: Boolean,
    supported: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .selectable(
                    selected = isSelected,
                    enabled = supported,
                    role = Role.RadioButton,
                    onClick = onClick,
                )
                .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = isSelected,
            enabled = supported,
            onClick = null,
        )
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
        ) {
            Text(
                text = stringResource(id = option.labelRes),
                style = MaterialTheme.typography.bodyLarge,
                color =
                    if (supported) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    },
            )
            Text(
                text = stringResource(id = option.descriptionRes),
                style = MaterialTheme.typography.bodySmall,
                color =
                    if (supported) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    },
            )
        }
    }
}

package com.swordfish.lemuroid.app.mobile.feature.game.overlay

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PhotoSizeSelectLarge
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.overlay.OverlayEntry
import com.swordfish.lemuroid.lib.overlay.OverlayImportResult
import com.swordfish.lemuroid.lib.overlay.OverlayKind
import com.swordfish.lemuroid.lib.overlay.OverlayPreferences
import com.swordfish.lemuroid.lib.overlay.OverlayRepository
import com.swordfish.lemuroid.lib.overlay.OverlayScope
import com.swordfish.lemuroid.lib.overlay.OverlaySettings
import com.swordfish.lemuroid.lib.storage.DirectoriesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private enum class OverlayKindFilter {
    ALL,
    BEZELS,
    GAMEPADS,
}

private enum class OverlayManagerTab {
    LIBRARY,
    ADJUSTMENTS,
}

@Composable
fun OverlayManagerPanel(
    gameId: Int?,
    systemId: String?,
    showTvOption: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val directoriesManager = remember(context) { DirectoriesManager(context.applicationContext) }
    val repository = remember(context, directoriesManager) { OverlayRepository(context.applicationContext, directoriesManager) }
    val preferences = remember(context) { OverlayPreferences(context.applicationContext) }

    val availableScopes =
        remember(gameId, systemId) {
            buildList {
                if (gameId != null) add(OverlayScope.GAME)
                if (systemId != null) add(OverlayScope.SYSTEM)
                add(OverlayScope.GLOBAL)
            }
        }

    var selectedScope by
        remember(gameId, systemId) {
            mutableStateOf(
                when {
                    gameId != null && preferences.getGameOverlayId(gameId) != null -> OverlayScope.GAME
                    systemId != null && preferences.getSystemOverlayId(systemId) != null -> OverlayScope.SYSTEM
                    gameId != null -> OverlayScope.GAME
                    systemId != null -> OverlayScope.SYSTEM
                    else -> OverlayScope.GLOBAL
                },
            )
        }

    var activeTab by remember { mutableStateOf(OverlayManagerTab.LIBRARY) }
    var searchQuery by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<OverlayEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isImporting by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var kindFilter by remember { mutableStateOf(OverlayKindFilter.ALL) }
    var settings by remember { mutableStateOf(preferences.getSettings()) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var pendingDeleteEntry by remember { mutableStateOf<OverlayEntry?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    var activeOverlayId by
        remember(selectedScope, gameId, systemId, refreshTrigger) {
            mutableStateOf(
                when (selectedScope) {
                    OverlayScope.GAME ->
                        if (gameId != null && systemId != null) {
                            preferences.resolveForGame(gameId, systemId).overlayId
                        } else {
                            null
                        }
                    OverlayScope.SYSTEM -> systemId?.let { preferences.getSystemOverlayId(it) }
                    OverlayScope.GLOBAL -> preferences.getGlobalOverlayId()
                },
            )
        }

    LaunchedEffect(refreshTrigger) {
        isLoading = true
        entries = repository.listOverlays()
        isLoading = false
    }

    val importLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                isImporting = true
                statusMessage = null
                when (val result = repository.importFromUri(uri)) {
                    is OverlayImportResult.Success -> {
                        val imported = result.importedEntries
                        statusMessage = context.getString(R.string.overlay_imported_count, imported.size)
                        if (imported.size == 1) {
                            val first = imported.first()
                            preferences.setOverlayForScope(
                                scope = selectedScope,
                                overlayId = first.id,
                                gameId = gameId,
                                systemId = systemId,
                            )
                            activeOverlayId = first.id
                        }
                        activeTab = OverlayManagerTab.LIBRARY
                        refreshTrigger++
                    }
                    is OverlayImportResult.Failure -> {
                        statusMessage = result.reason
                    }
                }
                isImporting = false
            }
        }

    val importFolderLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { treeUri ->
            if (treeUri == null) return@rememberLauncherForActivityResult
            scope.launch {
                isImporting = true
                statusMessage = null
                when (val result = repository.importFromFolderUri(treeUri)) {
                    is OverlayImportResult.Success -> {
                        val imported = result.importedEntries
                        statusMessage = context.getString(R.string.overlay_imported_count, imported.size)
                        if (imported.size == 1) {
                            val first = imported.first()
                            preferences.setOverlayForScope(
                                scope = selectedScope,
                                overlayId = first.id,
                                gameId = gameId,
                                systemId = systemId,
                            )
                            activeOverlayId = first.id
                        }
                        activeTab = OverlayManagerTab.LIBRARY
                        refreshTrigger++
                    }
                    is OverlayImportResult.Failure -> {
                        statusMessage = result.reason
                    }
                }
                isImporting = false
            }
        }

    val systemLabel =
        remember(systemId, context) {
            systemId?.let { id ->
                runCatching { GameSystem.findById(id) }.getOrNull()?.let { sys ->
                    context.getString(sys.shortTitleResId)
                }
            } ?: systemId.orEmpty()
        }

    val hasBezels = entries.any { it.kind == OverlayKind.BEZEL }
    val hasInteractive = entries.any { it.kind == OverlayKind.INTERACTIVE }
    LaunchedEffect(hasBezels, hasInteractive) {
        if (!hasBezels || !hasInteractive) {
            kindFilter = OverlayKindFilter.ALL
        }
    }

    val normalizedQuery = searchQuery.trim().lowercase(Locale.US)
    val filteredEntries =
        remember(entries, kindFilter, normalizedQuery) {
            entries.filter { entry ->
                val matchesKind =
                    when (kindFilter) {
                        OverlayKindFilter.ALL -> true
                        OverlayKindFilter.BEZELS -> entry.kind == OverlayKind.BEZEL
                        OverlayKindFilter.GAMEPADS -> entry.kind == OverlayKind.INTERACTIVE
                    }
                val matchesQuery =
                    normalizedQuery.isEmpty() ||
                        entry.displayName.lowercase(Locale.US).contains(normalizedQuery) ||
                        entry.groupName.lowercase(Locale.US).contains(normalizedQuery)
                matchesKind && matchesQuery
            }
        }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Layers,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.overlay_enable),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = settings.enabled,
                onCheckedChange = { enabled ->
                    preferences.updateSettings { it.copy(enabled = enabled) }
                    settings = preferences.getSettings()
                },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    importLauncher.launch(
                        arrayOf(
                            "application/zip",
                            "application/x-zip-compressed",
                            "image/*",
                            "*/*",
                        ),
                    )
                },
                enabled = !isImporting,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) {
                if (isImporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.overlay_importing),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.overlay_import_file),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            OutlinedButton(
                onClick = { importFolderLauncher.launch(null) },
                enabled = !isImporting,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CreateNewFolder,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.overlay_import_folder),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        statusMessage?.let { message ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                OverlayTabButton(
                    label = stringResource(R.string.overlay_tab_library),
                    icon = Icons.Outlined.Layers,
                    selected = activeTab == OverlayManagerTab.LIBRARY,
                    onClick = { activeTab = OverlayManagerTab.LIBRARY },
                    modifier = Modifier.weight(1f),
                )
                OverlayTabButton(
                    label = stringResource(R.string.overlay_tab_adjustments),
                    icon = Icons.Outlined.Tune,
                    selected = activeTab == OverlayManagerTab.ADJUSTMENTS,
                    onClick = { activeTab = OverlayManagerTab.ADJUSTMENTS },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (activeTab == OverlayManagerTab.LIBRARY) {
            if (availableScopes.size > 1) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        availableScopes.forEach { scopeOption ->
                            val label =
                                when (scopeOption) {
                                    OverlayScope.GAME -> stringResource(R.string.overlay_scope_game_short)
                                    OverlayScope.SYSTEM -> stringResource(R.string.overlay_scope_system, systemLabel)
                                    OverlayScope.GLOBAL -> stringResource(R.string.overlay_scope_global)
                                }
                            val isSelected = selectedScope == scopeOption
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color =
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        Color.Transparent
                                    },
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            selectedScope = scopeOption
                                            activeOverlayId =
                                                when (scopeOption) {
                                                    OverlayScope.GAME ->
                                                        if (gameId != null && systemId != null) {
                                                            preferences.resolveForGame(gameId, systemId).overlayId
                                                        } else {
                                                            null
                                                        }
                                                    OverlayScope.SYSTEM -> systemId?.let { preferences.getSystemOverlayId(it) }
                                                    OverlayScope.GLOBAL -> preferences.getGlobalOverlayId()
                                                }
                                        },
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color =
                                        if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (entries.size > 6) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.overlay_search_placeholder),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon =
                        if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (hasBezels && hasInteractive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = kindFilter == OverlayKindFilter.ALL,
                        onClick = { kindFilter = OverlayKindFilter.ALL },
                        label = { Text(stringResource(R.string.overlay_filter_all), fontSize = 12.sp) },
                    )
                    FilterChip(
                        selected = kindFilter == OverlayKindFilter.BEZELS,
                        onClick = { kindFilter = OverlayKindFilter.BEZELS },
                        label = { Text(stringResource(R.string.overlay_filter_bezels), fontSize = 12.sp) },
                    )
                    FilterChip(
                        selected = kindFilter == OverlayKindFilter.GAMEPADS,
                        onClick = { kindFilter = OverlayKindFilter.GAMEPADS },
                        label = { Text(stringResource(R.string.overlay_filter_gamepads), fontSize = 12.sp) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text =
                        if (entries.isNotEmpty()) {
                            "${stringResource(R.string.overlay_section_library)} (${filteredEntries.size})"
                        } else {
                            stringResource(R.string.overlay_section_library)
                        },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                if (entries.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.overlay_clear_all),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { showClearAllDialog = true }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            LazyColumn(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                item(key = "__none__") {
                    OverlaySelectionRow(
                        title = stringResource(R.string.overlay_none),
                        subtitle = null,
                        badgeText = null,
                        previewFile = null,
                        isNoneRow = true,
                        selected = activeOverlayId == null,
                        onClick = {
                            preferences.setOverlayForScope(
                                scope = selectedScope,
                                overlayId = null,
                                gameId = gameId,
                                systemId = systemId,
                            )
                            activeOverlayId = null
                        },
                        onDelete = null,
                    )
                }

                if (isLoading) {
                    item(key = "__loading__") {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    }
                } else if (filteredEntries.isEmpty()) {
                    item(key = "__empty__") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.overlay_empty_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text =
                                        stringResource(
                                            R.string.overlay_empty_message,
                                            directoriesManager.getOverlaysDirectory().absolutePath,
                                        ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(filteredEntries, key = { it.id }) { entry ->
                        val badge =
                            if (entry.kind == OverlayKind.INTERACTIVE) {
                                stringResource(R.string.overlay_badge_touch)
                            } else {
                                stringResource(R.string.overlay_badge_bezel)
                            }
                        val subtitle =
                            if (entry.pageCount > 1) {
                                "${entry.groupName} · ${stringResource(R.string.overlay_pages_count, entry.pageCount)}"
                            } else {
                                entry.groupName
                            }
                        OverlaySelectionRow(
                            title = entry.displayName,
                            subtitle = subtitle,
                            badgeText = badge,
                            previewFile = entry.previewImageFile,
                            isNoneRow = false,
                            selected = activeOverlayId == entry.id,
                            onClick = {
                                preferences.setOverlayForScope(
                                    scope = selectedScope,
                                    overlayId = entry.id,
                                    gameId = gameId,
                                    systemId = systemId,
                                )
                                activeOverlayId = entry.id
                            },
                            onDelete = { pendingDeleteEntry = entry },
                        )
                    }
                }
            }
        } else {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.overlay_opacity),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "${(settings.opacity * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Slider(
                        value = settings.opacity,
                        onValueChange = { next ->
                            preferences.updateSettings { it.copy(opacity = next) }
                            settings = preferences.getSettings()
                        },
                        valueRange = OverlaySettings.MIN_OPACITY..OverlaySettings.MAX_OPACITY,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.overlay_scale),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "${(settings.scale * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Slider(
                        value = settings.scale,
                        onValueChange = { next ->
                            preferences.updateSettings { it.copy(scale = next) }
                            settings = preferences.getSettings()
                        },
                        valueRange = OverlaySettings.MIN_SCALE..OverlaySettings.MAX_SCALE,
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                OverlayToggleRow(
                    title = stringResource(R.string.overlay_auto_fit_cutout),
                    subtitle = stringResource(R.string.overlay_auto_fit_cutout_desc),
                    checked = settings.autoFitCutout,
                    onCheckedChange = { checked ->
                        preferences.updateSettings { it.copy(autoFitCutout = checked) }
                        settings = preferences.getSettings()
                    },
                )

                OverlayToggleRow(
                    title = stringResource(R.string.overlay_hide_builtin_controls),
                    subtitle = stringResource(R.string.overlay_hide_builtin_controls_desc),
                    checked = settings.hideBuiltInTouchControls,
                    onCheckedChange = { checked ->
                        preferences.updateSettings { it.copy(hideBuiltInTouchControls = checked) }
                        settings = preferences.getSettings()
                    },
                )

                OverlayToggleRow(
                    title = stringResource(R.string.overlay_hide_on_gamepad),
                    subtitle = stringResource(R.string.overlay_hide_on_gamepad_desc),
                    checked = settings.hideWhenGamepadConnected,
                    onCheckedChange = { checked ->
                        preferences.updateSettings { it.copy(hideWhenGamepadConnected = checked) }
                        settings = preferences.getSettings()
                    },
                )

                OverlayToggleRow(
                    title = stringResource(R.string.overlay_show_bezel_on_gamepad),
                    subtitle = stringResource(R.string.overlay_show_bezel_on_gamepad_desc),
                    checked = settings.showBezelWhenGamepadConnected,
                    onCheckedChange = { checked ->
                        preferences.updateSettings { it.copy(showBezelWhenGamepadConnected = checked) }
                        settings = preferences.getSettings()
                    },
                )

                if (showTvOption) {
                    OverlayToggleRow(
                        title = stringResource(R.string.overlay_show_on_tv),
                        subtitle = null,
                        checked = settings.showOnTv,
                        onCheckedChange = { checked ->
                            preferences.updateSettings { it.copy(showOnTv = checked) }
                            settings = preferences.getSettings()
                        },
                    )
                }

                OutlinedButton(
                    onClick = {
                        preferences.resetAdjustments()
                        settings = preferences.getSettings()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.overlay_reset_adjustments))
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    pendingDeleteEntry?.let { target ->
        LemuroidAlertDialog(
            onDismissRequest = { pendingDeleteEntry = null },
            title = { Text(text = stringResource(R.string.overlay_delete_title)) },
            text = { Text(text = stringResource(R.string.overlay_delete_message, target.displayName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteEntry = null
                        scope.launch {
                            val deleted = repository.deleteOverlay(target.id)
                            if (deleted) {
                                preferences.clearDeletedOverlayReferences(target.id)
                                if (activeOverlayId == target.id) {
                                    activeOverlayId = null
                                }
                                refreshTrigger++
                            }
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.overlay_delete_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteEntry = null }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showClearAllDialog) {
        LemuroidAlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text(text = stringResource(R.string.overlay_clear_all_title)) },
            text = { Text(text = stringResource(R.string.overlay_clear_all_message, entries.size)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllDialog = false
                        val allIds = entries.map { it.id }
                        scope.launch {
                            repository.deleteAllOverlays()
                            allIds.forEach { preferences.clearDeletedOverlayReferences(it) }
                            activeOverlayId = null
                            searchQuery = ""
                            statusMessage = null
                            refreshTrigger++
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.overlay_delete_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text(text = stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun OverlayTabButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        modifier =
            modifier
                .clip(RoundedCornerShape(9.dp))
                .clickable(onClick = onClick),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint =
                    if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color =
                    if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun OverlayToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onCheckedChange(!checked) }
                .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun OverlaySelectionRow(
    title: String,
    subtitle: String?,
    badgeText: String?,
    previewFile: File?,
    isNoneRow: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val containerColor =
        if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        }
    val borderColor =
        if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(width = 52.dp, height = 38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF14161A)),
                contentAlignment = Alignment.Center,
            ) {
                if (isNoneRow) {
                    Icon(
                        imageVector = Icons.Outlined.Block,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    val thumbnail by produceState<ImageBitmap?>(initialValue = null, key1 = previewFile?.absolutePath) {
                        value = previewFile?.let { decodeThumbnail(it) }
                    }
                    if (thumbnail != null) {
                        Image(
                            bitmap = thumbnail!!,
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector =
                                if (badgeText == stringResource(R.string.overlay_badge_touch)) {
                                    Icons.Outlined.Gamepad
                                } else {
                                    Icons.Outlined.PhotoSizeSelectLarge
                                },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (badgeText != null || !subtitle.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (badgeText != null) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.overlay_delete_confirm),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private suspend fun decodeThumbnail(file: File): ImageBitmap? =
    withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile) return@withContext null
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sampleSize = 1
            while (bounds.outWidth / (sampleSize * 2) >= 160 ||
                bounds.outHeight / (sampleSize * 2) >= 160
            ) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
        }.getOrNull()
    }

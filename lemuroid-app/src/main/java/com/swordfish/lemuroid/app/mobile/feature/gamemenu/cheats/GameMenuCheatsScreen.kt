package com.swordfish.lemuroid.app.mobile.feature.gamemenu.cheats

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidDropdownMenu
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsPreferences
import com.swordfish.lemuroid.lib.cheats.CheatSupport
import com.swordfish.lemuroid.lib.cheats.CheatType
import com.swordfish.lemuroid.lib.cheats.cht.ChtExportManager
import com.swordfish.lemuroid.lib.cheats.sync.ThreeDsModEntry
import com.swordfish.lemuroid.lib.cheats.sync.ThreeDsModKind
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Cheat

@Composable
fun GameMenuCheatsScreen(
    viewModel: GameMenuCheatsViewModel,
    onAddCheatClicked: () -> Unit,
    onEditCheatClicked: (Cheat) -> Unit,
) {
    val context = LocalContext.current
    val cheats by viewModel.cheats.collectAsState()
    val masterCodes by viewModel.masterCodes.collectAsState()
    val importPreview by viewModel.importPreview.collectAsState()
    val onlineSearchState by viewModel.onlineSearchState.collectAsState()
    val importResult by viewModel.importResult.collectAsState()
    val exportSuccess by viewModel.exportSuccess.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val restartRequired by viewModel.restartRequiredForCheats.collectAsState()
    val threeDsMods by viewModel.threeDsMods.collectAsState()
    val threeDsMissingTitleId by viewModel.threeDsMissingTitleId.collectAsState()
    val modSuccessMessage by viewModel.modSuccessMessage.collectAsState()

    var cheatToDelete by remember { mutableStateOf<Cheat?>(null) }
    var modToDelete by remember { mutableStateOf<ThreeDsModEntry?>(null) }
    var showClearAllConfirmation by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val isHardcoreActive =
        remember(context) {
            val raPrefs = RetroAchievementsPreferences(context)
            raPrefs.enabled && raPrefs.hardcore
        }

    val filteredCheats =
        remember(cheats, searchQuery) {
            val query = searchQuery.trim()
            if (cheats.size <= 10 || query.isEmpty()) {
                cheats
            } else {
                cheats.filter {
                    it.title.contains(query, ignoreCase = true) ||
                        it.code.contains(query, ignoreCase = true)
                }
            }
        }

    val openDocumentLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri: Uri? ->
            if (uri != null) {
                val fileName =
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (cursor.moveToFirst() && nameIndex != -1) cursor.getString(nameIndex) else null
                    } ?: "cheats.cht"
                try {
                    val content =
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            stream.bufferedReader(Charsets.UTF_8).readText()
                        }
                    if (content != null) {
                        viewModel.loadChtContentForImport(content, fileName)
                    } else {
                        Toast.makeText(context, context.getString(R.string.cheat_error_read_file), Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, context.getString(R.string.cheat_error_read_file_detail, e.message.orEmpty()), Toast.LENGTH_SHORT).show()
                }
            }
        }

    val createDocumentLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("*/*"),
        ) { uri: Uri? ->
            if (uri != null) {
                viewModel.exportToUri(uri, context.contentResolver)
            }
        }

    val openThreeDsModLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri: Uri? ->
            if (uri != null) {
                val fileName =
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (cursor.moveToFirst() && nameIndex != -1) cursor.getString(nameIndex) else null
                    } ?: "mod.ips"
                viewModel.importThreeDsMod(uri, fileName, context.contentResolver)
            }
        }

    LaunchedEffect(Unit) {
        viewModel.importTrigger.collect {
            openDocumentLauncher.launch(arrayOf("*/*"))
        }
    }

    LaunchedEffect(Unit) {
        viewModel.importModTrigger.collect {
            openThreeDsModLauncher.launch(arrayOf("*/*"))
        }
    }

    LaunchedEffect(Unit) {
        viewModel.exportTrigger.collect {
            val fileName = ChtExportManager.buildSafeExportFileName(viewModel.game)
            createDocumentLauncher.launch(fileName)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.clearAllTrigger.collect {
            showClearAllConfirmation = true
        }
    }

    LaunchedEffect(importResult) {
        importResult?.let { res ->
            val msg = context.getString(R.string.cheat_import_success, res.importedCount)
            val detail = if (res.skippedDuplicatesCount > 0) context.getString(R.string.cheat_import_skipped_detail, res.skippedDuplicatesCount) else ""
            Toast.makeText(context, "$msg$detail", Toast.LENGTH_SHORT).show()
            viewModel.dismissImportResult()
        }
    }

    LaunchedEffect(exportSuccess) {
        exportSuccess?.let { count ->
            Toast.makeText(context, context.getString(R.string.cheat_export_success, count), Toast.LENGTH_SHORT).show()
            viewModel.dismissExportSuccess()
        }
    }

    LaunchedEffect(errorMessage) {
        errorMessage?.let { err ->
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            viewModel.dismissErrorMessage()
        }
    }

    LaunchedEffect(modSuccessMessage) {
        modSuccessMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.dismissModSuccessMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (isHardcoreActive) {
                Card(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.settings_title_retroachievements_hardcore),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = stringResource(R.string.settings_desc_retroachievements_hardcore),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            if (restartRequired && !isHardcoreActive) {
                Card(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.cheat_restart_required_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text =
                                    stringResource(
                                        if (CheatSupport.requiresRestartToApply(viewModel.systemId)) {
                                            R.string.cheat_restart_required_desc
                                        } else {
                                            R.string.cheat_switched_off_restart_desc
                                        },
                                    ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            if (threeDsMissingTitleId && !isHardcoreActive) {
                Card(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        ),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.cheat_3ds_missing_title_id_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = stringResource(R.string.cheat_3ds_missing_title_id_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }
            }

            val modsSection: @Composable (Modifier) -> Unit = { modifier ->
                ThreeDsModsSection(
                    mods = threeDsMods,
                    canImport = !threeDsMissingTitleId,
                    onImportClick = { viewModel.triggerImportThreeDsMod() },
                    onToggleMod = { viewModel.toggleThreeDsMod(it) },
                    onDeleteMod = { modToDelete = it },
                    modifier = modifier,
                )
            }

            if (cheats.isEmpty()) {
                BoxWithConstraints(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .heightIn(min = maxHeight),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        if (viewModel.isThreeDsSystem) {
                            modsSection(Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                        } else {
                            Spacer(modifier = Modifier)
                        }
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.game_menu_no_cheats),
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = { viewModel.openOnlineSearch() }) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = stringResource(R.string.cheat_search_online))
                            }
                            OutlinedButton(onClick = { viewModel.triggerImport() }) {
                                Icon(
                                    imageVector = Icons.Default.FileDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = stringResource(importFileLabelRes(viewModel.systemId)))
                            }
                        }
                        Spacer(modifier = Modifier)
                    }
                }
            } else {
                val searchInput: @Composable (Modifier) -> Unit = { modifier ->
                    CompactSearchInput(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = modifier.fillMaxWidth(),
                    )
                }
                val noResultsText: @Composable (Modifier) -> Unit = { modifier ->
                    Text(
                        text = stringResource(R.string.cheat_search_online_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = modifier,
                    )
                }

                if (cheats.size > 10 && !viewModel.isThreeDsSystem) {
                    searchInput(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
                }

                if (filteredCheats.isEmpty() && !viewModel.isThreeDsSystem) {
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        noResultsText(Modifier)
                    }
                } else {
                    LazyColumn(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (viewModel.isThreeDsSystem) {
                            item(key = "mods") { modsSection(Modifier.padding(bottom = 6.dp)) }
                            if (cheats.size > 10) {
                                item(key = "search") { searchInput(Modifier) }
                            }
                            if (filteredCheats.isEmpty()) {
                                item(key = "no_results") {
                                    noResultsText(Modifier.fillMaxWidth().padding(32.dp))
                                }
                            }
                        }
                        items(filteredCheats, key = { it.id }) { cheat ->
                            val masterCode =
                                if (cheat.masterCodeId != null) {
                                    masterCodes.firstOrNull { it.id == cheat.masterCodeId }
                                } else {
                                    null
                                }
                            val isPrerequisiteUnmet =
                                cheat.masterCodeId != null && (masterCode == null || !masterCode.enabled)

                            CheatItemCard(
                                cheat = cheat,
                                masterCode = masterCode,
                                isPrerequisiteUnmet = isPrerequisiteUnmet,
                                onToggle = { viewModel.toggleCheat(cheat) },
                                onEdit = {
                                    viewModel.prepareEditCheat(cheat)
                                    onEditCheatClicked(cheat)
                                },
                                onDelete = { cheatToDelete = cheat },
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            onClick = {
                viewModel.prepareAddCheat()
                onAddCheatClicked()
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = stringResource(R.string.game_menu_add_cheat),
            )
        }
    }

        cheatToDelete?.let { cheat ->
            val hasDependents = cheat.isMasterCode && cheats.any { it.masterCodeId == cheat.id }
            LemuroidAlertDialog(
                onDismissRequest = { cheatToDelete = null },
                title = { Text(stringResource(R.string.cheat_delete_confirmation_title)) },
                text = {
                    Column {
                        Text(stringResource(R.string.cheat_delete_confirmation_message, cheat.title))
                        if (hasDependents) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.cheat_delete_master_warning),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteCheat(cheat)
                            cheatToDelete = null
                        },
                    ) {
                        Text(stringResource(R.string.dialog_delete_rom_confirm), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { cheatToDelete = null }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                },
            )
        }

        modToDelete?.let { mod ->
            LemuroidAlertDialog(
                onDismissRequest = { modToDelete = null },
                title = { Text(stringResource(R.string.cheat_3ds_mods_delete_title)) },
                text = { Text(stringResource(R.string.cheat_3ds_mods_delete_message, mod.displayName)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.deleteThreeDsMod(mod)
                            modToDelete = null
                        },
                    ) {
                        Text(stringResource(R.string.dialog_delete_rom_confirm), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { modToDelete = null }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                },
            )
        }

        if (showClearAllConfirmation) {
            LemuroidAlertDialog(
                onDismissRequest = { showClearAllConfirmation = false },
                title = { Text(stringResource(R.string.cheat_clear_all_title)) },
                text = { Text(stringResource(R.string.cheat_clear_all_message, cheats.size)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.clearAllCheats()
                            showClearAllConfirmation = false
                        },
                    ) {
                        Text(stringResource(R.string.cheat_clear_all_action), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearAllConfirmation = false }) {
                        Text(stringResource(android.R.string.cancel))
                    }
                },
            )
        }

        importPreview?.let { preview ->
            ChtImportPreviewDialog(
                preview = preview,
                existingCheatsCount = cheats.size,
                onDismiss = { viewModel.dismissImportPreview() },
                onConfirmImport = { mode, selectedIndices ->
                    viewModel.confirmImport(mode, selectedIndices)
                },
            )
        }

        if (onlineSearchState.isVisible) {
            OnlineCheatSearchDialog(
                systemId = viewModel.systemId,
                state = onlineSearchState,
                onQueryChange = { viewModel.updateOnlineSearchQuery(it) },
                onRefresh = { viewModel.refreshOnlineSearch() },
                onSelectEntry = { viewModel.selectOnlineCheat(it) },
                onDismiss = { viewModel.closeOnlineSearch() },
            )
        }
    }

private fun importFileLabelRes(systemId: String): Int =
    when {
        systemId.equals(SystemID.PS2.dbname, ignoreCase = true) -> R.string.cheat_import_file_ps2
        systemId.equals(SystemID.PSP.dbname, ignoreCase = true) -> R.string.cheat_import_file_psp
        systemId.equals(SystemID.GAMECUBE.dbname, ignoreCase = true) ||
            systemId.equals(SystemID.WII.dbname, ignoreCase = true) -> R.string.cheat_import_file_dolphin
        systemId.equals(SystemID.NINTENDO_3DS.dbname, ignoreCase = true) -> R.string.cheat_import_file_3ds
        else -> R.string.cheat_import_cht_file
    }

private fun exportFileLabelRes(systemId: String): Int =
    when {
        systemId.equals(SystemID.PS2.dbname, ignoreCase = true) -> R.string.cheat_export_file_ps2
        systemId.equals(SystemID.GAMECUBE.dbname, ignoreCase = true) ||
            systemId.equals(SystemID.WII.dbname, ignoreCase = true) -> R.string.cheat_export_file_dolphin
        systemId.equals(SystemID.NINTENDO_3DS.dbname, ignoreCase = true) -> R.string.cheat_export_file_3ds
        else -> R.string.cheat_export_cht_file
    }

@Composable
private fun ThreeDsModsSection(
    mods: List<ThreeDsModEntry>,
    canImport: Boolean,
    onImportClick: () -> Unit,
    onToggleMod: (ThreeDsModEntry) -> Unit,
    onDeleteMod: (ThreeDsModEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable(mods.isNotEmpty()) { mutableStateOf(mods.isNotEmpty()) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.cheat_3ds_mods_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (mods.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = mods.size.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.cheat_3ds_mods_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (mods.isEmpty()) {
                        Text(
                            text = stringResource(R.string.cheat_3ds_mods_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        mods.forEach { mod ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                            ) {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mod.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (mod.enabled) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val kindLabel =
                                            when (mod.kind) {
                                                ThreeDsModKind.EXEFS_PATCH -> stringResource(R.string.cheat_3ds_mods_kind_exefs_patch)
                                                ThreeDsModKind.MOD_ARCHIVE -> stringResource(R.string.cheat_3ds_mods_kind_archive)
                                                ThreeDsModKind.MANUAL_FILE -> stringResource(R.string.cheat_3ds_mods_kind_manual)
                                            }
                                        val filesText = stringResource(R.string.cheat_3ds_mods_files_count, mod.fileCount)
                                        Text(
                                            text = "$kindLabel • $filesText",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = mod.enabled,
                                        onCheckedChange = { onToggleMod(mod) },
                                    )
                                    IconButton(onClick = { onDeleteMod(mod) }) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.dialog_delete_rom_confirm),
                                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        OutlinedButton(
                            onClick = onImportClick,
                            enabled = canImport,
                        ) {
                            Icon(
                                imageVector = Icons.Default.FileDownload,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.cheat_3ds_mods_import))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CheatsOverflowMenu(
    viewModel: GameMenuCheatsViewModel,
) {
    var expanded by remember { mutableStateOf(false) }
    val cheats by viewModel.cheats.collectAsState()

    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.cheat_menu_more),
            )
        }

        LemuroidDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.cheat_search_online)) },
                leadingIcon = { Icon(Icons.Default.Public, contentDescription = null) },
                onClick = {
                    expanded = false
                    viewModel.openOnlineSearch()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(importFileLabelRes(viewModel.systemId))) },
                leadingIcon = { Icon(Icons.Default.FileDownload, contentDescription = null) },
                onClick = {
                    expanded = false
                    viewModel.triggerImport()
                },
            )
            if (cheats.isNotEmpty()) {
                DropdownMenuItem(
                    text = { Text(stringResource(exportFileLabelRes(viewModel.systemId))) },
                    leadingIcon = { Icon(Icons.Default.FileUpload, contentDescription = null) },
                    onClick = {
                        expanded = false
                        viewModel.triggerExport()
                    },
                )
                Divider()
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(R.string.cheat_clear_all),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        expanded = false
                        viewModel.triggerClearAll()
                    },
                )
            }
        }
    }
}

@Composable
private fun CheatItemCard(
    cheat: Cheat,
    masterCode: Cheat?,
    isPrerequisiteUnmet: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
        shape = RoundedCornerShape(12.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            ),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = cheat.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (cheat.enabled) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (cheat.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Switch(
                    checked = cheat.enabled,
                    onCheckedChange = { onToggle() },
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val cheatType = CheatType.findById(cheat.cheatType)
                    val typeName = cheatType?.displayName ?: cheat.cheatType
                    val firstLineCode = cheat.code.lines().firstOrNull { it.isNotBlank() } ?: ""
                    val hasMoreLines = cheat.code.lines().filter { it.isNotBlank() }.size > 1
                    val codeDisplay = if (hasMoreLines) "$firstLineCode (+)" else firstLineCode

                    Text(
                        text = "$typeName  •  $codeDisplay",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    val desc = cheat.description
                    if (!desc.isNullOrBlank()) {
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                    }

                    if (cheat.isMasterCode || isPrerequisiteUnmet || masterCode != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (cheat.isMasterCode) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = stringResource(R.string.cheat_is_master_code),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }

                            if (isPrerequisiteUnmet) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Icon(
                                            Icons.Default.Warning,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                        Text(
                                            text = stringResource(R.string.cheat_badge_prerequisite_disabled),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            } else if (masterCode != null) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                ) {
                                    Text(
                                        text = stringResource(R.string.cheat_badge_requires, masterCode.title),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    Divider(modifier = Modifier.padding(vertical = 2.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text =
                                if (cheat.enabled) {
                                    stringResource(R.string.cheat_enabled)
                                } else {
                                    stringResource(R.string.cheat_disabled)
                                },
                            style = MaterialTheme.typography.labelMedium,
                            color =
                                if (cheat.enabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = onEdit) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = stringResource(R.string.game_menu_edit_cheat),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = onDelete) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.dialog_delete_rom_confirm),
                                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.swordfish.lemuroid.app.mobile.feature.settings.advanced

import android.content.res.Configuration
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.controller.RegisterControllerScrollTarget
import com.swordfish.lemuroid.app.mobile.shared.controller.trackControllerTextInputFocus
import com.swordfish.lemuroid.app.shared.logging.DiagnosticsExporter
import com.swordfish.lemuroid.lib.logging.LogLevel
import com.swordfish.lemuroid.lib.logging.LogLineEntry
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class LogConsoleFilter(val labelRes: Int) {
    ALL(R.string.filter_genre_all),
    ERRORS(R.string.logging_filter_errors),
    WARNINGS(R.string.logging_filter_warnings),
    NATIVE(R.string.logging_filter_native),
    APP(R.string.logging_filter_app),
}

@Composable
internal fun rememberSaveLogsLauncher(viewModel: AdvancedSettingsViewModel): () -> Unit {
    val context = LocalContext.current
    var pendingFileName by rememberSaveable { mutableStateOf(DiagnosticsExporter.defaultZipFileName()) }

    val saveLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/zip"),
        ) { uri ->
            if (uri != null) {
                viewModel.exportLogsToUri(uri, pendingFileName)
            }
        }

    LaunchedEffect(viewModel) {
        viewModel.loggingEvents.collect { event ->
            when (event) {
                is AdvancedSettingsViewModel.LoggingUiEvent.ShowToast -> {
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                }
                is AdvancedSettingsViewModel.LoggingUiEvent.LaunchShareIntent -> {
                    runCatching {
                        context.startActivity(event.intent)
                    }.onFailure {
                        Toast.makeText(
                            context,
                            context.getString(
                                R.string.logging_export_failed,
                                it.message ?: context.getString(R.string.logging_no_share_target),
                            ),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
        }
    }

    return remember(saveLauncher, context) {
        {
            val fileName = DiagnosticsExporter.defaultZipFileName()
            pendingFileName = fileName
            runCatching {
                saveLauncher.launch(fileName)
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    context.getString(
                        R.string.logging_export_failed,
                        err.message ?: context.getString(R.string.logging_picker_unavailable),
                    ),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
}

@Composable
internal fun LoggingStartStopButton(
    isLoggingEnabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    focusable: Boolean = true,
) {
    val containerColor by animateColorAsState(
        targetValue =
            if (isLoggingEnabled) {
                Color(0xFFC62828)
            } else {
                MaterialTheme.colorScheme.primary
            },
        label = "loggingButtonContainer",
    )
    val contentColor by animateColorAsState(
        targetValue =
            if (isLoggingEnabled) {
                Color.White
            } else {
                MaterialTheme.colorScheme.onPrimary
            },
        label = "loggingButtonContent",
    )

    Button(
        onClick = onToggle,
        modifier = modifier.focusProperties { canFocus = focusable },
        shape = RoundedCornerShape(100),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = contentColor,
            ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Icon(
            imageVector = if (isLoggingEnabled) Icons.Filled.Stop else Icons.Filled.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text =
                stringResource(
                    id = if (isLoggingEnabled) R.string.stop else R.string.logging_start,
                ),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
internal fun LoggingStatusLabel(
    isLoggingEnabled: Boolean,
    storedBytes: Long,
    formatSize: (Long) -> String,
): String {
    val sizeText = formatSize(storedBytes)
    return if (isLoggingEnabled) {
        stringResource(id = R.string.logging_status_recording, sizeText)
    } else {
        stringResource(id = R.string.logging_status_stopped, sizeText)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsConsoleScreen(
    modifier: Modifier = Modifier,
    viewModel: AdvancedSettingsViewModel,
) {
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    val loggingStatus by viewModel.loggingStatus.collectAsState()
    val snapshot by viewModel.liveLogs.collectAsState()
    val isExporting by viewModel.isExportingLogs.collectAsState()

    val launchSaveLogs = rememberSaveLogsLauncher(viewModel)

    var selectedFilterName by rememberSaveable { mutableStateOf(LogConsoleFilter.ALL.name) }
    val selectedFilter = runCatching { LogConsoleFilter.valueOf(selectedFilterName) }.getOrDefault(LogConsoleFilter.ALL)
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var followTail by rememberSaveable { mutableStateOf(true) }
    var isSearchFocused by remember { mutableStateOf(false) }

    BackHandler(enabled = isSearchFocused) {
        focusManager.clearFocus(true)
    }

    val filteredEntries =
        remember(snapshot.entries, selectedFilter, searchQuery) {
            val trimmedQuery = searchQuery.trim()
            snapshot.entries.filter { entry ->
                val matchesFilter =
                    when (selectedFilter) {
                        LogConsoleFilter.ALL -> true
                        LogConsoleFilter.ERRORS -> entry.level == LogLevel.ERROR || entry.level == LogLevel.FATAL
                        LogConsoleFilter.WARNINGS ->
                            entry.level == LogLevel.WARN ||
                                entry.level == LogLevel.ERROR ||
                                entry.level == LogLevel.FATAL
                        LogConsoleFilter.NATIVE -> entry.stream.isNative
                        LogConsoleFilter.APP -> !entry.stream.isNative
                    }
                val matchesSearch =
                    trimmedQuery.isEmpty() ||
                        entry.message.contains(trimmedQuery, ignoreCase = true) ||
                        entry.tag.contains(trimmedQuery, ignoreCase = true) ||
                        entry.stream.displayLabel.contains(trimmedQuery, ignoreCase = true)
                matchesFilter && matchesSearch
            }
        }

    val listState = rememberLazyListState()
    RegisterControllerScrollTarget(listState)

    LaunchedEffect(filteredEntries.size, followTail) {
        if (followTail && filteredEntries.isNotEmpty()) {
            listState.scrollToItem(filteredEntries.lastIndex)
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            listState.isScrollInProgress to (lastVisible >= (info.totalItemsCount - 2))
        }
            .distinctUntilChanged()
            .collect { (scrolling, nearBottom) ->
                if (scrolling && !nearBottom && followTail) {
                    followTail = false
                }
            }
    }

    var headerHeightPx by remember { mutableIntStateOf(0) }
    var headerOffsetPx by remember { mutableFloatStateOf(0f) }
    val isHeaderFocusAllowed by remember {
        derivedStateOf { headerHeightPx == 0 || headerOffsetPx > -headerHeightPx + 1f }
    }

    val collapseHeaderDelta: (Float) -> Float = { delta ->
        val maxH = headerHeightPx.toFloat()
        if (maxH <= 0f) {
            0f
        } else {
            val next = (headerOffsetPx + delta).coerceIn(-maxH, 0f)
            val consumed = next - headerOffsetPx
            headerOffsetPx = next
            consumed
        }
    }

    val nestedScrollConnection =
        remember {
            object : NestedScrollConnection {
                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    return if (available.y < 0f) {
                        Offset(0f, collapseHeaderDelta(available.y))
                    } else {
                        Offset.Zero
                    }
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    return if (available.y > 0f) {
                        Offset(0f, collapseHeaderDelta(available.y))
                    } else {
                        Offset.Zero
                    }
                }
            }
        }

    LaunchedEffect(filteredEntries.isEmpty()) {
        if (filteredEntries.isEmpty()) {
            headerOffsetPx = 0f
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .imePadding()
                .nestedScroll(nestedScrollConnection)
                .padding(horizontal = 12.dp, vertical = if (isLandscape) 4.dp else 8.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .focusProperties { canFocus = isHeaderFocusAllowed }
                    .onFocusChanged { if (it.hasFocus) headerOffsetPx = 0f }
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta -> collapseHeaderDelta(delta) },
                    )
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        if (headerHeightPx != placeable.height) {
                            headerHeightPx = placeable.height
                            headerOffsetPx = headerOffsetPx.coerceIn(-placeable.height.toFloat(), 0f)
                        }
                        val visibleHeight = (placeable.height + headerOffsetPx.roundToInt()).coerceAtLeast(0)
                        layout(placeable.width, visibleHeight) {
                            placeable.placeRelative(0, headerOffsetPx.roundToInt())
                        }
                    },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                LogControlHeaderCard(
                    isLandscape = isLandscape,
                    isLoggingEnabled = loggingStatus.isLoggingEnabled,
                    storedBytes = loggingStatus.storedBytes,
                    lineCount = filteredEntries.size,
                    hasStoredData =
                        loggingStatus.storedBytes > 0L ||
                            snapshot.totalBytes > 0L ||
                            snapshot.entries.isNotEmpty(),
                    followTail = followTail,
                    isExporting = isExporting,
                    formatSize = viewModel::formatSize,
                    onToggleLogging = { viewModel.toggleLogging() },
                    onToggleFollow = {
                        followTail = !followTail
                        if (followTail && filteredEntries.isNotEmpty()) {
                            coroutineScope.launch {
                                listState.scrollToItem(filteredEntries.lastIndex)
                            }
                        }
                    },
                    onCopy = {
                        val text = filteredEntries.joinToString("\n") { it.rawLine }
                        clipboardManager.setText(AnnotatedString(text))
                        Toast.makeText(
                            context,
                            context.getString(R.string.logging_copied_toast, filteredEntries.size),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    onClear = { viewModel.clearStoredLogs() },
                    onExport = launchSaveLogs,
                    onShare = { viewModel.shareLogs() },
                )

                Spacer(modifier = Modifier.height(if (isLandscape) 6.dp else 8.dp))

                if (!isLandscape) {
                    LogFilterChipsRow(
                        selectedFilter = selectedFilter,
                        isVerboseEnabled = loggingStatus.isVerboseNativeEnabled,
                        onSelectFilter = { selectedFilterName = it.name },
                        onToggleVerbose = {
                            viewModel.setVerboseNativeLogging(!loggingStatus.isVerboseNativeEnabled)
                        },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta -> collapseHeaderDelta(delta) },
                    ),
        ) {
            if (isLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LogFilterChipsRow(
                        modifier = Modifier.weight(1f),
                        selectedFilter = selectedFilter,
                        isVerboseEnabled = loggingStatus.isVerboseNativeEnabled,
                        onSelectFilter = { selectedFilterName = it.name },
                        onToggleVerbose = {
                            viewModel.setVerboseNativeLogging(!loggingStatus.isVerboseNativeEnabled)
                        },
                    )
                    CompactLogSearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        onFocusChanged = { isSearchFocused = it },
                        onSubmit = { focusManager.clearFocus(true) },
                        modifier =
                            Modifier
                                .width(220.dp)
                                .height(36.dp),
                    )
                }
            } else {
                CompactLogSearchField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    onFocusChanged = { isSearchFocused = it },
                    onSubmit = { focusManager.clearFocus(true) },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(if (isLandscape) 6.dp else 8.dp))

        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0B0D12))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                    ),
        ) {
            if (filteredEntries.isEmpty()) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .draggable(
                                orientation = Orientation.Vertical,
                                state = rememberDraggableState { delta -> collapseHeaderDelta(delta) },
                            )
                            .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(id = R.string.logging_empty_state),
                        color = Color(0xFF9EA7B3),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .focusable()
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.type != KeyEventType.KeyDown) {
                                    return@onPreviewKeyEvent false
                                }
                                when (keyEvent.key) {
                                    Key.DirectionUp, Key.PageUp -> {
                                        val step = if (keyEvent.key == Key.PageUp) -600f else -160f
                                        val atVeryTop =
                                            listState.firstVisibleItemIndex == 0 &&
                                                listState.firstVisibleItemScrollOffset == 0 &&
                                                headerOffsetPx >= 0f
                                        if (atVeryTop) {
                                            false
                                        } else {
                                            followTail = false
                                            coroutineScope.launch {
                                                val scrolled = listState.scrollBy(step)
                                                if (scrolled == 0f || !listState.canScrollBackward) {
                                                    collapseHeaderDelta(-step)
                                                }
                                            }
                                            true
                                        }
                                    }
                                    Key.DirectionDown, Key.PageDown -> {
                                        val step = if (keyEvent.key == Key.PageDown) 600f else 160f
                                        if (!listState.canScrollForward) {
                                            false
                                        } else {
                                            coroutineScope.launch {
                                                collapseHeaderDelta(-step)
                                                listState.scrollBy(step)
                                            }
                                            true
                                        }
                                    }
                                    else -> false
                                }
                            },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    items(
                        items = filteredEntries,
                        key = { it.id },
                    ) { entry ->
                        LogConsoleLineRow(entry = entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun LogControlHeaderCard(
    isLandscape: Boolean,
    isLoggingEnabled: Boolean,
    storedBytes: Long,
    lineCount: Int,
    hasStoredData: Boolean,
    followTail: Boolean,
    isExporting: Boolean,
    formatSize: (Long) -> String,
    onToggleLogging: () -> Unit,
    onToggleFollow: () -> Unit,
    onCopy: () -> Unit,
    onClear: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (isLandscape) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LogStatusSummary(
                    modifier =
                        Modifier
                            .weight(1f)
                            .widthIn(min = 96.dp),
                    isLoggingEnabled = isLoggingEnabled,
                    storedBytes = storedBytes,
                    lineCount = lineCount,
                    formatSize = formatSize,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LogUtilityIconButtons(
                        compact = true,
                        lineCount = lineCount,
                        hasStoredData = hasStoredData,
                        followTail = followTail,
                        onToggleFollow = onToggleFollow,
                        onCopy = onCopy,
                        onClear = onClear,
                    )
                    LogExportShareButtons(
                        compact = true,
                        isExporting = isExporting,
                        onExport = onExport,
                        onShare = onShare,
                    )
                    LoggingStartStopButton(
                        isLoggingEnabled = isLoggingEnabled,
                        onToggle = onToggleLogging,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    LogStatusSummary(
                        modifier = Modifier.weight(1f),
                        isLoggingEnabled = isLoggingEnabled,
                        storedBytes = storedBytes,
                        lineCount = lineCount,
                        formatSize = formatSize,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    LoggingStartStopButton(
                        isLoggingEnabled = isLoggingEnabled,
                        onToggle = onToggleLogging,
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    LogUtilityIconButtons(
                        compact = false,
                        lineCount = lineCount,
                        hasStoredData = hasStoredData,
                        followTail = followTail,
                        onToggleFollow = onToggleFollow,
                        onCopy = onCopy,
                        onClear = onClear,
                    )
                    LogExportShareButtons(
                        compact = false,
                        isExporting = isExporting,
                        onExport = onExport,
                        onShare = onShare,
                    )
                }
            }
        }
    }
}

@Composable
private fun LogStatusSummary(
    isLoggingEnabled: Boolean,
    storedBytes: Long,
    lineCount: Int,
    formatSize: (Long) -> String,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        val indicatorColor =
            if (isLoggingEnabled) {
                Color(0xFF4CAF50)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            }
        Box(
            modifier =
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(indicatorColor),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = LoggingStatusLabel(isLoggingEnabled, storedBytes, formatSize),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.logging_line_count, lineCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LogUtilityIconButtons(
    compact: Boolean,
    lineCount: Int,
    hasStoredData: Boolean,
    followTail: Boolean,
    onToggleFollow: () -> Unit,
    onCopy: () -> Unit,
    onClear: () -> Unit,
) {
    val buttonModifier = if (compact) Modifier.size(36.dp) else Modifier
    val iconModifier = if (compact) Modifier.size(19.dp) else Modifier

    Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 2.dp)) {
        IconButton(
            onClick = onToggleFollow,
            modifier = buttonModifier,
        ) {
            Icon(
                imageVector = Icons.Filled.VerticalAlignBottom,
                contentDescription = stringResource(R.string.viewport_alignment_names_bottom),
                modifier = iconModifier,
                tint =
                    if (followTail) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }

        IconButton(
            enabled = lineCount > 0,
            onClick = onCopy,
            modifier = buttonModifier,
        ) {
            Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = stringResource(android.R.string.copy),
                modifier = iconModifier,
            )
        }

        IconButton(
            enabled = hasStoredData,
            onClick = onClear,
            modifier = buttonModifier,
        ) {
            Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = stringResource(R.string.logging_clear_logs),
                modifier = iconModifier,
            )
        }
    }
}

@Composable
private fun LogExportShareButtons(
    compact: Boolean,
    isExporting: Boolean,
    onExport: () -> Unit,
    onShare: () -> Unit,
) {
    val iconButtonModifier = if (compact) Modifier.size(36.dp) else Modifier
    val iconModifier = if (compact) Modifier.size(19.dp) else Modifier

    val shareButton: @Composable () -> Unit = {
        IconButton(
            enabled = !isExporting,
            onClick = onShare,
            modifier = iconButtonModifier,
        ) {
            Icon(
                imageVector = Icons.Filled.Share,
                contentDescription = stringResource(R.string.logging_share_logs),
                modifier = iconModifier,
            )
        }
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (compact) {
            IconButton(
                enabled = !isExporting,
                onClick = onExport,
                modifier = iconButtonModifier,
            ) {
                if (isExporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.FileUpload,
                        contentDescription = stringResource(R.string.core_settings_export_action),
                        modifier = iconModifier,
                    )
                }
            }
            shareButton()
        } else {
            shareButton()
            FilledTonalButton(
                enabled = !isExporting,
                onClick = onExport,
                shape = RoundedCornerShape(100),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                if (isExporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.FileUpload,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.core_settings_export_action),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CompactLogSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = stringResource(R.string.logging_search_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                InterceptPlatformTextInput(
                    interceptor = { request, nextHandler ->
                        val wrappedRequest =
                            PlatformTextInputMethodRequest { outAttrs ->
                                request.createInputConnection(outAttrs).also {
                                    outAttrs.imeOptions =
                                        outAttrs.imeOptions or
                                        EditorInfo.IME_FLAG_NO_EXTRACT_UI or
                                        EditorInfo.IME_FLAG_NO_FULLSCREEN
                                }
                            }
                        nextHandler.startInputMethod(wrappedRequest)
                    },
                ) {
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        textStyle =
                            LocalTextStyle.current.merge(
                                MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                            ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions =
                            KeyboardActions(
                                onDone = { onSubmit() },
                                onSearch = { onSubmit() },
                            ),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .onFocusChanged { onFocusChanged(it.isFocused) }
                                .trackControllerTextInputFocus(),
                    )
                }
            }
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.search_recent_clear),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogFilterChipsRow(
    selectedFilter: LogConsoleFilter,
    isVerboseEnabled: Boolean,
    onSelectFilter: (LogConsoleFilter) -> Unit,
    onToggleVerbose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(LogConsoleFilter.entries) { filter ->
            FilterChip(
                selected = selectedFilter == filter,
                onClick = { onSelectFilter(filter) },
                label = {
                    Text(
                        text = stringResource(id = filter.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
            )
        }
        item {
            FilterChip(
                selected = isVerboseEnabled,
                onClick = onToggleVerbose,
                label = {
                    Text(
                        text = stringResource(id = R.string.logging_verbose_title),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
            )
        }
    }
}

@Composable
private fun LogConsoleLineRow(entry: LogLineEntry) {
    val levelColor =
        when (entry.level) {
            LogLevel.ERROR, LogLevel.FATAL -> Color(0xFFEF5350)
            LogLevel.WARN -> Color(0xFFFFB74D)
            LogLevel.INFO -> Color(0xFF4FC3F7)
            LogLevel.DEBUG -> Color(0xFFA5D6A7)
            LogLevel.VERBOSE -> Color(0xFF78909C)
            LogLevel.UNKNOWN -> Color(0xFF9E9E9E)
        }
    val shortTime =
        if (entry.timestamp.length >= 23) {
            entry.timestamp.substring(11, 23)
        } else {
            entry.timestamp
        }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "${entry.level.code}",
            color = Color(0xFF0B0D12),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier =
                Modifier
                    .padding(top = 2.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(levelColor)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (shortTime.isNotEmpty()) {
                    Text(
                        text = shortTime,
                        color = Color(0xFF7B8491),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = "${entry.stream.displayLabel}/${entry.tag}",
                    color = levelColor.copy(alpha = 0.92f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = entry.message,
                color = Color(0xFFE6EDF3),
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

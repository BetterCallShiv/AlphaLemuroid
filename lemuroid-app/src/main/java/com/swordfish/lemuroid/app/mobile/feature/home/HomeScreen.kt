package com.swordfish.lemuroid.app.mobile.feature.home

import android.Manifest
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.LocalMainLayoutConfig
import com.swordfish.lemuroid.app.mobile.feature.playactivity.DeletePlayActivityEntryDialog
import com.swordfish.lemuroid.app.mobile.feature.playactivity.PlayActivityEntry
import com.swordfish.lemuroid.app.mobile.feature.playactivity.PlayActivityRow
import com.swordfish.lemuroid.app.mobile.feature.playactivity.PlayActivityTimeRange
import com.swordfish.lemuroid.app.mobile.feature.playactivity.playActivityTimeRangeLabel
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.CoverBlurredBackdrop
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidDropdownMenu
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidGameCard
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalGameLaunchTransition
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.lemuroidFocusPopOut
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.lemuroidPressBounce
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.rememberCoverBlurredBackdrop
import com.swordfish.lemuroid.app.mobile.shared.controller.AcquireControllerModalBlock
import com.swordfish.lemuroid.app.mobile.shared.controller.GameDetailsButtonIcon
import com.swordfish.lemuroid.app.mobile.shared.controller.RegisterControllerScrollTarget
import com.swordfish.lemuroid.app.mobile.shared.controller.controllerSelectedGame
import com.swordfish.lemuroid.app.mobile.shared.controller.focusReturnGroup
import com.swordfish.lemuroid.app.mobile.shared.controller.focusReturnItem
import com.swordfish.lemuroid.app.mobile.shared.controller.trackControllerTextInputFocus
import com.swordfish.lemuroid.app.shared.covers.CoverUtils
import com.swordfish.lemuroid.app.shared.covers.rememberCoverUrl
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.app.utils.android.rememberAllFilesAccessLauncher
import com.swordfish.lemuroid.app.utils.games.PlayTimeFormatter
import com.swordfish.lemuroid.common.displayDetailsSettingsScreen
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.db.entity.CollectionWithGames
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.db.entity.GameCollection
import java.util.Locale

private val STARTER_COLLECTION_RESOURCES = listOf(
    R.string.starter_collection_playing,
    R.string.starter_collection_completed,
)

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel,
    showQuickPlayButton: Boolean = false,
    onGameClick: (Game) -> Unit,
    onGameDetails: (Game) -> Unit,
    onGamePlay: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onGameFavoriteToggle: (Game, Boolean) -> Unit,
    onOpenCoreSelection: () -> Unit,
    onOpenAppearanceSettings: () -> Unit,
    onOpenPlayActivity: () -> Unit = {},
    missingCoresCount: Int = 0,
    onDownloadMissingCores: () -> Unit = {},
    onDismissMissingCores: () -> Unit = {},
    coreUpdatesCount: Int = 0,
    onOpenCoreUpdates: () -> Unit = {},
    onDismissCoreUpdates: () -> Unit = {},
) {
    val context = LocalContext.current
    val applicationContext = context.applicationContext

    ComposableLifecycle { _, event ->
        when (event) {
            Lifecycle.Event.ON_RESUME -> {
                viewModel.updatePermissions(applicationContext)
            }
            else -> { }
        }
    }

    val permissionsLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { isGranted: Boolean ->
            if (!isGranted) {
                context.displayDetailsSettingsScreen()
            }
        }

    val requestAllFilesAccess =
        rememberAllFilesAccessLauncher {
            viewModel.updatePermissions(applicationContext)
        }

    val state = viewModel.getViewStates().collectAsState(HomeViewModel.UIState())
    HomeScreenContent(
        modifier = modifier,
        state = state.value,
        showQuickPlayButton = showQuickPlayButton,
        onGameClicked = onGameClick,
        onGameDetails = onGameDetails,
        onGamePlay = onGamePlay,
        onGameLongClick = onGameLongClick,
        onGameFavoriteToggle = onGameFavoriteToggle,
        onOpenCoreSelection = onOpenCoreSelection,
        onOpenAppearanceSettings = onOpenAppearanceSettings,
        onOpenPlayActivity = onOpenPlayActivity,
        missingCoresCount = missingCoresCount,
        onDownloadMissingCores = onDownloadMissingCores,
        onDismissMissingCores = onDismissMissingCores,
        coreUpdatesCount = coreUpdatesCount,
        onOpenCoreUpdates = onOpenCoreUpdates,
        onDismissCoreUpdates = onDismissCoreUpdates,
        onEnableNotificationsClicked = {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                return@HomeScreenContent
            }
            permissionsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
        onEnableMicrophoneClicked = { permissionsLauncher.launch(Manifest.permission.RECORD_AUDIO) },
        onDismissMicrophoneClicked = { viewModel.dismissMicrophoneBanner() },
        onEnableAllFilesAccessClicked = requestAllFilesAccess,
        onDismissAllFilesAccessClicked = { viewModel.dismissAllFilesAccessBanner() },
        onSetDirectoryClicked = { viewModel.changeLocalStorageFolder(context) },
        onCreateCollection = { viewModel.createCollection(it) },
        onRenameCollection = { col, newName -> viewModel.renameCollection(col, newName) },
        onDeleteCollection = { viewModel.deleteCollection(it) },
        onShuffleTopRated = { viewModel.shuffleTopRated() },
        onShuffleDiscovery = { viewModel.shuffleDiscovery() },
        onPlayActivityTimeRangeSelected = { viewModel.setPlayActivityTimeRange(it) },
        onDeletePlayActivityEntry = { viewModel.deletePlayActivityEntry(it) },
        onLibraryStatsOpened = {
            viewModel.refreshMediaStats()
            viewModel.refreshSystemRomSizes()
        },
    )
}

@Composable
private fun HomeScreenContent(
    modifier: Modifier = Modifier,
    state: HomeViewModel.UIState,
    showQuickPlayButton: Boolean,
    onGameClicked: (Game) -> Unit,
    onGameDetails: (Game) -> Unit,
    onGamePlay: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onGameFavoriteToggle: (Game, Boolean) -> Unit,
    onOpenCoreSelection: () -> Unit,
    onOpenAppearanceSettings: () -> Unit,
    onOpenPlayActivity: () -> Unit,
    missingCoresCount: Int,
    onDownloadMissingCores: () -> Unit,
    onDismissMissingCores: () -> Unit,
    coreUpdatesCount: Int,
    onOpenCoreUpdates: () -> Unit,
    onDismissCoreUpdates: () -> Unit,
    onEnableNotificationsClicked: () -> Unit,
    onEnableMicrophoneClicked: () -> Unit,
    onDismissMicrophoneClicked: () -> Unit,
    onEnableAllFilesAccessClicked: () -> Unit,
    onDismissAllFilesAccessClicked: () -> Unit,
    onSetDirectoryClicked: () -> Unit,
    onCreateCollection: (String) -> Unit,
    onRenameCollection: (GameCollection, String) -> Unit,
    onDeleteCollection: (GameCollection) -> Unit,
    onShuffleTopRated: () -> Unit,
    onShuffleDiscovery: () -> Unit,
    onPlayActivityTimeRangeSelected: (PlayActivityTimeRange) -> Unit,
    onDeletePlayActivityEntry: (Long) -> Unit,
    onLibraryStatsOpened: () -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showLibraryStatsDialog by remember { mutableStateOf(false) }
    var sessionToDelete by remember { mutableStateOf<PlayActivityEntry?>(null) }
    var collectionToRename by remember { mutableStateOf<GameCollection?>(null) }
    var collectionToDelete by remember { mutableStateOf<GameCollection?>(null) }
    val scrollState = rememberScrollState()
    RegisterControllerScrollTarget(scrollState)
    AcquireControllerModalBlock(
        showCreateDialog ||
            showLibraryStatsDialog ||
            sessionToDelete != null ||
            collectionToRename != null ||
            collectionToDelete != null,
    )
    val layoutConfig = LocalMainLayoutConfig.current
    val sectionSpacing = if (layoutConfig.compactSpacing) 4.dp else 8.dp

    Column(
        modifier =
            modifier
                .focusReturnGroup()
                .verticalScroll(scrollState)
                .padding(
                    top = if (layoutConfig.compactSpacing) 6.dp else 8.dp,
                    bottom = if (layoutConfig.compactSpacing) 10.dp else 16.dp,
                ),
        verticalArrangement = Arrangement.spacedBy(sectionSpacing),
    ) {
        AnimatedVisibility(state.showNoNotificationPermissionCard) {
            HomeNotification(
                titleId = R.string.home_notification_title,
                messageId = R.string.home_notification_message,
                actionId = R.string.home_notification_action,
                onAction = onEnableNotificationsClicked,
            )
        }
        AnimatedVisibility(state.showNoGamesCard) {
            HomeNotification(
                titleId = R.string.home_empty_title,
                messageId = R.string.home_empty_message,
                actionId = R.string.home_empty_action,
                onAction = onSetDirectoryClicked,
                enabled = !state.indexInProgress,
            )
        }
        AnimatedVisibility(state.showNoMicrophonePermissionCard) {
            HomeNotification(
                titleId = R.string.home_microphone_title,
                messageId = R.string.home_microphone_message,
                actionId = R.string.home_microphone_action,
                dismissActionId = R.string.home_microphone_dismiss,
                onAction = onEnableMicrophoneClicked,
                onDismiss = onDismissMicrophoneClicked,
            )
        }
        AnimatedVisibility(state.showAllFilesAccessCard) {
            HomeNotification(
                titleId = R.string.home_all_files_title,
                messageId = R.string.home_all_files_message,
                actionId = R.string.home_microphone_action,
                dismissActionId = R.string.home_microphone_dismiss,
                onAction = onEnableAllFilesAccessClicked,
                onDismiss = onDismissAllFilesAccessClicked,
            )
        }
        AnimatedVisibility(missingCoresCount > 0) {
            HomeNotification(
                title = stringResource(R.string.home_missing_cores_title),
                message = pluralStringResource(R.plurals.home_missing_cores_message, missingCoresCount, missingCoresCount),
                actionText = stringResource(R.string.home_missing_cores_action),
                dismissActionText = stringResource(R.string.home_microphone_dismiss),
                onAction = onDownloadMissingCores,
                onDismiss = onDismissMissingCores,
            )
        }
        AnimatedVisibility(coreUpdatesCount > 0) {
            HomeNotification(
                title = stringResource(R.string.home_core_updates_title),
                message = pluralStringResource(R.plurals.home_core_updates_message, coreUpdatesCount, coreUpdatesCount),
                actionText = stringResource(R.string.home_core_updates_action),
                dismissActionText = stringResource(R.string.home_microphone_dismiss),
                onAction = onOpenCoreUpdates,
                onDismiss = onDismissCoreUpdates,
            )
        }
        AnimatedVisibility(state.showDesmumeDeprecatedCard) {
            HomeNotification(
                titleId = R.string.home_notification_desmume_deprecated_title,
                messageId = R.string.home_notification_desmume_deprecated_message,
                actionId = R.string.home_notification_desmume_deprecated_action,
                onAction = onOpenCoreSelection,
            )
        }

        state.continuePlayingGame?.let { heroGame ->
            ContinuePlayingHeroCard(
                game = heroGame,
                rating = state.ratingsByGameId[heroGame.id],
                onClick = { onGameClicked(heroGame) },
                onDetails = { onGameDetails(heroGame) },
                onPlay = { onGamePlay(heroGame) },
                onLongClick = { onGameLongClick(heroGame) },
            )
        }

        HomeRow(
            title = stringResource(id = R.string.recent),
            icon = Icons.Default.History,
            games = state.recentGames,
            ratingsByGameId = state.ratingsByGameId,
            showQuickPlayButton = showQuickPlayButton,
            onGameClicked = onGameClicked,
            onGamePlay = onGamePlay,
            onGameLongClick = onGameLongClick,
            onGameFavoriteToggle = onGameFavoriteToggle,
        )

        if (state.showCollectionsSection && !state.showNoGamesCard && state.collections.isNotEmpty()) {
            CollectionsSection(
                collections = state.collections,
                ratingsByGameId = state.ratingsByGameId,
                showQuickPlayButton = showQuickPlayButton,
                onNewCollectionClick = { showCreateDialog = true },
                onQuickCreateCollection = onCreateCollection,
                onRenameCollection = { collectionToRename = it },
                onDeleteCollection = { collectionToDelete = it },
                onGameClicked = onGameClicked,
                onGamePlay = onGamePlay,
                onGameLongClick = onGameLongClick,
                onGameFavoriteToggle = onGameFavoriteToggle,
            )
        }

        HomeRow(
            title = stringResource(id = R.string.favorites),
            icon = Icons.Default.Favorite,
            games = state.favoritesGames,
            ratingsByGameId = state.ratingsByGameId,
            showQuickPlayButton = showQuickPlayButton,
            onGameClicked = onGameClicked,
            onGamePlay = onGamePlay,
            onGameLongClick = onGameLongClick,
            onGameFavoriteToggle = onGameFavoriteToggle,
        )

        if (state.showTopRatedSection) {
            HomeRow(
                title = stringResource(id = R.string.home_top_rated),
                icon = Icons.Default.Star,
                iconTint = Color(0xFFFFC107),
                games = state.topRatedGames,
                ratingsByGameId = state.ratingsByGameId,
                showQuickPlayButton = showQuickPlayButton,
                onGameClicked = onGameClicked,
                onGamePlay = onGamePlay,
                onGameLongClick = onGameLongClick,
                onGameFavoriteToggle = onGameFavoriteToggle,
                trailingAction = {
                    IconButton(
                        onClick = onShuffleTopRated,
                        modifier =
                            Modifier
                                .size(34.dp)
                                .lemuroidFocusPopOut(
                                    focusedScale = 1.1f,
                                    focusedElevation = 0.dp,
                                    borderWidth = 1.5.dp,
                                    shape = CircleShape,
                                    useHasFocus = false,
                                ),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = stringResource(id = R.string.home_top_rated),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
            )
        }

        if (state.showDiscoverSection) {
            HomeRow(
                title = stringResource(id = R.string.discover),
                icon = Icons.Default.Explore,
                games = state.discoveryGames,
                ratingsByGameId = state.ratingsByGameId,
                showQuickPlayButton = showQuickPlayButton,
                onGameClicked = onGameClicked,
                onGamePlay = onGamePlay,
                onGameLongClick = onGameLongClick,
                onGameFavoriteToggle = onGameFavoriteToggle,
                trailingAction = {
                    IconButton(
                        onClick = onShuffleDiscovery,
                        modifier =
                            Modifier
                                .size(34.dp)
                                .lemuroidFocusPopOut(
                                    focusedScale = 1.1f,
                                    focusedElevation = 0.dp,
                                    borderWidth = 1.5.dp,
                                    shape = CircleShape,
                                    useHasFocus = false,
                                ),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = stringResource(id = R.string.discover),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
            )
        }

        if (!state.isLoading &&
            state.showCollectionsSection &&
            !state.showNoGamesCard &&
            state.collections.isEmpty()
        ) {
            CollectionsSection(
                collections = state.collections,
                ratingsByGameId = state.ratingsByGameId,
                showQuickPlayButton = showQuickPlayButton,
                onNewCollectionClick = { showCreateDialog = true },
                onQuickCreateCollection = onCreateCollection,
                onRenameCollection = { collectionToRename = it },
                onDeleteCollection = { collectionToDelete = it },
                onGameClicked = onGameClicked,
                onGamePlay = onGamePlay,
                onGameLongClick = onGameLongClick,
                onGameFavoriteToggle = onGameFavoriteToggle,
            )
        }

        if (
            state.showPlayActivitySection &&
            !state.showNoGamesCard &&
            (state.libraryStats.totalPlayTimeMs > 0L || state.playActivitySummary.totalSessionCount > 0)
        ) {
            PlayActivityCard(
                summary = state.playActivitySummary,
                onTimeRangeSelected = onPlayActivityTimeRangeSelected,
                onSessionGameClick = onGameDetails,
                onDeleteSessionClick = { sessionToDelete = it },
                onViewAllClick = onOpenPlayActivity,
            )
        }

        if (state.showLibraryStatsSection && !state.showNoGamesCard && state.libraryStats.totalGames > 0) {
            LibraryStatsSummaryCard(
                stats = state.libraryStats,
                onClick = {
                    onLibraryStatsOpened()
                    showLibraryStatsDialog = true
                },
            )
        }

        if (!state.isLoading && !state.hasAnyVisibleSection) {
            AllHomeSectionsHiddenCard(
                onOpenAppearanceSettings = onOpenAppearanceSettings,
            )
        }
    }

    sessionToDelete?.let { session ->
        DeletePlayActivityEntryDialog(
            session = session,
            onConfirm = {
                onDeletePlayActivityEntry(session.id)
                sessionToDelete = null
            },
            onDismiss = { sessionToDelete = null },
        )
    }

    if (showLibraryStatsDialog) {
        LibraryStatsDialog(
            stats = state.libraryStats,
            onDismiss = { showLibraryStatsDialog = false },
        )
    }

    if (showCreateDialog) {
        CollectionNameDialog(
            title = stringResource(R.string.collection_create_title),
            confirmLabel = stringResource(R.string.collection_create_action),
            initialName = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                onCreateCollection(name)
                showCreateDialog = false
            },
        )
    }

    collectionToRename?.let { collection ->
        CollectionNameDialog(
            title = stringResource(R.string.collection_rename_title),
            confirmLabel = stringResource(R.string.collection_rename_action),
            initialName = collection.name,
            onDismiss = { collectionToRename = null },
            onConfirm = { newName ->
                onRenameCollection(collection, newName)
                collectionToRename = null
            },
        )
    }

    collectionToDelete?.let { collection ->
        LemuroidAlertDialog(
            onDismissRequest = { collectionToDelete = null },
            title = { Text(text = stringResource(R.string.collection_delete_title)) },
            text = { Text(text = stringResource(R.string.collection_delete_message, collection.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCollection(collection)
                        collectionToDelete = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.dialog_delete_rom_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { collectionToDelete = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun AllHomeSectionsHiddenCard(
    onOpenAppearanceSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.VisibilityOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.home_all_sections_hidden_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.home_all_sections_hidden_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            FilledTonalButton(onClick = onOpenAppearanceSettings) {
                Text(stringResource(R.string.home_manage_sections_action))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ContinuePlayingHeroCard(
    game: Game,
    rating: Float? = null,
    onClick: () -> Unit,
    onDetails: () -> Unit,
    onPlay: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val isCompactWidth = LocalConfiguration.current.screenWidthDp < 380
    val heroPadding = if (isCompactWidth) 12.dp else 14.dp
    val coverWidth = if (isCompactWidth) 96.dp else 112.dp
    val buttonGap = if (isCompactWidth) 6.dp else 8.dp
    val fallbackDrawable = remember(game) { CoverUtils.getFallbackDrawable(context, game) }
    val fallbackPainter = rememberDrawablePainter(drawable = fallbackDrawable)
    val coverUrl = rememberCoverUrl(game)
    val relativePlayed = remember(game.lastPlayedAt) {
        game.lastPlayedAt?.takeIf { it > 0L }?.let { ts ->
            DateUtils.getRelativeTimeSpanString(
                ts,
                System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS,
                DateUtils.FORMAT_ABBREV_RELATIVE,
            ).toString()
        }
    }
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh

    val heroShape = RoundedCornerShape(16.dp)
    val heroInteractionSource = remember { MutableInteractionSource() }
    val resumeInteractionSource = remember { MutableInteractionSource() }
    val detailsInteractionSource = remember { MutableInteractionSource() }
    val launchTransition = LocalGameLaunchTransition.current
    var coverBoundsInRoot by remember(game.id) { mutableStateOf<Rect?>(null) }
    var loadedCoverDrawable by remember(coverUrl) { mutableStateOf<android.graphics.drawable.Drawable?>(null) }
    val coverBackdrop = rememberCoverBlurredBackdrop(coverUrl, loadedCoverDrawable, isFitted = false)

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .controllerSelectedGame(game)
            .lemuroidFocusPopOut(
                focusedScale = 1.02f,
                focusedElevation = 8.dp,
                shape = heroShape,
                useHasFocus = true,
            )
            .lemuroidPressBounce(
                heroInteractionSource,
                pressedScale = 0.98f,
            )
            .clip(heroShape)
            .combinedClickable(
                interactionSource = heroInteractionSource,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = {
                    launchTransition?.clearPreparedSource()
                    onLongClick()
                },
            ),
        shape = heroShape,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
       
            if (!coverUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(coverUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0.55f),
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.48f),
                                Color.Black.copy(alpha = 0.68f),
                                Color.Black.copy(alpha = 0.78f),
                            ),
                        ),
                    ),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(heroPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(heroPadding),
            ) {
                Box(
                    modifier = Modifier
                        .width(coverWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .onGloballyPositioned { coverBoundsInRoot = it.boundsInRoot() },
                ) {
                    CoverBlurredBackdrop(backdrop = coverBackdrop)
                    key(game.id) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(coverUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = game.displayName(),
                            contentScale = ContentScale.Crop,
                            fallback = fallbackPainter,
                            error = fallbackPainter,
                            modifier = Modifier.fillMaxSize(),
                            onSuccess = { loadedCoverDrawable = it.result.drawable },
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    val continueText = stringResource(R.string.home_continue_playing)
                    val fullPlatformLabel = game.systemId.uppercase(Locale.US)
                    val shortPlatformLabel =
                        remember(game.systemId, context) {
                            runCatching {
                                context.getString(GameSystem.findById(game.systemId).shortTitleResId)
                            }.getOrDefault(game.systemId).uppercase(Locale.US)
                        }
                    val continueStyle =
                        MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                    val badgeStyle = MaterialTheme.typography.labelSmall
                    val textMeasurer = rememberTextMeasurer()
                    val density = LocalDensity.current
                    var availableWidthPx by remember { mutableIntStateOf(0) }
                    val platformLabel =
                        remember(
                            availableWidthPx,
                            continueText,
                            fullPlatformLabel,
                            shortPlatformLabel,
                            continueStyle,
                            badgeStyle,
                            density,
                        ) {
                            if (availableWidthPx <= 0) {
                                fullPlatformLabel
                            } else {
                                val titlePx = textMeasurer.measure(continueText, style = continueStyle).size.width
                                val badgeTextPx = textMeasurer.measure(fullPlatformLabel, style = badgeStyle).size.width
                                val chromePx = with(density) { (6.dp + 12.dp).toPx() }
                                if (titlePx + badgeTextPx + chromePx <= availableWidthPx) {
                                    fullPlatformLabel
                                } else {
                                    shortPlatformLabel
                                }
                            }
                        }

                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .onSizeChanged { availableWidthPx = it.width },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = continueText,
                            style = continueStyle,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
                        ) {
                            Text(
                                text = platformLabel,
                                style = badgeStyle,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    Text(
                        text = game.displayName(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    val playTimeText = remember(game.totalPlayTimeMs) {
                        if (game.totalPlayTimeMs > 0L) PlayTimeFormatter.format(game.totalPlayTimeMs) else null
                    }
                    val metaSubtitle = listOfNotNull(
                        relativePlayed,
                        playTimeText,
                    ).joinToString(" • ")

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (rating != null && rating > 0f) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = Color(0xFFFFC107),
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = String.format(Locale.US, "%.1f", rating),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }

                        if (metaSubtitle.isNotEmpty()) {
                            Text(
                                text = if (rating != null && rating > 0f) " • $metaSubtitle" else metaSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(buttonGap),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val inputModeManager = LocalInputModeManager.current
                        var isResumeFocused by remember(game.id) { mutableStateOf(false) }
                        var isDetailsFocused by remember(game.id) { mutableStateOf(false) }
                        val isResumeActiveFocus = isResumeFocused && inputModeManager.inputMode != InputMode.Touch
                        val isDetailsActiveFocus = isDetailsFocused && inputModeManager.inputMode != InputMode.Touch

                        Button(
                            onClick = {
                                launchTransition?.prepareSource(game.id, coverBoundsInRoot, 10.dp)
                                onPlay()
                            },
                            interactionSource = resumeInteractionSource,
                            border = if (isResumeActiveFocus) BorderStroke(2.dp, Color.White) else null,
                            contentPadding = PaddingValues(
                                horizontal = if (isCompactWidth) 11.dp else 14.dp,
                                vertical = 0.dp,
                            ),
                            modifier =
                                Modifier
                                    .height(36.dp)
                                    .onFocusChanged { isResumeFocused = it.isFocused }
                                    .lemuroidFocusPopOut(
                                        focusedScale = 1.06f,
                                        focusedElevation = 6.dp,
                                        borderWidth = 0.dp,
                                        shape = ButtonDefaults.shape,
                                        useHasFocus = false,
                                    )
                                    .lemuroidPressBounce(
                                        resumeInteractionSource,
                                        pressedScale = 0.95f,
                                    ),
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.game_context_menu_resume),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        FilledTonalButton(
                            onClick = onDetails,
                            interactionSource = detailsInteractionSource,
                            border =
                                if (isDetailsActiveFocus) {
                                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    null
                                },
                            contentPadding = PaddingValues(
                                horizontal = if (isCompactWidth) 10.dp else 12.dp,
                                vertical = 0.dp,
                            ),
                            modifier =
                                Modifier
                                    .height(36.dp)
                                    .onFocusChanged { isDetailsFocused = it.isFocused }
                                    .lemuroidFocusPopOut(
                                        focusedScale = 1.06f,
                                        focusedElevation = 6.dp,
                                        borderWidth = 0.dp,
                                        shape = ButtonDefaults.shape,
                                        useHasFocus = false,
                                    )
                                    .lemuroidPressBounce(
                                        detailsInteractionSource,
                                        pressedScale = 0.95f,
                                    ),
                        ) {
                            GameDetailsButtonIcon(16.dp)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.home_continue_details),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionsSection(
    collections: List<CollectionWithGames>,
    ratingsByGameId: Map<Int, Float>,
    showQuickPlayButton: Boolean,
    onNewCollectionClick: () -> Unit,
    onQuickCreateCollection: (String) -> Unit,
    onRenameCollection: (GameCollection) -> Unit,
    onDeleteCollection: (GameCollection) -> Unit,
    onGameClicked: (Game) -> Unit,
    onGamePlay: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onGameFavoriteToggle: (Game, Boolean) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Bookmarks,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.home_collections),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            val collectionsInputModeManager = LocalInputModeManager.current
            var isNewCollectionFocused by remember { mutableStateOf(false) }
            val isNewCollectionActiveFocus =
                isNewCollectionFocused && collectionsInputModeManager.inputMode != InputMode.Touch
            FilledTonalButton(
                onClick = onNewCollectionClick,
                border =
                    if (isNewCollectionActiveFocus) {
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    } else {
                        null
                    },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier =
                    Modifier
                        .height(34.dp)
                        .onFocusChanged { isNewCollectionFocused = it.isFocused }
                        .lemuroidFocusPopOut(
                            focusedScale = 1.06f,
                            focusedElevation = 6.dp,
                            borderWidth = 0.dp,
                            shape = ButtonDefaults.shape,
                            useHasFocus = false,
                        ),
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.home_collections_new),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        if (collections.isEmpty()) {
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.home_collections_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.home_collections_empty_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(STARTER_COLLECTION_RESOURCES) { nameRes ->
                            val starterName = stringResource(nameRes)
                            SuggestionChip(
                                onClick = { onQuickCreateCollection(starterName) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = { Text(text = starterName) },
                            )
                        }
                    }
                }
            }
        } else {
            collections.forEach { collectionWithGames ->
                CollectionShelf(
                    collectionWithGames = collectionWithGames,
                    ratingsByGameId = ratingsByGameId,
                    showQuickPlayButton = showQuickPlayButton,
                    onRename = { onRenameCollection(collectionWithGames.collection) },
                    onDelete = { onDeleteCollection(collectionWithGames.collection) },
                    onGameClicked = onGameClicked,
                    onGamePlay = onGamePlay,
                    onGameLongClick = onGameLongClick,
                    onGameFavoriteToggle = onGameFavoriteToggle,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CollectionShelf(
    collectionWithGames: CollectionWithGames,
    ratingsByGameId: Map<Int, Float>,
    showQuickPlayButton: Boolean,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onGameClicked: (Game) -> Unit,
    onGamePlay: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onGameFavoriteToggle: (Game, Boolean) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = collectionWithGames.collection.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = collectionWithGames.games.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                LemuroidDropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.collection_rename_action)) },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.dialog_delete_rom_confirm),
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
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }

        if (collectionWithGames.games.isEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            ) {
                Text(
                    text = stringResource(R.string.home_collection_empty_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            ) {
                items(
                    count = collectionWithGames.games.size,
                    key = { index -> "col_${collectionWithGames.collection.id}_${collectionWithGames.games[index].id}" },
                ) { index ->
                    val game = collectionWithGames.games[index]
                    LemuroidGameCard(
                        modifier =
                            Modifier
                                .widthIn(0.dp, 136.dp)
                                .animateItem(),
                        game = game,
                        rating = ratingsByGameId[game.id],
                        showTitle = !LocalMainLayoutConfig.current.compactCoverOnlyGrid,
                        onClick = { onGameClicked(game) },
                        onLongClick = { onGameLongClick(game) },
                        onFavoriteToggle = { isFavorite -> onGameFavoriteToggle(game, isFavorite) },
                        onQuickPlayClick =
                            if (showQuickPlayButton) {
                                { onGamePlay(game) }
                            } else {
                                null
                            },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeRow(
    title: String,
    icon: ImageVector,
    games: List<Game>,
    ratingsByGameId: Map<Int, Float>,
    showQuickPlayButton: Boolean,
    onGameClicked: (Game) -> Unit,
    onGamePlay: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    onGameFavoriteToggle: (Game, Boolean) -> Unit,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    if (games.isEmpty()) {
        return
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = if (trailingAction != null) 8.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = games.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            trailingAction?.invoke()
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        ) {
            items(games.size, key = { index -> "${games[index].id}_$index" }) { index ->
                val game = games[index]
                LemuroidGameCard(
                    modifier =
                        Modifier
                            .widthIn(0.dp, 136.dp)
                            .animateItem(),
                    game = game,
                    rating = ratingsByGameId[game.id],
                    showTitle = !LocalMainLayoutConfig.current.compactCoverOnlyGrid,
                    onClick = { onGameClicked(game) },
                    onLongClick = { onGameLongClick(game) },
                    onFavoriteToggle = { isFavorite -> onGameFavoriteToggle(game, isFavorite) },
                    onQuickPlayClick =
                        if (showQuickPlayButton) {
                            { onGamePlay(game) }
                        } else {
                            null
                        },
                )
            }
        }
    }
}

@Composable
private fun CollectionNameDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.collection_name_hint)) },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .trackControllerTextInputFocus(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim()) },
                enabled = name.trim().isNotEmpty(),
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PlayActivityCard(
    summary: HomeViewModel.PlayActivitySummary,
    onTimeRangeSelected: (PlayActivityTimeRange) -> Unit,
    onSessionGameClick: (Game) -> Unit,
    onDeleteSessionClick: (PlayActivityEntry) -> Unit,
    onViewAllClick: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "playActivityChevron",
    )
    val headerInteractionSource = remember { MutableInteractionSource() }
    val avgMetric =
        if (summary.rangeSessionCount > 0 && summary.averageSessionMs > 0L) {
            PlayTimeFormatter.format(summary.averageSessionMs)
        } else {
            stringResource(R.string.home_play_activity_empty_metric)
        }
    val rangeMetricValue =
        if (summary.selectedRange == PlayActivityTimeRange.ALL_TIME) {
            summary.totalSessionCount.toString()
        } else {
            PlayTimeFormatter.format(summary.rangePlayTimeMs)
        }
    val rangeMetricLabel =
        when (summary.selectedRange) {
            PlayActivityTimeRange.TODAY -> stringResource(R.string.home_play_activity_date_today)
            PlayActivityTimeRange.SEVEN_DAYS -> stringResource(R.string.home_play_activity_last_7_days)
            PlayActivityTimeRange.MONTH -> stringResource(R.string.home_play_activity_metric_month)
            PlayActivityTimeRange.YEAR -> stringResource(R.string.home_play_activity_metric_year)
            PlayActivityTimeRange.ALL_TIME -> stringResource(R.string.home_play_activity_metric_sessions)
        }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .focusReturnItem()
                    .focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    }
                    .lemuroidFocusPopOut(
                        focusedScale = 1.02f,
                        focusedElevation = 0.dp,
                        borderWidth = 1.5.dp,
                        shape = RoundedCornerShape(10.dp),
                        useHasFocus = false,
                    )
                    .clickable(
                        interactionSource = headerInteractionSource,
                        indication = LocalIndication.current,
                    ) {
                        expanded = !expanded
                    }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.home_play_activity),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (summary.rangeSessionCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.home_play_activity_count,
                                    summary.rangeSessionCount,
                                    summary.rangeSessionCount,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = stringResource(
                            if (expanded) R.string.action_collapse else R.string.action_expand,
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(chevronRotation),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatMetricTile(
                    value = rangeMetricValue,
                    label = rangeMetricLabel,
                    modifier = Modifier.weight(1f),
                )
                StatMetricTile(
                    value = avgMetric,
                    label = stringResource(R.string.home_play_activity_avg_session),
                    modifier = Modifier.weight(1f),
                )
                StatMetricTile(
                    value = PlayTimeFormatter.format(summary.totalPlayTimeMs),
                    label = stringResource(R.string.home_play_activity_total_time),
                    modifier = Modifier.weight(1f),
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
                    HorizontalDivider()
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val ranges = PlayActivityTimeRange.entries
                        itemsIndexed(ranges) { index, range ->
                            FilterChip(
                                selected = summary.selectedRange == range,
                                onClick = { onTimeRangeSelected(range) },
                                label = {
                                    Text(
                                        text =
                                            when (range) {
                                                PlayActivityTimeRange.MONTH -> stringResource(R.string.home_play_activity_metric_month)
                                                PlayActivityTimeRange.YEAR -> stringResource(R.string.home_play_activity_metric_year)
                                                else -> playActivityTimeRangeLabel(range)
                                            },
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                    )
                                },
                                modifier = Modifier
                                    .focusProperties {
                                        if (index == 0) left = FocusRequester.Cancel
                                        if (index == ranges.lastIndex) right = FocusRequester.Cancel
                                    }
                                    .lemuroidFocusPopOut(
                                        focusedScale = 1.04f,
                                        focusedElevation = 0.dp,
                                        borderWidth = 1.5.dp,
                                        shape = RoundedCornerShape(8.dp),
                                        useHasFocus = false,
                                    ),
                            )
                        }
                    }

                    if (summary.totalSessionCount == 0) {
                        Text(
                            text = stringResource(R.string.home_play_activity_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                        )
                    } else if (summary.recentSessions.isEmpty()) {
                        Text(
                            text = stringResource(R.string.home_play_activity_empty_for_range),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                        )
                    } else {
                        summary.recentSessions.forEach { session ->
                            key(session.id) {
                                PlayActivityRow(
                                    session = session,
                                    referenceTimeMs = summary.referenceTimeMs,
                                    onClick = session.game?.let { game -> { onSessionGameClick(game) } },
                                    onDeleteClick = { onDeleteSessionClick(session) },
                                    blockLeftFocus = true,
                                )
                            }
                        }
                    }

                    if (summary.totalSessionCount > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                onClick = onViewAllClick,
                                modifier = Modifier
                                    .focusReturnItem()
                                    .focusProperties {
                                        left = FocusRequester.Cancel
                                        right = FocusRequester.Cancel
                                    }
                                    .lemuroidFocusPopOut(
                                        focusedScale = 1.04f,
                                        focusedElevation = 0.dp,
                                        borderWidth = 1.5.dp,
                                        shape = RoundedCornerShape(8.dp),
                                        useHasFocus = false,
                                    ),
                            ) {
                                Text(text = stringResource(R.string.home_play_activity_view_all))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryStatsSummaryCard(
    stats: HomeViewModel.LibraryStats,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val scrapedPercent = if (stats.totalGames > 0) {
        (stats.scrapedGames * 100) / stats.totalGames
    } else 0
    val mediaSizeFormatted = remember(stats.mediaStorageBytes) {
        android.text.format.Formatter.formatShortFileSize(context, stats.mediaStorageBytes)
    }

    ElevatedCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.BarChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.home_library_stats),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (stats.mediaStorageBytes > 0L) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = mediaSizeFormatted,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatMetricTile(
                    value = stats.totalGames.toString(),
                    label = stringResource(R.string.title_games),
                    modifier = Modifier.weight(1f),
                )
                StatMetricTile(
                    value = stats.totalSystems.toString(),
                    label = stringResource(R.string.title_systems),
                    modifier = Modifier.weight(1f),
                )
                StatMetricTile(
                    value = stats.playedGames.toString(),
                    label = stringResource(R.string.stats_played),
                    modifier = Modifier.weight(1f),
                )
                StatMetricTile(
                    value = "$scrapedPercent%",
                    label = stringResource(R.string.stats_scraped),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StatMetricTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LibraryStatsDialog(
    stats: HomeViewModel.LibraryStats,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val playedRatio = if (stats.totalGames > 0) {
        stats.playedGames.toFloat() / stats.totalGames.toFloat()
    } else 0f
    val scrapedRatio = if (stats.totalGames > 0) {
        stats.scrapedGames.toFloat() / stats.totalGames.toFloat()
    } else 0f
    val mediaSizeFormatted = remember(stats.mediaStorageBytes) {
        android.text.format.Formatter.formatShortFileSize(context, stats.mediaStorageBytes)
    }
    val maxSystemCount = (stats.systemBreakdown.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.BarChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(text = stringResource(R.string.home_library_stats))
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
            
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatMetricTile(
                        value = stats.totalGames.toString(),
                        label = stringResource(R.string.title_games),
                        modifier = Modifier.weight(1f),
                    )
                    StatMetricTile(
                        value = stats.favoriteGames.toString(),
                        label = stringResource(R.string.favorites),
                        modifier = Modifier.weight(1f),
                    )
                    StatMetricTile(
                        value = stats.collectionsCount.toString(),
                        label = stringResource(R.string.home_collections),
                        modifier = Modifier.weight(1f),
                    )
                }

            
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.stats_games_played_progress),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = "${stats.playedGames} / ${stats.totalGames}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { playedRatio.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                    )
                }

            
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.stats_scraped_coverage),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = "${stats.scrapedGames} / ${stats.totalGames} (${(scrapedRatio * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { scrapedRatio.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                    )
                }

            
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.stats_total_playtime),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = PlayTimeFormatter.format(stats.totalPlayTimeMs),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

            
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.stats_media_storage),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = stringResource(
                            R.string.stats_media_files_format,
                            mediaSizeFormatted,
                            stats.mediaFileCount,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (stats.systemBreakdown.isNotEmpty()) {
                    val totalRomBytes = remember(stats.systemRomBytes) {
                        stats.systemRomBytes.values.sum()
                    }
                    val totalRomSizeFormatted = remember(totalRomBytes) {
                        if (totalRomBytes > 0L) {
                            android.text.format.Formatter.formatShortFileSize(context, totalRomBytes)
                        } else null
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.stats_systems_breakdown),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (totalRomSizeFormatted != null) {
                            Text(
                                text = totalRomSizeFormatted,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        stats.systemBreakdown.forEach { entry ->
                            val systemLabel = GameSystem.findById(entry.systemId)
                                ?.let { stringResource(it.titleResId) }
                                ?: entry.systemId.uppercase()
                            val systemRomBytes = stats.systemRomBytes[entry.systemId] ?: 0L
                            val rightMetric = remember(entry.count, systemRomBytes) {
                                if (systemRomBytes > 0L) {
                                    val sizeLabel = android.text.format.Formatter.formatShortFileSize(
                                        context,
                                        systemRomBytes,
                                    )
                                    "${entry.count} ($sizeLabel)"
                                } else {
                                    entry.count.toString()
                                }
                            }
                            val fraction = entry.count.toFloat() / maxSystemCount.toFloat()
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = systemLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = rightMetric,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { fraction.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.close))
            }
        },
    )
}

@Composable
private fun HomeNotification(
    titleId: Int,
    messageId: Int,
    actionId: Int,
    dismissActionId: Int? = null,
    enabled: Boolean = true,
    onAction: () -> Unit = { },
    onDismiss: (() -> Unit)? = null,
) {
    HomeNotification(
        title = stringResource(titleId),
        message = stringResource(messageId),
        actionText = stringResource(actionId),
        dismissActionText = dismissActionId?.let { stringResource(it) },
        enabled = enabled,
        onAction = onAction,
        onDismiss = onDismiss,
    )
}

@Composable
private fun HomeNotification(
    title: String,
    message: String,
    actionText: String,
    dismissActionText: String? = null,
    enabled: Boolean = true,
    onAction: () -> Unit = { },
    onDismiss: (() -> Unit)? = null,
) {
    ElevatedCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(
                modifier = Modifier.align(Alignment.End),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dismissActionText != null && onDismiss != null) {
                    TextButton(onClick = onDismiss) {
                        Text(dismissActionText)
                    }
                }
                OutlinedButton(
                    onClick = onAction,
                    enabled = enabled,
                ) {
                    Text(actionText)
                }
            }
        }
    }
}

package com.swordfish.lemuroid.app.mobile.feature.gamedetails

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.RowScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.VideogameAsset
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.swordfish.lemuroid.app.mobile.shared.controller.RegisterControllerScrollTarget
import com.swordfish.lemuroid.app.shared.retroachievements.AchievementsUiState
import com.swordfish.lemuroid.app.shared.retroachievements.RetroAchievementsPreferences
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.main.LocalMainLayoutConfig
import com.swordfish.lemuroid.app.mobile.feature.playactivity.DeletePlayActivityEntryDialog
import com.swordfish.lemuroid.app.mobile.feature.playactivity.PlayActivityEntry
import com.swordfish.lemuroid.app.mobile.feature.playactivity.formatPlayActivityDate
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.utils.games.PlayTimeFormatter
import com.swordfish.lemuroid.lib.library.db.entity.PlaySession
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalGameLaunchTransition
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.lemuroidFocusPopOut
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.lemuroidPressBounce
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidGameImage
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LocalImmersiveUi
import com.swordfish.lemuroid.app.shared.covers.rememberShowsIcon
import com.swordfish.lemuroid.common.kotlin.cleanDescriptionText
import com.swordfish.lemuroid.common.kotlin.decodeHtmlEntities
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.MetaSystemID
import com.swordfish.lemuroid.lib.cheats.CheatSupport
import timber.log.Timber
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
import com.swordfish.lemuroid.lib.scraper.ScreenScraperClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

sealed interface DetailChipFilter {
    data class Genre(val genre: String) : DetailChipFilter
    data class Family(val family: String) : DetailChipFilter
    data class Year(val year: String) : DetailChipFilter
    data class Rating(val rating: Float, val formattedRating: String) : DetailChipFilter
    data object TopStaff : DetailChipFilter
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun GameDetailScreen(
    modifier: Modifier = Modifier,
    viewModel: GameDetailViewModel,
    onBack: () -> Unit,
    onPlayGame: (Game) -> Unit,
    onOpenCheats: (Game) -> Unit,
    onSystemClick: ((Game) -> Unit)? = null,
    onChipFilterSelected: ((Game, DetailChipFilter, Boolean) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsState()
    val achievementsState by viewModel.achievementsState.collectAsState()
    val gameSessions by viewModel.playSessions.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isHardcore by remember { mutableStateOf(RetroAchievementsPreferences(context).hardcore) }
    var hasPaused by remember { mutableStateOf(false) }
    var sessionsReferenceTimeMs by remember { mutableStateOf(System.currentTimeMillis()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> hasPaused = true
                Lifecycle.Event.ON_RESUME -> {
                    isHardcore = RetroAchievementsPreferences(context).hardcore
                    sessionsReferenceTimeMs = System.currentTimeMillis()
                    if (hasPaused) {
                        hasPaused = false
                        viewModel.refreshAchievements(showProgress = false)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    val gameWithDetails = state.gameWithDetails
    val game = gameWithDetails?.game
    var pendingChipFilter by remember { mutableStateOf<DetailChipFilter?>(null) }

    if (game == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    val details = gameWithDetails.details
    val manualState = state.manualState
    var previewLightbox by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    var synopsisExpanded by remember { mutableStateOf(false) }
    var failedUrls by remember(state.screenshotUrls) { mutableStateOf(setOf<String>()) }
    var showManualLanguagePicker by remember { mutableStateOf(false) }
    var showEditMetadataDialog by rememberSaveable { mutableStateOf(false) }
    var showGameSessionsDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(manualState.error) {
        if (manualState.error != null) {
            Toast.makeText(
                context,
                context.getString(R.string.game_details_manual_error),
                Toast.LENGTH_SHORT,
            ).show()
            viewModel.clearManualError()
        }
    }

    val isImmersive = LocalImmersiveUi.current
    val layoutConfig = LocalMainLayoutConfig.current
    val isLandscape = layoutConfig.isLandscape
    val screenWidthDp = LocalConfiguration.current.screenWidthDp

    // Hide any old Libretro thumbnail URLs cached in existing DB rows.
    val customCoverUrl = game.customCoverUri?.takeIf { it.isNotBlank() }
    val safeFrontCoverUrl = game.resolvedCoverFrontUrl()
    val safeDetailsBoxArt = details?.boxArtFrontUrl?.takeUnless {
        com.swordfish.lemuroid.lib.library.db.entity.Game.isLibretroThumbnailUrl(it)
    }
    val bannerUrl = details?.bannerUrl ?: customCoverUrl ?: safeDetailsBoxArt ?: safeFrontCoverUrl
    val frontCoverUrl = customCoverUrl ?: safeDetailsBoxArt ?: safeFrontCoverUrl
    val shownCoverUrl = frontCoverUrl.takeUnless { rememberShowsIcon(game) }
    val coverReloadKey = details?.lastScrapedAt ?: 0L
    val backCoverUrl = details?.boxArtBackUrl?.takeIf { it.isNotBlank() }
    val coverImages = listOfNotNull(frontCoverUrl?.takeIf { it.isNotBlank() }, backCoverUrl)
    val developer = (details?.publisher ?: game.developer)?.decodeHtmlEntities()
    val genresList = details?.genres
        ?.split(Regex("[,|/•]"))
        ?.map { it.decodeHtmlEntities().trim() }
        ?.filter { it.isNotBlank() }
        ?.distinctBy { it.lowercase(Locale.ROOT) }
        ?: emptyList()
    val familiesList = details?.families
        ?.split(Regex("[,|/•]"))
        ?.map { it.decodeHtmlEntities().trim() }
        ?.filter { it.isNotBlank() }
        ?.distinctBy { it.lowercase(Locale.ROOT) }
        ?: emptyList()

    val infoChips = buildList {
        add(
            HeaderTagChip(
                text = game.systemId.uppercase(Locale.ROOT),
                onClick = onSystemClick?.let { handler -> { handler(game) } },
            ),
        )
        details?.releaseDate?.take(4)?.takeIf { it.all(Char::isDigit) }?.let { year ->
            add(
                HeaderTagChip(
                    text = year,
                    onClick = onChipFilterSelected?.let {
                        { pendingChipFilter = DetailChipFilter.Year(year) }
                    },
                ),
            )
        }
        details?.rating?.takeIf { it > 0f }?.let { rating ->
            val count = details.ratingCount?.takeIf { it > 0 }
            val shortRating = String.format(Locale.US, "%.1f", rating)
            val ratingText = if (count != null) {
                String.format(Locale.US, "%.1f (%,d)", rating, count)
            } else {
                shortRating
            }
            add(
                HeaderTagChip(
                    text = ratingText,
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = stringResource(R.string.content_desc_rating),
                            tint = Color(0xFFFFB300),
                            modifier = Modifier.size(15.dp),
                        )
                    },
                    onClick = onChipFilterSelected?.let {
                        { pendingChipFilter = DetailChipFilter.Rating(rating, shortRating) }
                    },
                ),
            )
        }
        if (details?.isTopStaff == true) {
            val staffLabel = stringResource(R.string.game_details_best_by_staff)
            add(
                HeaderTagChip(
                    text = staffLabel,
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.WorkspacePremium,
                            contentDescription = staffLabel,
                            tint = Color(0xFFFFB300),
                            modifier = Modifier.size(15.dp),
                        )
                    },
                    onClick = onChipFilterSelected?.let {
                        { pendingChipFilter = DetailChipFilter.TopStaff }
                    },
                ),
            )
        }
    }
    val familyChips = familiesList.map { family ->
        HeaderTagChip(
            text = family,
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Bookmarks,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
            },
            onClick = onChipFilterSelected?.let {
                { pendingChipFilter = DetailChipFilter.Family(family) }
            },
        )
    }
    val genreChips = genresList.map { genre ->
        HeaderTagChip(
            text = genre,
            onClick = onChipFilterSelected?.let {
                { pendingChipFilter = DetailChipFilter.Genre(genre) }
            },
        )
    }
    val allChips = infoChips + familyChips + genreChips

    val showCheatsButton = CheatSupport.isSystemSupported(game.systemId)
    val showManualButton = manualState.manualsEnabled && manualState.availableManuals.isNotEmpty()
    val cheatsText = if (state.cheatCount > 0) {
        "${stringResource(R.string.game_menu_cheats)} (${state.cheatCount})"
    } else {
        stringResource(R.string.game_menu_cheats)
    }
    val onManualClick: () -> Unit = {
        val resolved = resolvePreferredManualEntry(
            entries = manualState.availableManuals,
            preferredLanguage = manualState.preferredLanguage,
        )
        if (resolved != null) {
            viewModel.openManual(resolved)
        } else if (manualState.availableManuals.size == 1) {
            viewModel.openManual(manualState.availableManuals.first())
        } else {
            showManualLanguagePicker = true
        }
    }

    val cheatsButton: @Composable (Modifier, PaddingValues) -> Unit = { btnModifier, contentPadding ->
        GameDetailOutlinedButton(
            onClick = { onOpenCheats(game) },
            modifier = btnModifier,
            contentPadding = contentPadding,
        ) {
            Icon(
                imageVector = Icons.Outlined.VideogameAsset,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = cheatsText,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    val manualButton: @Composable (Modifier, PaddingValues) -> Unit = { btnModifier, contentPadding ->
        GameDetailOutlinedButton(
            onClick = onManualClick,
            enabled = !manualState.isLoading,
            modifier = btnModifier,
            contentPadding = contentPadding,
        ) {
            if (manualState.isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.MenuBook,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (manualState.isLoading) {
                    stringResource(R.string.game_details_manual_loading)
                } else {
                    stringResource(R.string.game_details_manual)
                },
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    val validScreenshots = remember(state.screenshotUrls, failedUrls) {
        state.screenshotUrls.distinct().filterNot { it in failedUrls }
    }
    val videoUrl = details?.videoUrl
    val hasMedia = validScreenshots.isNotEmpty() || !videoUrl.isNullOrBlank()
    val autoplayVideoPreview =
        remember(context) {
            SharedPreferencesHelper.getSharedPreferences(context)
                .getBoolean(context.getString(R.string.pref_key_autoplay_video_preview), false)
        }
    val synopsis = details?.synopsis?.cleanDescriptionText()

    val openCoverLightbox: () -> Unit = {
        if (backCoverUrl != null) {
            viewModel.cacheBackBoxArtIfNeeded()
        }
        previewLightbox = coverImages to 0
    }

    val detailBodyContent: @Composable (Dp) -> Unit = { screenshotWidth ->
        if (hasMedia) {
            val mediaCount = validScreenshots.size + (if (!videoUrl.isNullOrBlank()) 1 else 0)
            val mediaTitle = if (!videoUrl.isNullOrBlank()) {
                stringResource(R.string.game_details_media_screenshots_video, mediaCount)
            } else {
                stringResource(R.string.game_details_media_screenshots, mediaCount)
            }

            Text(
                text = mediaTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            ) {
                if (!videoUrl.isNullOrBlank()) {
                    item(key = "game_video_preview") {
                        val thumbnailBackdrop = validScreenshots.firstOrNull()
                            ?: details?.bannerUrl
                            ?: safeDetailsBoxArt
                            ?: safeFrontCoverUrl
                        InlineGameplayVideoCard(
                            videoUrl = videoUrl,
                            thumbnailUrl = thumbnailBackdrop,
                            cardWidth = screenshotWidth,
                            autoplay = autoplayVideoPreview,
                        )
                    }
                }

                items(validScreenshots.size, key = { index -> "${validScreenshots[index]}_$index" }) { index ->
                    val url = validScreenshots[index]
                    val shotShape = RoundedCornerShape(12.dp)
                    Card(
                        modifier = Modifier
                            .width(screenshotWidth)
                            .aspectRatio(16f / 9f)
                            .lemuroidFocusPopOut(
                                focusedScale = 1.05f,
                                focusedElevation = 8.dp,
                                borderWidth = 2.dp,
                                shape = shotShape,
                                useHasFocus = false,
                            )
                            .clickable { previewLightbox = validScreenshots to index },
                        shape = shotShape,
                        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(url)
                                .crossfade(true)
                                .build(),
                            contentDescription = stringResource(R.string.content_desc_screenshot),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            onError = {
                                failedUrls = failedUrls + url
                            },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        } else if (state.isScraping) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.game_details_loading_media),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        if (!synopsis.isNullOrBlank()) {
            val hasExpandToggle = synopsis.length > 200
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 16.dp,
                            top = 14.dp,
                            end = 16.dp,
                            bottom = if (hasExpandToggle) 10.dp else 14.dp,
                        ),
                ) {
                    Text(
                        text = stringResource(R.string.game_details_about),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = synopsis,
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.3,
                        maxLines = if (synopsisExpanded) Int.MAX_VALUE else 5,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.animateContentSize(),
                    )
                    if (hasExpandToggle) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .align(Alignment.End)
                                .lemuroidFocusPopOut(
                                    focusedScale = 1.06f,
                                    focusedElevation = 0.dp,
                                    borderWidth = 1.5.dp,
                                    shape = RoundedCornerShape(8.dp),
                                    useHasFocus = false,
                                )
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { synopsisExpanded = !synopsisExpanded }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = if (synopsisExpanded) {
                                    stringResource(R.string.game_details_read_less)
                                } else {
                                    stringResource(R.string.game_details_read_more)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        if (!hasMedia && synopsis.isNullOrBlank() && !state.isScraping) {
            GameDetailOutlinedButton(
                onClick = { showEditMetadataDialog = true },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.game_details_edit_button),
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        GameDetailAchievementsSection(
            achievementsState = achievementsState,
            isHardcore = isHardcore,
            onRefresh = { viewModel.refreshAchievements() },
        )
        if (achievementsState !is AchievementsUiState.Disabled) {
            Spacer(modifier = Modifier.height(16.dp))
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.game_details_file_info),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(8.dp))

                val displayFileName = state.actualFileName ?: game.fileName
                DetailInfoRow(
                    label = stringResource(R.string.game_details_filename),
                    value = displayFileName,
                )
                val fullSystemName = stringResource(GameSystem.findById(game.systemId).titleResId)
                val shortSystemId = game.systemId.uppercase(Locale.ROOT)
                val displaySystemName = if (fullSystemName.equals(shortSystemId, ignoreCase = true)) {
                    fullSystemName
                } else {
                    "$fullSystemName ($shortSystemId)"
                }
                DetailInfoRow(
                    label = stringResource(R.string.game_details_system),
                    value = displaySystemName,
                )
                state.fileSizeFormatted?.takeIf { it.isNotBlank() }?.let { size ->
                    DetailInfoRow(
                        label = stringResource(R.string.game_details_rom_size),
                        value = size,
                    )
                }
                state.crc32?.takeIf { it.isNotBlank() }?.let { crc32 ->
                    DetailInfoRow(
                        label = stringResource(R.string.game_details_crc32),
                        value = crc32,
                    )
                }
                val raGameId = when (val currentAchState = achievementsState) {
                    is AchievementsUiState.Success -> currentAchState.data.gameId
                    is AchievementsUiState.UnsupportedVersion -> currentAchState.gameId
                    is AchievementsUiState.NoAchievements -> currentAchState.gameId
                    is AchievementsUiState.ServerNotice -> currentAchState.gameId
                    else -> null
                }
                if (raGameId != null && raGameId > 0) {
                    DetailInfoRow(
                        label = stringResource(R.string.game_details_ra_game_id),
                        value = raGameId.toString(),
                    )
                }
                val lastPlayedAt = game.lastPlayedAt
                val lastPlayedText = if (lastPlayedAt != null && lastPlayedAt > 0L) {
                    java.text.DateFormat.getDateTimeInstance(
                        java.text.DateFormat.MEDIUM,
                        java.text.DateFormat.SHORT,
                    ).format(java.util.Date(lastPlayedAt))
                } else {
                    stringResource(R.string.game_details_last_played_never)
                }
                DetailInfoRow(
                    label = stringResource(R.string.game_details_last_played),
                    value = lastPlayedText,
                )
                if (game.totalPlayTimeMs > 0L || gameSessions.isNotEmpty()) {
                    val displayedPlayTimeMs = maxOf(game.totalPlayTimeMs, gameSessions.sumOf { it.durationMs })
                    val formattedTime = PlayTimeFormatter.format(displayedPlayTimeMs)
                    val playtimeValue =
                        if (gameSessions.isNotEmpty()) {
                            stringResource(
                                R.string.game_details_playtime_with_activity_format,
                                formattedTime,
                                pluralStringResource(
                                    R.plurals.home_play_activity_count,
                                    gameSessions.size,
                                    gameSessions.size,
                                ),
                            )
                        } else {
                            formattedTime
                        }
                    DetailInfoRow(
                        label = stringResource(R.string.game_details_playtime),
                        value = playtimeValue,
                        onClick = if (gameSessions.isNotEmpty()) { { showGameSessionsDialog = true } } else null,
                    )
                }
                val isCustomMarker = details?.scraperSource == "Custom"
                if (!details?.scraperSource.isNullOrBlank() && !isCustomMarker) {
                    DetailInfoRow(
                        label = stringResource(R.string.game_details_source),
                        value = details?.scraperSource.orEmpty(),
                    )
                }
                val lastScrapedAt = details?.lastScrapedAt
                if (!isCustomMarker && lastScrapedAt != null && lastScrapedAt > 0) {
                    DetailInfoRow(
                        label = stringResource(R.string.game_details_last_updated),
                        value = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(lastScrapedAt)),
                    )
                }
            }
        }
    }

    val playFocusRequester = remember { FocusRequester() }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .focusProperties { enter = { playFocusRequester } }
                .focusGroup(),
    ) {
        val scrollState = rememberScrollState()
        RegisterControllerScrollTarget(scrollState)

        if (isLandscape) {
            val leftPaneWidth = (screenWidthDp * 0.34f).coerceIn(220f, 300f).dp
            val leftPaneInsets =
                if (isImmersive) {
                    WindowInsets.displayCutout.only(WindowInsetsSides.Start)
                } else {
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical)
                }
            val rightHeaderInsets =
                if (isImmersive) {
                    WindowInsets.displayCutout.only(WindowInsetsSides.End)
                } else {
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End)
                }
            val rightBodyInsets =
                if (isImmersive) {
                    WindowInsets.displayCutout.only(WindowInsetsSides.End)
                } else {
                    WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Bottom)
                }

            Box(modifier = Modifier.fillMaxSize()) {
                val bgColor = MaterialTheme.colorScheme.background
                val primaryColor = MaterialTheme.colorScheme.primary
                val rightScrollFade = (scrollState.value / 260f).coerceIn(0f, 0.94f)

                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(255.dp)
                            .align(Alignment.TopCenter),
                ) {
                    if (!bannerUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(bannerUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                                bgColor,
                                            ),
                                        ),
                                    ),
                        )
                    }

                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.Black.copy(alpha = 0.28f),
                                        0.48f to bgColor.copy(alpha = 0.50f),
                                        0.84f to bgColor.copy(alpha = 0.92f),
                                        1.0f to bgColor,
                                    ),
                                ),
                    )

                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        0.0f to bgColor.copy(alpha = 0.62f),
                                        0.34f to bgColor.copy(alpha = 0.44f),
                                        0.48f to Color.Transparent,
                                    ),
                                ),
                    )
                }

                Row(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(leftPaneInsets)
                                .width(leftPaneWidth)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GameDetailTopIconButton(
                                onClick = onBack,
                                buttonSize = 38.dp,
                                containerAlpha = 0.48f,
                                subtleBorder = true,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.back),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GameDetailTopIconButton(
                                    onClick = { viewModel.toggleFavorite() },
                                    buttonSize = 38.dp,
                                    containerAlpha = 0.48f,
                                    subtleBorder = true,
                                ) {
                                    Icon(
                                        imageVector = if (game.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                        contentDescription = stringResource(R.string.content_desc_favorite),
                                        tint = if (game.isFavorite) Color.Red else Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }

                                GameDetailTopIconButton(
                                    onClick = { showEditMetadataDialog = true },
                                    buttonSize = 38.dp,
                                    containerAlpha = 0.48f,
                                    subtleBorder = true,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = stringResource(R.string.content_desc_edit_game_metadata),
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }

                                if (state.scrapingEnabled || state.isScraping) {
                                    GameDetailTopIconButton(
                                        onClick = {
                                            if (state.isScraping) {
                                                viewModel.cancelScrape()
                                            } else {
                                                viewModel.rescrape()
                                            }
                                        },
                                        buttonSize = 38.dp,
                                        containerAlpha = 0.48f,
                                        subtleBorder = true,
                                    ) {
                                        if (state.isScraping) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.size(20.dp),
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.fillMaxSize(),
                                                    color = Color.White,
                                                    strokeWidth = 2.dp,
                                                )
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = stringResource(R.string.content_desc_cancel_scraping),
                                                    tint = Color.White,
                                                    modifier = Modifier.size(11.dp),
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = Icons.Filled.Refresh,
                                                contentDescription = stringResource(R.string.content_desc_refresh_metadata),
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Box(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(
                                                primaryColor.copy(alpha = 0.16f),
                                                Color.Transparent,
                                            ),
                                        ),
                                    )
                                    .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            GameDetailCoverCard(
                                game = game,
                                frontCoverUrl = shownCoverUrl,
                                coverReloadKey = coverReloadKey,
                                clickable = coverImages.isNotEmpty(),
                                onClick = openCoverLightbox,
                                subtleBorder = true,
                                fitToImageAspectRatio = true,
                                modifier =
                                    Modifier
                                        .fillMaxHeight()
                                        .widthIn(max = leftPaneWidth - 28.dp),
                            )
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PrimaryPlayButton(
                                gameId = game.id,
                                onClick = { onPlayGame(game) },
                                buttonHeight = 42.dp,
                                modifier = Modifier.fillMaxWidth().focusRequester(playFocusRequester),
                            )
                            if (showCheatsButton && showManualButton) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    cheatsButton(
                                        Modifier
                                            .weight(1f)
                                            .height(38.dp),
                                        PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    )
                                    manualButton(
                                        Modifier
                                            .weight(1f)
                                            .height(38.dp),
                                        PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    )
                                }
                            } else if (showCheatsButton) {
                                cheatsButton(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(38.dp),
                                    PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                )
                            } else if (showManualButton) {
                                manualButton(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(38.dp),
                                    PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                )
                            }
                        }
                    }

                    Box(
                        modifier =
                            Modifier
                                .fillMaxHeight()
                                .width(1.dp)
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.Transparent,
                                        0.16f to MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                                        0.84f to MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                                        1.0f to Color.Transparent,
                                    ),
                                ),
                    )

                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(bgColor.copy(alpha = rightScrollFade)),
                    ) {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(scrollState),
                        ) {
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .windowInsetsPadding(rightHeaderInsets)
                                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = game.displayName().decodeHtmlEntities(),
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (!developer.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = developer,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (!details?.logoUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(LocalContext.current)
                                                .data(details.logoUrl)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = game.title,
                                            modifier = Modifier.height(42.dp).widthIn(max = 120.dp),
                                            contentScale = ContentScale.Fit,
                                        )
                                    }
                                }

                                if (allChips.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    HeaderTagScrollRow(chips = allChips)
                                }
                            }

                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .windowInsetsPadding(rightBodyInsets)
                                        .padding(top = 4.dp, bottom = 20.dp),
                            ) {
                                detailBodyContent(210.dp)
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .then(if (isImmersive) Modifier else Modifier.navigationBarsPadding())
                    .padding(bottom = 28.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                ) {
                    if (!bannerUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(bannerUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primaryContainer,
                                            MaterialTheme.colorScheme.surface,
                                        ),
                                    ),
                                ),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.55f),
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.background,
                                    ),
                                ),
                            ),
                    )

                    if (!details?.logoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(details.logoUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = game.title,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 16.dp)
                                .height(60.dp),
                            contentScale = ContentScale.Fit,
                        )
                    }
                }

                SubcomposeLayout(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) { constraints ->
                    val gapPx = 14.dp.roundToPx()
                    val textTagGapPx = 6.dp.roundToPx()
                    val topOffsetPx = 2.dp.roundToPx()

                    val coverPlaceable = subcompose("cover") {
                        GameDetailCoverCard(
                            game = game,
                            frontCoverUrl = shownCoverUrl,
                            coverReloadKey = coverReloadKey,
                            clickable = coverImages.isNotEmpty(),
                            onClick = openCoverLightbox,
                            modifier = Modifier
                                .width(110.dp)
                                .aspectRatio(0.72f),
                        )
                    }.first().measure(constraints.copy(minWidth = 0, minHeight = 0))

                    val rightWidth = (constraints.maxWidth - coverPlaceable.width - gapPx).coerceAtLeast(1)
                    val rightConstraints = Constraints(maxWidth = rightWidth, maxHeight = Constraints.Infinity)

                    val headerTextPlaceable = subcompose("header_text") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = game.displayName().decodeHtmlEntities(),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!developer.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = developer,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }.first().measure(rightConstraints)

                    val hGapPx = 8.dp.roundToPx()
                    val vGapPx = 6.dp.roundToPx()
                    val coverBottomSlackPx = 8.dp.roundToPx()
                    val availableTagHeight = (coverPlaceable.height - topOffsetPx - headerTextPlaceable.height - textTagGapPx)
                        .coerceAtLeast(0)
                    val maxTagHeight = availableTagHeight + coverBottomSlackPx

                    val tagsPlaceable = if (allChips.isEmpty()) {
                        null
                    } else {
                        val chipSizes = allChips.mapIndexed { idx, chip ->
                            val placeable = subcompose("measure_chip_$idx") {
                                GameDetailTag(
                                    text = chip.text,
                                    icon = chip.icon,
                                    onClick = chip.onClick,
                                )
                            }.first().measure(Constraints())
                            placeable.width to placeable.height
                        }

                        val packedRows = mutableListOf<List<Int>>()
                        val rowHeights = mutableListOf<Int>()
                        var currentRow = mutableListOf<Int>()
                        var currentWidth = 0
                        var currentHeight = 0

                        for (i in allChips.indices) {
                            val (w, h) = chipSizes[i]
                            val neededWidth = if (currentRow.isEmpty()) w else currentWidth + hGapPx + w
                            if (currentRow.isNotEmpty() && neededWidth > rightWidth) {
                                packedRows.add(currentRow)
                                rowHeights.add(currentHeight)
                                currentRow = mutableListOf(i)
                                currentWidth = w
                                currentHeight = h
                            } else {
                                currentRow.add(i)
                                currentWidth = neededWidth
                                currentHeight = maxOf(currentHeight, h)
                            }
                        }
                        if (currentRow.isNotEmpty()) {
                            packedRows.add(currentRow)
                            rowHeights.add(currentHeight)
                        }

                        var fittingRowCount = 0
                        var usedHeight = 0
                        for (r in packedRows.indices) {
                            val nextHeight = if (fittingRowCount == 0) rowHeights[r] else usedHeight + vGapPx + rowHeights[r]
                            if (fittingRowCount == 0 || nextHeight <= maxTagHeight) {
                                usedHeight = nextHeight
                                fittingRowCount++
                            } else {
                                break
                            }
                        }

                        val allFit = fittingRowCount >= packedRows.size
                        val arrangedRows: List<Pair<List<HeaderTagChip>, Boolean>> = if (allFit) {
                            packedRows.map { indices -> indices.map { allChips[it] } to false }
                        } else {
                            val overflowStartRow = (fittingRowCount - 1).coerceAtLeast(0)
                            val keptRows = packedRows.take(overflowStartRow)
                                .map { indices -> indices.map { allChips[it] } to false }
                            val remainingChips = packedRows.drop(overflowStartRow)
                                .flatten()
                                .map { allChips[it] }
                            keptRows + listOf(remainingChips to true)
                        }

                        subcompose("tags_arranged") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                arrangedRows.forEach { (rowChips, scrollable) ->
                                    if (scrollable) {
                                        HeaderTagScrollRow(chips = rowChips)
                                    } else if (rowChips.size == 1) {
                                        HeaderTagFlowRow(chips = rowChips)
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            rowChips.forEach { chip ->
                                                GameDetailTag(
                                                    text = chip.text,
                                                    icon = chip.icon,
                                                    onClick = chip.onClick,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }.first().measure(rightConstraints)
                    }

                    val tagsHeight = tagsPlaceable?.height ?: 0
                    val tagsGap = if (tagsPlaceable != null) textTagGapPx else 0
                    val rightTotalHeight = topOffsetPx + headerTextPlaceable.height + tagsGap + tagsHeight
                    val layoutHeight = maxOf(coverPlaceable.height, rightTotalHeight)
                    val rightX = coverPlaceable.width + gapPx

                    layout(constraints.maxWidth, layoutHeight) {
                        coverPlaceable.placeRelative(0, 0)
                        headerTextPlaceable.placeRelative(rightX, topOffsetPx)
                        tagsPlaceable?.placeRelative(rightX, topOffsetPx + headerTextPlaceable.height + tagsGap)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (showCheatsButton && showManualButton) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PrimaryPlayButton(
                            gameId = game.id,
                            onClick = { onPlayGame(game) },
                            modifier = Modifier.fillMaxWidth().focusRequester(playFocusRequester),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            cheatsButton(
                                Modifier
                                    .weight(1f)
                                    .height(46.dp),
                                ButtonDefaults.ContentPadding,
                            )
                            manualButton(
                                Modifier
                                    .weight(1f)
                                    .height(46.dp),
                                ButtonDefaults.ContentPadding,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PrimaryPlayButton(
                            gameId = game.id,
                            onClick = { onPlayGame(game) },
                            modifier = Modifier.weight(1f).focusRequester(playFocusRequester),
                        )
                        if (showCheatsButton) {
                            cheatsButton(Modifier.height(48.dp), ButtonDefaults.ContentPadding)
                        } else if (showManualButton) {
                            manualButton(Modifier.height(48.dp), ButtonDefaults.ContentPadding)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                detailBodyContent(240.dp)
            }

            val showTopRightActions by remember(scrollState) {
                derivedStateOf { scrollState.value <= 24 }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isImmersive) {
                            Modifier.padding(top = 4.dp)
                        } else {
                            Modifier.statusBarsPadding()
                        },
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GameDetailTopIconButton(onClick = onBack, downFocusRequester = playFocusRequester) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = Color.White,
                    )
                }

                AnimatedVisibility(
                    visible = showTopRightActions,
                    enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.92f, animationSpec = tween(150)),
                    exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.92f, animationSpec = tween(150)),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GameDetailTopIconButton(
                            onClick = { viewModel.toggleFavorite() },
                            enabled = showTopRightActions,
                            downFocusRequester = playFocusRequester,
                        ) {
                            Icon(
                                imageVector = if (game.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = stringResource(R.string.content_desc_favorite),
                                tint = if (game.isFavorite) Color.Red else Color.White,
                            )
                        }

                        GameDetailTopIconButton(
                            onClick = { showEditMetadataDialog = true },
                            enabled = showTopRightActions,
                            downFocusRequester = playFocusRequester,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.content_desc_edit_game_metadata),
                                tint = Color.White,
                            )
                        }

                        if (state.scrapingEnabled || state.isScraping) {
                            GameDetailTopIconButton(
                                enabled = showTopRightActions,
                                downFocusRequester = playFocusRequester,
                                onClick = {
                                    if (state.isScraping) {
                                        viewModel.cancelScrape()
                                    } else {
                                        viewModel.rescrape()
                                    }
                                },
                            ) {
                                if (state.isScraping) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(24.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.fillMaxSize(),
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.content_desc_cancel_scraping),
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = stringResource(R.string.content_desc_refresh_metadata),
                                        tint = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!isImmersive) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .windowInsetsBottomHeight(WindowInsets.navigationBars)
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f)),
                )
            }
        }

        val activePendingFilter = pendingChipFilter
        if (activePendingFilter != null && onChipFilterSelected != null) {
            val filterLabel = when (activePendingFilter) {
                is DetailChipFilter.Genre -> activePendingFilter.genre
                is DetailChipFilter.Family -> activePendingFilter.family
                is DetailChipFilter.Year -> activePendingFilter.year
                is DetailChipFilter.Rating -> "★ ${activePendingFilter.formattedRating}"
                is DetailChipFilter.TopStaff -> stringResource(R.string.game_details_best_by_staff)
            }
            val metaSystem = remember(game.systemId) {
                MetaSystemID.values().firstOrNull { m ->
                    m.systemIDs.any { it.dbname == game.systemId }
                }
            }
            val systemTitle = metaSystem?.let { stringResource(it.titleResId) }
                ?: game.systemId.uppercase(Locale.ROOT)

            LemuroidAlertDialog(
                onDismissRequest = { pendingChipFilter = null },
                title = {
                    Text(text = stringResource(R.string.game_details_chip_filter_title, filterLabel))
                },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = stringResource(R.string.game_details_chip_filter_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = {
                                pendingChipFilter = null
                                onChipFilterSelected(game, activePendingFilter, true)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(text = stringResource(R.string.game_details_chip_scope_all))
                        }
                        OutlinedButton(
                            onClick = {
                                pendingChipFilter = null
                                onChipFilterSelected(game, activePendingFilter, false)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(text = stringResource(R.string.game_details_chip_scope_system, systemTitle))
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingChipFilter = null }) {
                        Text(text = stringResource(R.string.cancel))
                    }
                },
            )
        }

        previewLightbox?.let { (images, initialIndex) ->
            if (images.isNotEmpty()) {
                BackHandler {
                    previewLightbox = null
                }

                val safeInitial = initialIndex.coerceIn(0, images.lastIndex)
                val pagerState = rememberPagerState(
                    initialPage = safeInitial,
                    pageCount = { images.size },
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(images[page])
                                .crossfade(true)
                                .build(),
                            contentDescription = stringResource(R.string.content_desc_screenshot_counter, page + 1, images.size),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp, vertical = 16.dp),
                            contentScale = ContentScale.Fit,
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .then(
                                if (isImmersive) {
                                    Modifier.windowInsetsPadding(
                                        WindowInsets.displayCutout.only(
                                            WindowInsetsSides.Horizontal + WindowInsetsSides.Top,
                                        ),
                                    )
                                } else {
                                    Modifier.statusBarsPadding()
                                },
                            )
                            .padding(16.dp),
                    ) {
                        IconButton(onClick = { previewLightbox = null }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.close),
                                tint = Color.White,
                            )
                        }
                    }

                    if (images.size > 1) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .then(if (isImmersive) Modifier else Modifier.navigationBarsPadding())
                                .padding(bottom = 24.dp),
                        ) {
                            Text(
                                text = "${pagerState.currentPage + 1} / ${images.size}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        if (showManualLanguagePicker && manualState.availableManuals.isNotEmpty()) {
            ManualLanguagePickerDialog(
                entries = manualState.availableManuals,
                onSelect = { entry ->
                    showManualLanguagePicker = false
                    viewModel.openManual(entry)
                },
                onDismiss = { showManualLanguagePicker = false },
            )
        }

        if (showEditMetadataDialog) {
            EditGameMetadataDialog(
                game = game,
                details = details,
                initialScreenshots = validScreenshots,
                onSave = { edit -> viewModel.saveCustomMetadata(edit) },
                onReset = { viewModel.clearCustomMetadata() },
                onDismiss = { showEditMetadataDialog = false },
            )
        }

        manualState.activeManual?.let { (manualFile, activeEntry) ->
            ManualPdfViewerDialog(
                file = manualFile,
                currentEntry = activeEntry,
                availableManuals = manualState.availableManuals,
                onSwitchManual = { entry -> viewModel.openManual(entry) },
                onDismiss = { viewModel.closeManual() },
            )
        }

        if (showGameSessionsDialog) {
            GamePlayActivityDialog(
                game = game,
                sessions = gameSessions,
                referenceTimeMs = sessionsReferenceTimeMs,
                onDeleteSession = { viewModel.deletePlaySession(it) },
                onDismiss = { showGameSessionsDialog = false },
            )
        }

    }
}

@Composable
private fun InlineGameplayVideoCard(
    videoUrl: String,
    thumbnailUrl: String?,
    cardWidth: Dp = 240.dp,
    autoplay: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var isPlaying by remember(videoUrl, autoplay) { mutableStateOf(autoplay) }
    var isBuffering by remember(videoUrl, autoplay) { mutableStateOf(autoplay) }
    var hasError by remember(videoUrl) { mutableStateOf(false) }
    var isMuted by remember(videoUrl) { mutableStateOf(true) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, isPlaying) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> {
                        runCatching {
                            videoViewRef?.let { view ->
                                if (view.isPlaying) {
                                    view.pause()
                                }
                            }
                        }
                    }
                    Lifecycle.Event.ON_RESUME -> {
                        if (isPlaying && !hasError) {
                            runCatching {
                                val vol = if (isMuted) 0f else 1f
                                mediaPlayerRef?.setVolume(vol, vol)
                                videoViewRef?.start()
                            }
                        }
                    }
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            videoViewRef?.stopPlayback()
            videoViewRef = null
            mediaPlayerRef = null
        }
    }

    Card(
        modifier = modifier
            .width(cardWidth)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Black),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {

            if ((!isPlaying || isBuffering) && !thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(thumbnailUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = stringResource(R.string.settings_media_source_video),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }

            val isLocalVideo = videoUrl.startsWith("file://") || videoUrl.startsWith("/")
            var resolvedPlayUrl by remember(videoUrl) {
                mutableStateOf(if (isLocalVideo) videoUrl else null)
            }

            LaunchedEffect(isPlaying, videoUrl) {
                if (isPlaying && !isLocalVideo && resolvedPlayUrl == null) {
                    val resolved =
                        withContext(Dispatchers.IO) {
                            ScreenScraperClient.resolvePlayableVideoUrl(videoUrl, context)
                        }
                    if (resolved != null) {
                        resolvedPlayUrl = resolved
                    } else {
                        isBuffering = false
                        hasError = true
                    }
                }
            }

            val playUrl = resolvedPlayUrl
            if (isPlaying && !hasError && playUrl == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        color = Color.White,
                        strokeWidth = 3.dp,
                    )
                }
            } else if (isPlaying && !hasError && playUrl != null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            videoViewRef = this
                            if (playUrl.startsWith("file://")) {
                                val path = Uri.parse(playUrl).path ?: playUrl.removePrefix("file://")
                                setVideoPath(path)
                            } else if (playUrl.startsWith("/")) {
                                setVideoPath(playUrl)
                            } else {
                                val headers = mapOf("User-Agent" to "AlphaLemuroid")
                                setVideoURI(Uri.parse(playUrl), headers)
                            }
                            setOnPreparedListener { mp ->
                                mediaPlayerRef = mp
                                isBuffering = false
                                mp.isLooping = true
                                val vol = if (isMuted) 0f else 1f
                                mp.setVolume(vol, vol)
                                start()
                            }
                            setOnErrorListener { _, what, extra ->
                                Timber.tag("InlineVideo").e("VideoView error: what=$what extra=$extra")
                                isBuffering = false
                                hasError = true
                                true
                            }
                        }
                    },
                )

                if (isBuffering) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            color = Color.White,
                            strokeWidth = 3.dp,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp)
                        .align(Alignment.TopEnd),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
            
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier.size(32.dp),
                    ) {
                        IconButton(
                            onClick = {
                                isMuted = !isMuted
                                val vol = if (isMuted) 0f else 1f
                                mediaPlayerRef?.setVolume(vol, vol)
                            },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isMuted) stringResource(R.string.content_desc_unmute) else stringResource(R.string.game_menu_mute_audio),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier.size(32.dp),
                    ) {
                        IconButton(
                            onClick = {
                                videoViewRef?.stopPlayback()
                                isPlaying = false
                                isBuffering = false
                            },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.stop),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            } else {
            
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            hasError = false
                            isBuffering = true
                            isPlaying = true
                        },
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(48.dp)
                            .align(Alignment.Center),
                        shadowElevation = 8.dp,
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = stringResource(R.string.content_desc_play_video),
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.75f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp),
                    ) {
                        Text(
                            text = if (hasError) stringResource(R.string.game_details_video_retry) else stringResource(R.string.game_details_video_gameplay),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GamePlayActivityDialog(
    game: Game,
    sessions: List<PlaySession>,
    referenceTimeMs: Long,
    onDeleteSession: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<PlaySession?>(null) }
    val totalSessionDurationMs = remember(sessions) { sessions.sumOf { it.durationMs } }
    val avgDurationMs = if (sessions.isNotEmpty()) totalSessionDurationMs / sessions.size else 0L

    LemuroidAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(text = stringResource(R.string.home_play_activity))
                    Text(
                        text = game.displayName(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GameSessionStatChip(
                        value = PlayTimeFormatter.format(totalSessionDurationMs),
                        label = stringResource(R.string.home_play_activity_total_time),
                        modifier = Modifier.weight(1f),
                    )
                    GameSessionStatChip(
                        value = sessions.size.toString(),
                        label = stringResource(R.string.home_play_activity_metric_sessions),
                        modifier = Modifier.weight(1f),
                    )
                    GameSessionStatChip(
                        value =
                            if (avgDurationMs > 0L) {
                                PlayTimeFormatter.format(avgDurationMs)
                            } else {
                                stringResource(R.string.home_play_activity_empty_metric)
                            },
                        label = stringResource(R.string.home_play_activity_avg_session),
                        modifier = Modifier.weight(1f),
                    )
                }

                if (sessions.isEmpty()) {
                    Text(
                        text = stringResource(R.string.game_details_play_activity_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(sessions, key = { it.id }) { session ->
                            val dateLabel = formatPlayActivityDate(session.endedAt, referenceTimeMs, includeTime = true)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = dateLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                    ) {
                                        Text(
                                            text = PlayTimeFormatter.format(session.durationMs),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendingDelete = session },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .lemuroidFocusPopOut(
                                                focusedScale = 1.1f,
                                                focusedElevation = 0.dp,
                                                borderWidth = 1.5.dp,
                                                shape = CircleShape,
                                                useHasFocus = false,
                                            ),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = stringResource(R.string.home_play_activity_delete_action),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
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

    pendingDelete?.let { session ->
        DeletePlayActivityEntryDialog(
            session = PlayActivityEntry(
                id = session.id,
                game = game,
                displayTitle = game.displayName(),
                systemId = session.systemId,
                startedAt = session.startedAt,
                endedAt = session.endedAt,
                durationMs = session.durationMs,
            ),
            onConfirm = {
                onDeleteSession(session.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun GameSessionStatChip(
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
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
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
private fun DetailInfoRow(
    label: String,
    value: String,
    onClick: (() -> Unit)? = null,
) {
    val rowShape = RoundedCornerShape(8.dp)
    val rowModifier =
        if (onClick != null) {
            Modifier
                .fillMaxWidth()
                .clip(rowShape)
                .lemuroidFocusPopOut(
                    focusedScale = 1.02f,
                    focusedElevation = 0.dp,
                    borderWidth = 1.5.dp,
                    shape = rowShape,
                    useHasFocus = false,
                )
                .clickable(onClick = onClick)
                .padding(vertical = 6.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        }
    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(start = 16.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (onClick != null) {
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private data class HeaderTagChip(
    val text: String,
    val icon: (@Composable () -> Unit)? = null,
    val onClick: (() -> Unit)? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeaderTagFlowRow(chips: List<HeaderTagChip>) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        chips.forEach { chip ->
            GameDetailTag(text = chip.text, icon = chip.icon, onClick = chip.onClick)
        }
    }
}

@Composable
private fun HeaderTagScrollRow(chips: List<HeaderTagChip>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips.forEach { chip ->
            GameDetailTag(text = chip.text, icon = chip.icon, onClick = chip.onClick)
        }
    }
}

@Composable
private fun GameDetailTag(
    text: String,
    icon: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val tagShape = RoundedCornerShape(10.dp)
    Surface(
        shape = tagShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        modifier =
            if (onClick != null) {
                Modifier
                    .lemuroidFocusPopOut(
                        focusedScale = 1.06f,
                        focusedElevation = 4.dp,
                        borderWidth = 1.5.dp,
                        shape = tagShape,
                        useHasFocus = false,
                    )
                    .clickable(onClick = onClick)
            } else {
                Modifier
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                icon()
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GameDetailCoverCard(
    game: Game,
    frontCoverUrl: String?,
    coverReloadKey: Long,
    clickable: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtleBorder: Boolean = false,
    fitToImageAspectRatio: Boolean = false,
) {
    val launchTransition = LocalGameLaunchTransition.current
    androidx.compose.runtime.DisposableEffect(game.id, launchTransition) {
        onDispose {
            launchTransition?.clearDetailCoverBounds(game.id)
        }
    }
    var isTransparentBoxArt by remember(frontCoverUrl, coverReloadKey) { mutableStateOf(false) }
    var coverLoadFailed by remember(frontCoverUrl, coverReloadKey) { mutableStateOf(false) }
    var coverAspectRatio by remember(frontCoverUrl, coverReloadKey) { mutableStateOf(0.72f) }
    val coverShape = if (isTransparentBoxArt) RoundedCornerShape(0.dp) else RoundedCornerShape(12.dp)
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier =
                Modifier
                    .then(
                        if (fitToImageAspectRatio) {
                            Modifier.aspectRatio(coverAspectRatio, matchHeightConstraintsFirst = true)
                        } else {
                            Modifier.fillMaxSize()
                        },
                    )
                    .then(
                        if (clickable) {
                            Modifier.lemuroidFocusPopOut(
                                focusedScale = 1.03f,
                                focusedElevation = 12.dp,
                                borderWidth = 2.dp,
                                shape = coverShape,
                                useHasFocus = false,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .onGloballyPositioned { coords ->
                        launchTransition?.updateDetailCoverBounds(game.id, coords.boundsInRoot(), 12.dp)
                    }
                    .clickable(enabled = clickable, onClick = onClick),
            shape = coverShape,
            border =
                if (subtleBorder && !isTransparentBoxArt) {
                    BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                } else {
                    null
                },
            colors = if (isTransparentBoxArt) {
                CardDefaults.cardColors(containerColor = Color.Transparent)
            } else {
                CardDefaults.cardColors()
            },
            elevation = CardDefaults.cardElevation(
                defaultElevation = if (isTransparentBoxArt) 0.dp else 10.dp,
            ),
        ) {
            if (!frontCoverUrl.isNullOrBlank() && !coverLoadFailed) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(frontCoverUrl)
                        .memoryCacheKey("$frontCoverUrl#$coverReloadKey")
                        .allowHardware(false)
                        .crossfade(true)
                        .build(),
                    contentDescription = stringResource(R.string.content_desc_boxart_front),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = if (isTransparentBoxArt) ContentScale.Fit else ContentScale.Crop,
                    onSuccess = { success ->
                        isTransparentBoxArt = hasTransparentCorners(success.result.drawable)
                        val imageWidth = success.result.drawable.intrinsicWidth
                        val imageHeight = success.result.drawable.intrinsicHeight
                        if (fitToImageAspectRatio && imageWidth > 0 && imageHeight > 0) {
                            coverAspectRatio = imageWidth.toFloat() / imageHeight
                        }
                    },
                    onError = {
                        coverLoadFailed = true
                    },
                )
            } else {
                LemuroidGameImage(
                    modifier = Modifier.fillMaxSize(),
                    game = game,
                    aspectRatio = null,
                )
            }
        }
    }
}

@Composable
private fun GameDetailTopIconButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    buttonSize: Dp? = null,
    containerAlpha: Float = 0.55f,
    subtleBorder: Boolean = false,
    downFocusRequester: FocusRequester = FocusRequester.Default,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = containerAlpha),
        border = if (subtleBorder) BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)) else null,
        modifier =
            Modifier.lemuroidFocusPopOut(
                focusedScale = 1.12f,
                focusedElevation = 6.dp,
                borderWidth = 2.dp,
                borderColor = Color.White,
                shape = CircleShape,
                useHasFocus = true,
            ),
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier =
                Modifier
                    .focusProperties { down = downFocusRequester }
                    .then(if (buttonSize != null) Modifier.size(buttonSize) else Modifier),
            content = content,
        )
    }
}

@Composable
private fun GameDetailOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val inputModeManager = LocalInputModeManager.current
    var isFocused by remember { mutableStateOf(false) }
    val isActiveFocus = isFocused && inputModeManager.inputMode != InputMode.Touch
    val buttonShape = RoundedCornerShape(12.dp)
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = buttonShape,
        border =
            BorderStroke(
                width = if (isActiveFocus) 2.2.dp else 1.dp,
                color = if (isActiveFocus) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            ),
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor = if (isActiveFocus) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
            ),
        contentPadding = contentPadding,
        modifier =
            modifier
                .onFocusChanged { isFocused = it.isFocused }
                .lemuroidFocusPopOut(
                    focusedScale = 1.04f,
                    focusedElevation = 6.dp,
                    borderWidth = 0.dp,
                    shape = buttonShape,
                    useHasFocus = false,
                ),
        content = content,
    )
}

@Composable
private fun PrimaryPlayButton(
    gameId: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonHeight: Dp = 48.dp,
) {
    val launchTransition = LocalGameLaunchTransition.current
    val interactionSource = remember { MutableInteractionSource() }
    val inputModeManager = LocalInputModeManager.current
    var isFocused by remember { mutableStateOf(false) }
    val isActiveFocus = isFocused && inputModeManager.inputMode != InputMode.Touch
    val buttonShape = RoundedCornerShape(12.dp)
    Button(
        onClick = {
            launchTransition?.promoteDetailCoverSource(gameId)
            onClick()
        },
        interactionSource = interactionSource,
        border = if (isActiveFocus) BorderStroke(2.5.dp, Color.White) else null,
        modifier = modifier
            .height(buttonHeight)
            .onFocusChanged { isFocused = it.isFocused }
            .lemuroidFocusPopOut(
                focusedScale = 1.04f,
                focusedElevation = 10.dp,
                borderWidth = 0.dp,
                shape = buttonShape,
                useHasFocus = false,
            )
            .lemuroidPressBounce(interactionSource, pressedScale = 0.96f),
        shape = buttonShape,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.game_details_play),
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun hasTransparentCorners(drawable: Drawable): Boolean {
    val bitmap = (drawable as? BitmapDrawable)?.bitmap ?: return false
    if (!bitmap.hasAlpha() || bitmap.width < 4 || bitmap.height < 4) return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
        return false
    }
    val w = bitmap.width
    val h = bitmap.height
    val transparentCount = listOf(
        0 to 0,
        w - 1 to 0,
        0 to h - 1,
        w - 1 to h - 1,
    ).count { (x, y) ->
        AndroidColor.alpha(bitmap.getPixel(x, y)) < 200
    }
    return transparentCount >= 2
}

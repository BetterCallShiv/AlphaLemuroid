package com.swordfish.lemuroid.app.mobile.feature.gamedetails

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.controller.AcquireControllerModalBlock
import com.swordfish.lemuroid.app.mobile.shared.controller.MenuButtonSwapEffect
import com.swordfish.lemuroid.app.mobile.shared.controller.trackControllerTextInputFocus
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.library.db.entity.GameDetails
import kotlinx.coroutines.launch
import java.util.Locale

private enum class SingleMediaSlot {
    BOX_ART,
    BANNER,
    BACK_COVER,
    LOGO,
}

private data class MediaSlotSpec(
    val slot: SingleMediaSlot,
    val labelRes: Int,
    val imageUri: String?,
    val aspectRatio: Float,
    val onClear: () -> Unit,
)

private fun isUsableImageUri(uriString: String?): Boolean {
    if (uriString.isNullOrBlank()) return false
    if (uriString.startsWith("file:", ignoreCase = true) || uriString.startsWith("/")) {
        val path =
            if (uriString.startsWith("/")) {
                uriString
            } else {
                runCatching { Uri.parse(uriString).path }.getOrNull()
            }
        return !path.isNullOrBlank() && java.io.File(path).let { it.exists() && it.length() > 0L }
    }
    return true
}

@Composable
fun EditGameMetadataDialog(
    game: Game,
    details: GameDetails?,
    initialScreenshots: List<String>,
    onSave: suspend (GameDetailViewModel.CustomMetadataEdit) -> Boolean,
    onReset: suspend () -> Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp || configuration.screenHeightDp < 520
    val isWideLayout = configuration.screenWidthDp >= 560

    val initialFrontCover =
        remember(game, details) {
            listOf(
                game.customCoverUri?.takeIf { it.isNotBlank() },
                details?.boxArtFrontUrl?.takeUnless { Game.isLibretroThumbnailUrl(it) }?.takeIf { it.isNotBlank() },
                game.resolvedCoverFrontUrl()?.takeIf { it.isNotBlank() },
            ).firstOrNull { isUsableImageUri(it) }
        }

    val initialRatingText =
        remember(details?.rating) {
            details?.rating?.takeIf { it > 0f }?.let { raw ->
                String.format(Locale.US, "%.2f", raw).trimEnd('0').trimEnd('.')
            }.orEmpty()
        }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var isSaving by remember { mutableStateOf(false) }

    var title by rememberSaveable(game.id) { mutableStateOf(game.customName ?: game.title) }
    var developer by rememberSaveable(game.id) { mutableStateOf(details?.publisher ?: game.developer.orEmpty()) }
    var releaseDate by rememberSaveable(game.id) { mutableStateOf(details?.releaseDate.orEmpty()) }
    var ratingText by rememberSaveable(game.id) { mutableStateOf(initialRatingText) }
    var genres by rememberSaveable(game.id) { mutableStateOf(details?.genres.orEmpty()) }
    var families by rememberSaveable(game.id) { mutableStateOf(details?.families.orEmpty()) }
    var synopsis by rememberSaveable(game.id) { mutableStateOf(details?.synopsis.orEmpty()) }

    var frontBoxArtUri by rememberSaveable(game.id) { mutableStateOf(initialFrontCover) }
    var bannerUri by rememberSaveable(game.id) { mutableStateOf(details?.bannerUrl?.takeIf { isUsableImageUri(it) }) }
    var backBoxArtUri by rememberSaveable(game.id) { mutableStateOf(details?.boxArtBackUrl?.takeIf { isUsableImageUri(it) }) }
    var logoUri by rememberSaveable(game.id) { mutableStateOf(details?.logoUrl?.takeIf { isUsableImageUri(it) }) }
    var screenshotUris by rememberSaveable(game.id) { mutableStateOf(initialScreenshots.filter { isUsableImageUri(it) }) }

    val parsedRatingForValidation = ratingText.trim().replace(',', '.').toFloatOrNull()
    val isRatingInvalid =
        ratingText.isNotBlank() &&
            (parsedRatingForValidation == null || parsedRatingForValidation.isNaN() || parsedRatingForValidation !in 0f..5f)

    var pendingSlot by rememberSaveable { mutableStateOf<SingleMediaSlot?>(null) }

    val singleImagePicker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent(),
        ) { uri: Uri? ->
            val slot = pendingSlot
            pendingSlot = null
            if (uri != null && slot != null) {
                val uriStr = uri.toString()
                when (slot) {
                    SingleMediaSlot.BOX_ART -> frontBoxArtUri = uriStr
                    SingleMediaSlot.BANNER -> bannerUri = uriStr
                    SingleMediaSlot.BACK_COVER -> backBoxArtUri = uriStr
                    SingleMediaSlot.LOGO -> logoUri = uriStr
                }
            }
        }

    val multiScreenshotPicker =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetMultipleContents(),
        ) { uris: List<Uri> ->
            if (uris.isNotEmpty()) {
                val picked = uris.map { it.toString() }
                screenshotUris = (screenshotUris + picked).distinct().take(12)
            }
        }

    val hasCustomEdits =
        !game.customName.isNullOrBlank() ||
            !game.customCoverUri.isNullOrBlank() ||
            details?.scraperSource == "Custom"

    AcquireControllerModalBlock(true)
    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        MenuButtonSwapEffect()
        Surface(
            shape = RoundedCornerShape(if (isLandscape) 20.dp else 24.dp),
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation,
            modifier =
                Modifier
                    .imePadding()
                    .widthIn(max = if (isWideLayout) 780.dp else 460.dp)
                    .fillMaxWidth(if (isLandscape) 0.94f else 0.92f)
                    .heightIn(max = (configuration.screenHeightDp * if (isLandscape) 0.90f else 0.84f).dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (isLandscape) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.edit_metadata_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        EditMetadataTabChips(
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                            chipModifier = Modifier.height(32.dp),
                        )
                    }
                } else {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.edit_metadata_title),
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        EditMetadataTabChips(
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                            chipModifier = Modifier.height(32.dp),
                        )
                    }
                }

                HorizontalDivider()

                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(
                                horizontal = if (isLandscape) 16.dp else 20.dp,
                                vertical = if (isLandscape) 10.dp else 14.dp,
                            ),
                    verticalArrangement = Arrangement.spacedBy(if (isLandscape) 8.dp else 10.dp),
                ) {
                    if (selectedTab == 0) {
                        ResponsivePair(
                            sideBySide = isWideLayout,
                            spacing = if (isWideLayout) 10.dp else 8.dp,
                            firstWeight = 1.25f,
                            first = { fieldMod ->
                                OutlinedTextField(
                                    value = title,
                                    onValueChange = { title = it },
                                    label = { Text(stringResource(R.string.edit_metadata_field_title)) },
                                    singleLine = true,
                                    enabled = !isSaving,
                                    modifier = fieldMod.trackControllerTextInputFocus(),
                                )
                            },
                            second = { fieldMod ->
                                OutlinedTextField(
                                    value = developer,
                                    onValueChange = { developer = it },
                                    label = { Text(stringResource(R.string.edit_metadata_field_developer)) },
                                    singleLine = true,
                                    enabled = !isSaving,
                                    modifier = fieldMod.trackControllerTextInputFocus(),
                                )
                            },
                        )
                        ResponsivePair(
                            sideBySide = true,
                            spacing = if (isWideLayout) 10.dp else 8.dp,
                            secondWeight = if (isWideLayout) 1f else 0.85f,
                            first = { fieldMod ->
                                OutlinedTextField(
                                    value = releaseDate,
                                    onValueChange = { releaseDate = it },
                                    label = { Text(stringResource(R.string.edit_metadata_field_release)) },
                                    singleLine = true,
                                    enabled = !isSaving,
                                    modifier = fieldMod.trackControllerTextInputFocus(),
                                )
                            },
                            second = { fieldMod ->
                                OutlinedTextField(
                                    value = ratingText,
                                    onValueChange = { input ->
                                        var seenSep = false
                                        val cleaned =
                                            buildString {
                                                for (ch in input) {
                                                    if (ch.isDigit()) {
                                                        append(ch)
                                                    } else if ((ch == '.' || ch == ',') && !seenSep) {
                                                        seenSep = true
                                                        append(ch)
                                                    }
                                                }
                                            }
                                        if (cleaned.length <= 5) {
                                            ratingText = cleaned
                                        }
                                    },
                                    label = { Text(stringResource(R.string.edit_metadata_field_rating)) },
                                    isError = isRatingInvalid,
                                    supportingText =
                                        if (isRatingInvalid) {
                                            { Text(stringResource(R.string.edit_metadata_rating_error)) }
                                        } else {
                                            null
                                        },
                                    singleLine = true,
                                    enabled = !isSaving,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = fieldMod.trackControllerTextInputFocus(),
                                )
                            },
                        )
                        ResponsivePair(
                            sideBySide = isWideLayout,
                            spacing = if (isWideLayout) 10.dp else 8.dp,
                            first = { fieldMod ->
                                OutlinedTextField(
                                    value = genres,
                                    onValueChange = { genres = it },
                                    label = { Text(stringResource(R.string.edit_metadata_field_genres)) },
                                    singleLine = true,
                                    enabled = !isSaving,
                                    modifier = fieldMod.trackControllerTextInputFocus(),
                                )
                            },
                            second = { fieldMod ->
                                OutlinedTextField(
                                    value = families,
                                    onValueChange = { families = it },
                                    label = { Text(stringResource(R.string.edit_metadata_field_families)) },
                                    singleLine = true,
                                    enabled = !isSaving,
                                    modifier = fieldMod.trackControllerTextInputFocus(),
                                )
                            },
                        )
                        OutlinedTextField(
                            value = synopsis,
                            onValueChange = { synopsis = it },
                            label = { Text(stringResource(R.string.edit_metadata_field_synopsis)) },
                            minLines = if (isLandscape) 2 else 3,
                            maxLines = if (isLandscape) 5 else 6,
                            enabled = !isSaving,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .trackControllerTextInputFocus(),
                        )
                    } else {
                        val mediaSlots =
                            listOf(
                                MediaSlotSpec(
                                    slot = SingleMediaSlot.BOX_ART,
                                    labelRes = R.string.edit_metadata_slot_boxart,
                                    imageUri = frontBoxArtUri,
                                    aspectRatio = 0.72f,
                                    onClear = { frontBoxArtUri = null },
                                ),
                                MediaSlotSpec(
                                    slot = SingleMediaSlot.BANNER,
                                    labelRes = R.string.edit_metadata_slot_banner,
                                    imageUri = bannerUri,
                                    aspectRatio = 16f / 9f,
                                    onClear = { bannerUri = null },
                                ),
                                MediaSlotSpec(
                                    slot = SingleMediaSlot.BACK_COVER,
                                    labelRes = R.string.edit_metadata_slot_back,
                                    imageUri = backBoxArtUri,
                                    aspectRatio = 0.72f,
                                    onClear = { backBoxArtUri = null },
                                ),
                                MediaSlotSpec(
                                    slot = SingleMediaSlot.LOGO,
                                    labelRes = R.string.edit_metadata_slot_logo,
                                    imageUri = logoUri,
                                    aspectRatio = 16f / 9f,
                                    onClear = { logoUri = null },
                                ),
                            )

                        if (isWideLayout) {
                            mediaSlots.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    pair.forEach { spec ->
                                        MediaSlotPickerRow(
                                            label = stringResource(spec.labelRes),
                                            imageUri = spec.imageUri,
                                            enabled = !isSaving,
                                            aspectRatio = spec.aspectRatio,
                                            compact = true,
                                            modifier = Modifier.weight(1f),
                                            onPick = {
                                                pendingSlot = spec.slot
                                                singleImagePicker.launch("image/*")
                                            },
                                            onClear = spec.onClear,
                                        )
                                    }
                                }
                            }
                        } else {
                            mediaSlots.forEach { spec ->
                                MediaSlotPickerRow(
                                    label = stringResource(spec.labelRes),
                                    imageUri = spec.imageUri,
                                    enabled = !isSaving,
                                    aspectRatio = spec.aspectRatio,
                                    onPick = {
                                        pendingSlot = spec.slot
                                        singleImagePicker.launch("image/*")
                                    },
                                    onClear = spec.onClear,
                                )
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.edit_metadata_screenshots_title, screenshotUris.size),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            OutlinedButton(
                                enabled = !isSaving && screenshotUris.size < 12,
                                onClick = { multiScreenshotPicker.launch("image/*") },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AddPhotoAlternate,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.edit_metadata_add_screenshots))
                            }
                        }

                        if (screenshotUris.isNotEmpty()) {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                itemsIndexed(
                                    items = screenshotUris,
                                    key = { _, uri -> uri },
                                ) { index, uriStr ->
                                    Box(
                                        modifier =
                                            Modifier
                                                .width(128.dp)
                                                .aspectRatio(16f / 9f)
                                                .clip(RoundedCornerShape(8.dp)),
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(uriStr)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.72f),
                                            modifier =
                                                Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(4.dp)
                                                    .size(22.dp)
                                                    .clickable(enabled = !isSaving) {
                                                        screenshotUris =
                                                            screenshotUris.filterIndexed { i, _ -> i != index }
                                                    },
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = stringResource(R.string.edit_metadata_remove_image),
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = if (isLandscape) 16.dp else 20.dp,
                                vertical = if (isLandscape) 8.dp else 12.dp,
                            ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasCustomEdits) {
                        TextButton(
                            enabled = !isSaving,
                            onClick = {
                                isSaving = true
                                coroutineScope.launch {
                                    val ok = runCatching { onReset() }.getOrDefault(false)
                                    isSaving = false
                                    if (ok) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.toast_custom_metadata_reset),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        onDismiss()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.toast_custom_metadata_error),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.edit_metadata_reset),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            enabled = !isSaving,
                            onClick = onDismiss,
                        ) {
                            Text(stringResource(R.string.cancel))
                        }
                        Button(
                            enabled = !isSaving && !isRatingInvalid,
                            onClick = {
                                isSaving = true
                                coroutineScope.launch {
                                    val ok =
                                        runCatching {
                                            onSave(
                                                GameDetailViewModel.CustomMetadataEdit(
                                                    title = title,
                                                    developer = developer,
                                                    releaseDate = releaseDate,
                                                    genres = genres,
                                                    families = families,
                                                    ratingText = ratingText,
                                                    preserveExistingRating = ratingText.trim() == initialRatingText,
                                                    synopsis = synopsis,
                                                    frontBoxArtUri = frontBoxArtUri,
                                                    bannerUri = bannerUri,
                                                    backBoxArtUri = backBoxArtUri,
                                                    logoUri = logoUri,
                                                    screenshotUris = screenshotUris,
                                                ),
                                            )
                                        }.getOrDefault(false)
                                    isSaving = false
                                    if (ok) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.toast_custom_metadata_saved),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        onDismiss()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.toast_custom_metadata_error),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(stringResource(R.string.game_menu_save))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditMetadataTabChips(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    chipModifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = selectedTab == 0,
            onClick = { onSelectTab(0) },
            modifier = chipModifier,
            label = {
                Text(
                    text = stringResource(R.string.edit_metadata_tab_info),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        )
        FilterChip(
            selected = selectedTab == 1,
            onClick = { onSelectTab(1) },
            modifier = chipModifier,
            label = {
                Text(
                    text = stringResource(R.string.edit_metadata_tab_media),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        )
    }
}

@Composable
private fun ResponsivePair(
    sideBySide: Boolean,
    spacing: androidx.compose.ui.unit.Dp,
    firstWeight: Float = 1f,
    secondWeight: Float = 1f,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
) {
    if (sideBySide) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            first(Modifier.weight(firstWeight))
            second(Modifier.weight(secondWeight))
        }
    } else {
        first(Modifier.fillMaxWidth())
        second(Modifier.fillMaxWidth())
    }
}

@Composable
private fun MediaSlotPickerRow(
    label: String,
    imageUri: String?,
    enabled: Boolean,
    aspectRatio: Float,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(if (compact) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .height(if (compact) 44.dp else 52.dp)
                        .aspectRatio(aspectRatio)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                var thumbError by remember(imageUri) { mutableStateOf(false) }
                if (!imageUri.isNullOrBlank() && !thumbError) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(imageUri)
                            .crossfade(true)
                            .build(),
                        contentDescription = label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        onError = { thumbError = true },
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                OutlinedButton(
                    enabled = enabled,
                    onClick = onPick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp),
                ) {
                    Text(
                        text =
                            stringResource(
                                if (imageUri.isNullOrBlank()) {
                                    R.string.edit_metadata_pick_image
                                } else {
                                    R.string.edit_metadata_replace_image
                                },
                            ),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                if (!imageUri.isNullOrBlank()) {
                    IconButton(
                        enabled = enabled,
                        onClick = onClear,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.edit_metadata_remove_image),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

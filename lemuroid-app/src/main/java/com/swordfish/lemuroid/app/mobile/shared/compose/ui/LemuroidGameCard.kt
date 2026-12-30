package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.controller.controllerSelectedGame
import com.swordfish.lemuroid.app.mobile.shared.controller.focusReturnItem
import com.swordfish.lemuroid.lib.library.db.entity.Game
import java.util.Locale

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun LemuroidGameCard(
    modifier: Modifier = Modifier,
    game: Game,
    rating: Float? = null,
    onClick: () -> Unit = { },
    onLongClick: () -> Unit = { },
    onFavoriteToggle: ((Boolean) -> Unit)? = null,
    onQuickPlayClick: (() -> Unit)? = null,
    showTitle: Boolean = true,
) {
    val validRating = rating?.takeIf { it > 0f }
    val cardShape = RoundedCornerShape(12.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val launchTransition = LocalGameLaunchTransition.current
    var coverBoundsInRoot by remember(game.id) { mutableStateOf<Rect?>(null) }

    ElevatedCard(
        modifier =
            modifier
                .focusReturnItem(game.id)
                .controllerSelectedGame(game)
                .lemuroidFocusPopOut(
                    focusedScale = 1.08f,
                    shape = cardShape,
                    useHasFocus = true,
                )
                .lemuroidPressBounce(interactionSource),
        shape = cardShape,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = {
                            launchTransition?.prepareSource(game.id, coverBoundsInRoot, 12.dp)
                            onClick()
                        },
                        onLongClick = {
                            launchTransition?.clearPreparedSource()
                            onLongClick()
                        },
                    ),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coverBoundsInRoot = it.boundsInRoot() },
            ) {
                LemuroidGameImage(game = game)

                if (validRating != null) {
                    val formatted = remember(validRating) {
                        String.format(Locale.US, "%.1f", validRating)
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.68f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = Color(0xFFFFC107),
                                modifier = Modifier.size(11.dp),
                            )
                            Text(
                                text = formatted,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = Color.White,
                            )
                        }
                    }
                }

                if (onFavoriteToggle != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.62f))
                            .focusProperties { canFocus = false }
                            .clickable { onFavoriteToggle(!game.isFavorite) }
                            .padding(5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (game.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = null,
                            tint = if (game.isFavorite) Color(0xFFFF5252) else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                } else if (game.isFavorite) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                if (onQuickPlayClick != null) {
                    GameQuickPlayBadge(
                        onClick = {
                            launchTransition?.prepareSource(game.id, coverBoundsInRoot, 12.dp)
                            onQuickPlayClick()
                        },
                    )
                }
            }
            if (showTitle) {
                LemuroidGameTexts(
                    game = game,
                    showDeveloper = false,
                    titleMaxLines = 1,
                    titleMinLines = 1,
                    subtitleTopSpacingDp = 4,
                    compact = true,
                )
            }
        }
    }
}

@Composable
fun BoxScope.GameQuickPlayBadge(
    onClick: () -> Unit,
    compact: Boolean = false,
) {
    val badgePadding = if (compact) 4.dp else 6.dp
    val badgeSize = if (compact) 24.dp else 32.dp
    val iconSize = if (compact) 16.dp else 20.dp
    Box(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(badgePadding)
            .size(badgeSize)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.62f))
            .focusProperties { canFocus = false }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = stringResource(id = R.string.game_details_play),
            tint = Color.White.copy(alpha = 0.90f),
            modifier = Modifier.size(iconSize),
        )
    }
}

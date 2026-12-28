package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.controller.controllerSelectedGame
import com.swordfish.lemuroid.app.mobile.shared.controller.focusReturnItem
import com.swordfish.lemuroid.lib.library.db.entity.Game

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LemuroidGameListRow(
    modifier: Modifier = Modifier,
    game: Game,
    rating: Float? = null,
    publisher: String? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onFavoriteToggle: (Boolean) -> Unit,
    onQuickPlayClick: (() -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val launchTransition = LocalGameLaunchTransition.current
    var coverBoundsInRoot by remember(game.id) { mutableStateOf<Rect?>(null) }

    Row(
        modifier =
            modifier
                .focusReturnItem(game.id)
                .controllerSelectedGame(game)
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .lemuroidFocusPopOut(
                    focusedScale = 1.015f,
                    focusedElevation = 0.dp,
                    shape = RoundedCornerShape(10.dp),
                    borderWidth = 1.5.dp,
                    useHasFocus = true,
                )
                .lemuroidPressBounce(interactionSource, pressedScale = 0.97f)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = {
                        launchTransition?.prepareSource(game.id, coverBoundsInRoot, 8.dp)
                        onClick()
                    },
                    onLongClick = {
                        launchTransition?.clearPreparedSource()
                        onLongClick()
                    },
                )
                .padding(
                    start = 10.dp,
                    top = 6.dp,
                    bottom = 6.dp,
                    end = 10.dp,
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LemuroidSmallGameImage(
            modifier =
                Modifier
                    .size(40.dp)
                    .onGloballyPositioned { coverBoundsInRoot = it.boundsInRoot() },
            game = game,
        )
        LemuroidGameTexts(
            modifier =
                Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            game = game,
            rating = rating,
            publisher = publisher,
        )
        if (onQuickPlayClick != null) {
            IconButton(
                onClick = {
                    launchTransition?.prepareSource(game.id, coverBoundsInRoot, 8.dp)
                    onQuickPlayClick()
                },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(id = R.string.game_details_play),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        FavoriteToggle(
            modifier = Modifier.size(40.dp),
            isToggled = game.isFavorite,
            onFavoriteToggle = onFavoriteToggle,
            iconSize = 20.dp,
        )
    }
}

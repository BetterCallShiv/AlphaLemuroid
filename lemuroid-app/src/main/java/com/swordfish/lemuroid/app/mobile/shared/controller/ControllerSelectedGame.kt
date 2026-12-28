package com.swordfish.lemuroid.app.mobile.shared.controller

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.lib.library.db.entity.Game

fun Modifier.controllerSelectedGame(game: Game?): Modifier =
    composed {
        val navigation = LocalControllerNavigationState.current ?: return@composed Modifier
        val currentGame by rememberUpdatedState(game)
        val owner = remember { Any() }
        DisposableEffect(navigation, owner) {
            onDispose { navigation.onGameFocusChanged(owner, false) { null } }
        }
        Modifier.onFocusChanged { navigation.onGameFocusChanged(owner, it.hasFocus) { currentGame } }
    }

@Composable
fun GameDetailsButtonIcon(size: Dp) {
    val keyName = LocalControllerNavigationState.current?.gameDetailsKeyName
    if (keyName == null || LocalInputModeManager.current.inputMode == InputMode.Touch) {
        Icon(
            imageVector = Icons.Filled.Info,
            contentDescription = null,
            modifier = Modifier.size(size),
        )
    } else {
        Box(
            modifier =
                Modifier
                    .defaultMinSize(minWidth = size, minHeight = size)
                    .border(1.5.dp, LocalContentColor.current, CircleShape)
                    .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = keyName,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 10.sp),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

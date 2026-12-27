package com.swordfish.lemuroid.app.shared.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidAlertDialog
import com.swordfish.lemuroid.app.shared.game.viewmodel.GameViewModelRetroGameView

@Composable
fun BaseGameScreen(
    viewModel: BaseGameScreenViewModel,
    gameScreen: @Composable (BaseGameScreenViewModel) -> Unit,
) {
    val gameState =
        viewModel.getGameState()
            .collectAsState(GameViewModelRetroGameView.GameState.Uninitialized)
            .value

    val isGameReady =
        gameState is GameViewModelRetroGameView.GameState.Loaded ||
            gameState is GameViewModelRetroGameView.GameState.Ready
    val isInitialLaunchLoading by viewModel.isInitialLaunchLoading.collectAsState()
    val showLaunchCoverOverlay = viewModel.showLaunchCover && isInitialLaunchLoading
    val loadingMessage =
        if (gameState is GameViewModelRetroGameView.GameState.Loading) {
            gameState.message
        } else {
            null
        }

    Box(modifier = Modifier.fillMaxSize()) {
        if (isGameReady) {
            gameScreen(viewModel)
        } else if (!viewModel.showLaunchCover) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier.wrapContentSize(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()

                    AnimatedVisibility(loadingMessage != null) {
                        Text(text = loadingMessage!!, color = MaterialTheme.colorScheme.onBackground)
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black))
        }

        AnimatedVisibility(
            visible = showLaunchCoverOverlay,
            enter = EnterTransition.None,
            exit =
                fadeOut(
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                ) +
                    scaleOut(
                        targetScale = 1.04f,
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    ),
        ) {
            GameLoadingCoverOverlay(
                game = viewModel.gameForLoading,
                initialAspectRatio = viewModel.initialCoverAspectRatio,
                statusMessage = loadingMessage,
                onCoverReady = viewModel::onLaunchCoverReady,
            )
        }
    }

    LeaveWarningDialog(viewModel)
    OtherCoreVersionDialog(viewModel)
    TextRequestDialog(viewModel)
}

@Composable
private fun TextRequestDialog(viewModel: BaseGameScreenViewModel) {
    val request = viewModel.retroGameView.textRequest.collectAsState().value ?: return
    key(request.id) {
        LaunchedEffect(Unit) {
            viewModel.clearAllPhysicalPressedKeys()
            viewModel.clearVirtualInputs()
        }
        JavaTextDialog(
            request = request,
            onClose = { viewModel.retroGameView.closeTextRequest(request.id, it) },
        )
    }
}

@Composable
private fun OtherCoreVersionDialog(viewModel: BaseGameScreenViewModel) {
    if (!viewModel.otherCoreVersionWarning.collectAsState().value) return
    LemuroidAlertDialog(
        onDismissRequest = { viewModel.dismissOtherCoreVersionWarning() },
        title = {
            Text(text = stringResource(R.string.ps2_state_other_core_version_title))
        },
        text = {
            Text(
                text = stringResource(viewModel.otherCoreVersionText),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            val confirmFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { confirmFocus.requestFocus() } }
            Button(
                modifier = Modifier.focusRequester(confirmFocus),
                onClick = { viewModel.dismissOtherCoreVersionWarning() },
            ) {
                Text(stringResource(R.string.ok))
            }
        },
    )
}

@Composable
private fun LeaveWarningDialog(viewModel: BaseGameScreenViewModel) {
    val leaveRequest = viewModel.leaveWarning.collectAsState().value ?: return
    var dontShowAgain by remember(leaveRequest) { mutableStateOf(false) }
    val isExit = leaveRequest is BaseGameScreenViewModel.LeaveRequest.Exit
    LemuroidAlertDialog(
        onDismissRequest = { viewModel.dismissLeaveWarning() },
        title = {
            Text(text = stringResource(if (isExit) R.string.vita_exit_title else R.string.vita_restart_title))
        },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.vita_exit_message),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .toggleable(
                            role = Role.Checkbox,
                            value = dontShowAgain,
                            onValueChange = { dontShowAgain = it },
                        )
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = dontShowAgain,
                        onCheckedChange = null,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.vita_exit_dont_show),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            val confirmFocus = remember { FocusRequester() }
            LaunchedEffect(leaveRequest) { runCatching { confirmFocus.requestFocus() } }
            Button(
                modifier = Modifier.focusRequester(confirmFocus),
                onClick = { viewModel.confirmLeave(dontShowAgain) },
            ) {
                Text(stringResource(if (isExit) R.string.vita_exit_action else R.string.game_menu_restart))
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.dismissLeaveWarning() }) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

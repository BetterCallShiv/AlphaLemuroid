package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.swordfish.lemuroid.R

@Composable
private fun rememberLargestKeyboardHeight(isCompactHeight: Boolean): Int {
    val currentHeight = WindowInsets.ime.getBottom(LocalDensity.current)
    val largestHeight = remember(isCompactHeight) { intArrayOf(0) }
    largestHeight[0] = maxOf(largestHeight[0], currentHeight)
    return largestHeight[0]
}

private val ABOVE_KEYBOARD = BiasAlignment(horizontalBias = 0f, verticalBias = 0.7f)

@Composable
fun LemuroidInputDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable (isCompactHeight: Boolean) -> Unit,
) {
    val isCompactHeight = LocalConfiguration.current.screenHeightDp < 500
    val confirmButton = @Composable {
        TextButton(onClick = onConfirm) {
            Text(text = stringResource(R.string.ok))
        }
    }
    val dismissButton = @Composable {
        TextButton(onClick = onDismiss) {
            Text(text = stringResource(R.string.cancel))
        }
    }
    LemuroidDialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        val keyboardHeight = rememberLargestKeyboardHeight(isCompactHeight)
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets(bottom = keyboardHeight)))
                    .padding(horizontal = 24.dp),
            contentAlignment = if (isCompactHeight) Alignment.Center else ABOVE_KEYBOARD,
        ) {
            LemuroidAlertDialogSurface(
                modifier = Modifier.widthIn(max = if (isCompactHeight) 600.dp else 420.dp),
                title = { Text(text = title) },
                text = {
                    Row(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            content(isCompactHeight)
                        }
                        if (isCompactHeight) {
                            dismissButton()
                            confirmButton()
                        }
                    }
                },
                confirmButton = confirmButton.takeUnless { isCompactHeight },
                dismissButton = dismissButton.takeUnless { isCompactHeight },
            )
        }
    }
}

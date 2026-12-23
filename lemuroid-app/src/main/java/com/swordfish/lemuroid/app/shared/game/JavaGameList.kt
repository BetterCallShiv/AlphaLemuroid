package com.swordfish.lemuroid.app.shared.game

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.lib.storage.scanner.JavaScanner

@Composable
fun JavaGameList(
    games: List<JavaScanner.Midlet>,
    lastNumber: Int,
    rememberChoice: Boolean,
    onRememberChoiceChange: (Boolean) -> Unit,
    onGameClick: (Int) -> Unit,
) {
    val rowMinHeight = if (LocalConfiguration.current.screenHeightDp < 500) 36.dp else 42.dp
    val focusRequester = remember { FocusRequester() }
    val focusedNumber = games.firstOrNull { it.number == lastNumber }?.number ?: games.first().number
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Column {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .selectableGroup(),
        ) {
            games.forEach { game ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = rowMinHeight)
                            .then(
                                if (game.number == focusedNumber) {
                                    Modifier.focusRequester(focusRequester)
                                } else {
                                    Modifier
                                },
                            )
                            .selectable(
                                role = Role.RadioButton,
                                selected = game.number == lastNumber,
                                onClick = { onGameClick(game.number) },
                            )
                            .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = game.number == lastNumber,
                        onClick = null,
                    )
                    Text(
                        text = game.name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 16.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.size(12.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .toggleable(
                        role = Role.Checkbox,
                        value = rememberChoice,
                        onValueChange = onRememberChoiceChange,
                    )
                    .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = rememberChoice,
                onCheckedChange = null,
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = stringResource(R.string.java_choose_game_remember),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

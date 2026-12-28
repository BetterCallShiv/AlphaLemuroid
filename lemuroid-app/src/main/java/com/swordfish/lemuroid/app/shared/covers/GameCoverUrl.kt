package com.swordfish.lemuroid.app.shared.covers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.withContext

val LocalPreferredIconSystems = staticCompositionLocalOf<Set<String>?> { null }

@Composable
fun preferredIconSystems(): Set<String> {
    val context = LocalContext.current
    return LocalPreferredIconSystems.current ?: remember(context) { GameIcons.getPreferredSystems(context) }
}

@Composable
fun rememberCoverUrl(game: Game): String? = game.displayCoverUrl().takeUnless { rememberShowsIcon(game) }

@Composable
fun rememberShowsIcon(game: Game): Boolean {
    if (!GameIcons.isPreferred(game, preferredIconSystems())) return false

    val context = LocalContext.current.applicationContext
    val dynamic = GameIcons.isDynamic(game)
    val refreshKey = if (dynamic) GameIcons.refreshVersion else 0
    var icon by remember(game.fileUri, game.fileName, refreshKey) { mutableStateOf(GameIcons.getCached(game)) }
    LaunchedEffect(game.fileUri, game.fileName, refreshKey) {
        if (icon == null) icon = withContext(GameIcons.dispatcher) { GameIcons.load(context, game) }
    }
    return if (dynamic) {
        icon?.bitmap != null
    } else {
        icon.let { it == null || it.bitmap != null }
    }
}

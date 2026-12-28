package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.swordfish.lemuroid.app.shared.covers.CoverUtils
import com.swordfish.lemuroid.app.shared.covers.rememberCoverUrl
import com.swordfish.lemuroid.lib.library.db.entity.Game

@Composable
fun LemuroidGameImage(
    modifier: Modifier = Modifier,
    game: Game,
    aspectRatio: Float? = 1.0f,
) {
    val context = LocalContext.current
    val coverUrl = rememberCoverUrl(game)
    val fallbackDrawable =
        remember(game) {
            CoverUtils.getFallbackDrawable(context, game)
        }
    val fallbackPainter = rememberDrawablePainter(drawable = fallbackDrawable)
    var loadedCoverDrawable by remember(coverUrl) { mutableStateOf<Drawable?>(null) }
    val coverBackdrop = rememberCoverBlurredBackdrop(coverUrl, loadedCoverDrawable, isFitted = false)

    Box(
        modifier =
            modifier.then(
                if (aspectRatio != null) {
                    Modifier.fillMaxWidth().aspectRatio(aspectRatio)
                } else {
                    Modifier
                },
            ),
    ) {
        CoverBlurredBackdrop(backdrop = coverBackdrop)
        AsyncImage(
            model =
                ImageRequest.Builder(context)
                    .data(coverUrl)
                    .build(),
            contentDescription = game.displayName(),
            modifier = Modifier.fillMaxSize(),
            fallback = fallbackPainter,
            error = fallbackPainter,
            contentScale = ContentScale.Crop,
            onSuccess = { loadedCoverDrawable = it.result.drawable },
        )
    }
}

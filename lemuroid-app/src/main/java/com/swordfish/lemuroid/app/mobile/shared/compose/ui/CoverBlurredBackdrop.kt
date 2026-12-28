package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.swordfish.lemuroid.app.shared.covers.CoverBlurUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun rememberCoverBlurredBackdrop(
    cacheKey: String?,
    drawable: Drawable?,
    isFitted: Boolean,
): Bitmap? {
    val cached = remember(cacheKey) { cacheKey?.let { CoverBlurUtils.getCachedCoverBackdrop(it) } }
    var resolved by remember(cacheKey) { mutableStateOf(cached) }
    LaunchedEffect(cacheKey, drawable, isFitted) {
        if (cacheKey == null || drawable == null) return@LaunchedEffect
        if (resolved != null && !resolved!!.isRecycled) return@LaunchedEffect
        if (!CoverBlurUtils.drawableMayNeedBackdrop(drawable, isFitted)) return@LaunchedEffect
        val loaded =
            withContext(Dispatchers.Default) {
                CoverBlurUtils.resolveCoverBackdrop(cacheKey, drawable, isFitted)
            }
        if (loaded != null) {
            resolved = loaded
        }
    }
    return resolved?.takeUnless { it.isRecycled }
}

@Composable
fun CoverBlurredBackdrop(
    backdrop: Bitmap?,
    modifier: Modifier = Modifier,
) {
    if (backdrop == null || backdrop.isRecycled) return
    val imageBitmap = remember(backdrop) { backdrop.asImageBitmap() }
    Box(modifier = modifier.fillMaxSize()) {
        Image(
            bitmap = imageBitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.Medium,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = CoverBlurUtils.BACKDROP_SCRIM_ALPHA / 255f)),
        )
    }
}

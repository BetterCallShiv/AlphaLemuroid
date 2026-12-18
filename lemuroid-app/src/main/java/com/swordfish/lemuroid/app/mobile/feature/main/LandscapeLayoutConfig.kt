package com.swordfish.lemuroid.app.mobile.feature.main

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.utils.settings.safeGetBoolean
import com.swordfish.lemuroid.app.utils.settings.safeGetString
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

data class MainLayoutConfig(
    val isLandscape: Boolean = false,
    val isCompactHeight: Boolean = false,
    val isFullscreen: Boolean = false,
    val avoidDisplayCutout: Boolean = true,
    val useTopBarNavigation: Boolean = false,
    val useCompactTopBar: Boolean = false,
    val compactCoverOnlyGrid: Boolean = false,
    val compactSpacing: Boolean = false,
    val originalCoverGrid: Boolean = false,
    val fixedGridColumns: Int? = null,
)

object GridColumnsHelper {
    const val AUTO = 0
    const val MIN_PORTRAIT = 2
    const val MAX_PORTRAIT_CAP = 6
    const val MIN_LANDSCAPE = 3
    const val MAX_LANDSCAPE_CAP = 8

    fun maxPortraitColumns(
        screenWidthDp: Int,
        screenHeightDp: Int,
    ): Int {
        val shortSideDp = minOf(screenWidthDp, screenHeightDp)
        val usableDp = (shortSideDp - 16).coerceAtLeast(240)
        return ((usableDp + 8) / 88).coerceIn(MIN_PORTRAIT, MAX_PORTRAIT_CAP)
    }

    fun maxLandscapeColumns(
        screenWidthDp: Int,
        screenHeightDp: Int,
    ): Int {
        val longSideDp = maxOf(screenWidthDp, screenHeightDp)
        val usableDp = (longSideDp - 56).coerceAtLeast(360)
        return ((usableDp + 8) / 124).coerceIn(MIN_LANDSCAPE, MAX_LANDSCAPE_CAP)
    }

    fun availablePortraitOptions(
        screenWidthDp: Int,
        screenHeightDp: Int,
    ): List<Int> = listOf(AUTO) + (MIN_PORTRAIT..maxPortraitColumns(screenWidthDp, screenHeightDp)).toList()

    fun availableLandscapeOptions(
        screenWidthDp: Int,
        screenHeightDp: Int,
    ): List<Int> = listOf(AUTO) + (MIN_LANDSCAPE..maxLandscapeColumns(screenWidthDp, screenHeightDp)).toList()

    fun parseRaw(raw: String?): Int = raw?.toIntOrNull()?.coerceAtLeast(AUTO) ?: AUTO

    fun resolveColumns(
        rawValue: Int,
        isLandscape: Boolean,
        screenWidthDp: Int,
        screenHeightDp: Int,
    ): Int? {
        if (rawValue <= AUTO) return null
        return if (isLandscape) {
            rawValue.coerceIn(MIN_LANDSCAPE, maxLandscapeColumns(screenWidthDp, screenHeightDp))
        } else {
            rawValue.coerceIn(MIN_PORTRAIT, maxPortraitColumns(screenWidthDp, screenHeightDp))
        }
    }
}

val LocalMainLayoutConfig = compositionLocalOf { MainLayoutConfig() }

object HandheldCompactMode {
    const val AUTO = "auto"
    const val ALWAYS = "always"
    const val OFF = "off"
}

object UiFullscreenMode {
    const val OFF = "off"
    const val LANDSCAPE = "landscape"
    const val PORTRAIT = "portrait"
    const val BOTH = "both"
    const val DEFAULT = LANDSCAPE

    fun isActive(
        mode: String,
        isLandscape: Boolean,
    ): Boolean =
        when (mode.lowercase()) {
            LANDSCAPE -> isLandscape
            PORTRAIT -> !isLandscape
            BOTH -> true
            else -> false
        }

    fun readMode(context: Context): String {
        val prefs = SharedPreferencesHelper.getSharedPreferences(context)
        val modeKey = context.getString(R.string.pref_key_ui_fullscreen_orientation)
        if (prefs.contains(modeKey)) {
            return prefs.safeGetString(modeKey, DEFAULT) ?: DEFAULT
        }
        val legacyKey = context.getString(R.string.pref_key_ui_fullscreen_mode)
        if (prefs.contains(legacyKey)) {
            return if (prefs.safeGetBoolean(legacyKey, true)) LANDSCAPE else OFF
        }
        return DEFAULT
    }

    fun isActiveForContext(
        context: Context,
        isLandscape: Boolean,
    ): Boolean = isActive(readMode(context), isLandscape)
}

@Composable
fun rememberMainLayoutConfig(
    handheldCompactMode: String,
    uiFullscreenMode: String = UiFullscreenMode.DEFAULT,
    avoidDisplayCutout: Boolean = true,
    originalCoverGrid: Boolean = false,
    gridColumnsPortrait: Int = GridColumnsHelper.AUTO,
    gridColumnsLandscape: Int = GridColumnsHelper.AUTO,
): MainLayoutConfig {
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp
    val screenHeightDp = configuration.screenHeightDp
    val isLandscape =
        configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
            screenWidthDp > screenHeightDp
    val isCompactHeight = screenHeightDp < 500
    val fixedGridColumns =
        GridColumnsHelper.resolveColumns(
            rawValue = if (isLandscape) gridColumnsLandscape else gridColumnsPortrait,
            isLandscape = isLandscape,
            screenWidthDp = screenWidthDp,
            screenHeightDp = screenHeightDp,
        )

    return remember(
        isLandscape,
        isCompactHeight,
        handheldCompactMode,
        uiFullscreenMode,
        avoidDisplayCutout,
        originalCoverGrid,
        fixedGridColumns,
    ) {
        computeMainLayoutConfig(
            isLandscape = isLandscape,
            isCompactHeight = isCompactHeight,
            handheldCompactMode = handheldCompactMode,
            uiFullscreenMode = uiFullscreenMode,
            avoidDisplayCutout = avoidDisplayCutout,
            originalCoverGrid = originalCoverGrid,
            fixedGridColumns = fixedGridColumns,
        )
    }
}

internal fun computeMainLayoutConfig(
    isLandscape: Boolean,
    isCompactHeight: Boolean,
    handheldCompactMode: String,
    uiFullscreenMode: String = UiFullscreenMode.DEFAULT,
    avoidDisplayCutout: Boolean = true,
    originalCoverGrid: Boolean = false,
    fixedGridColumns: Int? = null,
): MainLayoutConfig {
    val normalizedMode = handheldCompactMode.lowercase()
    val compactCoverOnlyGrid =
        when (normalizedMode) {
            HandheldCompactMode.ALWAYS -> true
            HandheldCompactMode.OFF -> false
            else -> isLandscape && isCompactHeight
        }
    return MainLayoutConfig(
        isLandscape = isLandscape,
        isCompactHeight = isCompactHeight,
        isFullscreen = UiFullscreenMode.isActive(uiFullscreenMode, isLandscape),
        avoidDisplayCutout = avoidDisplayCutout,
        useTopBarNavigation = isLandscape || isCompactHeight,
        useCompactTopBar = isLandscape || isCompactHeight,
        compactCoverOnlyGrid = compactCoverOnlyGrid,
        compactSpacing = isLandscape || isCompactHeight || compactCoverOnlyGrid,
        originalCoverGrid = originalCoverGrid,
        fixedGridColumns = fixedGridColumns,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAdaptiveScaffold(
    layoutConfig: MainLayoutConfig,
    currentRoute: MainRoute,
    topBarScrollBehavior: TopAppBarScrollBehavior?,
    topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    CompositionLocalProvider(LocalMainLayoutConfig provides layoutConfig) {
        Scaffold(
            modifier =
                Modifier
                    .fillMaxSize()
                    .let { base ->
                        if (topBarScrollBehavior != null && currentRoute.showTopBar) {
                            base.nestedScroll(topBarScrollBehavior.nestedScrollConnection)
                        } else {
                            base
                        }
                    },
            topBar = topBar,
            bottomBar = bottomBar,
            contentWindowInsets =
                when {
                    layoutConfig.isFullscreen && layoutConfig.avoidDisplayCutout ->
                        WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                    layoutConfig.isFullscreen ->
                        WindowInsets(0, 0, 0, 0)
                    else ->
                        ScaffoldDefaults.contentWindowInsets
                },
            content = content,
        )
    }
}

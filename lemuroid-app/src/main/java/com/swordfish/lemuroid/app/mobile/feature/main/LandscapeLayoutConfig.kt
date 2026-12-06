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
    val useTopBarNavigation: Boolean = false,
    val useCompactTopBar: Boolean = false,
    val compactCoverOnlyGrid: Boolean = false,
    val compactSpacing: Boolean = false,
    val originalCoverGrid: Boolean = false,
)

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
    originalCoverGrid: Boolean = false,
): MainLayoutConfig {
    val configuration = LocalConfiguration.current
    val isLandscape =
        configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
            configuration.screenWidthDp > configuration.screenHeightDp
    val isCompactHeight = configuration.screenHeightDp < 500

    return remember(isLandscape, isCompactHeight, handheldCompactMode, uiFullscreenMode, originalCoverGrid) {
        computeMainLayoutConfig(
            isLandscape = isLandscape,
            isCompactHeight = isCompactHeight,
            handheldCompactMode = handheldCompactMode,
            uiFullscreenMode = uiFullscreenMode,
            originalCoverGrid = originalCoverGrid,
        )
    }
}

internal fun computeMainLayoutConfig(
    isLandscape: Boolean,
    isCompactHeight: Boolean,
    handheldCompactMode: String,
    uiFullscreenMode: String = UiFullscreenMode.DEFAULT,
    originalCoverGrid: Boolean = false,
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
        useTopBarNavigation = isLandscape || isCompactHeight,
        useCompactTopBar = isLandscape || isCompactHeight,
        compactCoverOnlyGrid = compactCoverOnlyGrid,
        compactSpacing = isLandscape || isCompactHeight || compactCoverOnlyGrid,
        originalCoverGrid = originalCoverGrid,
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
                if (layoutConfig.isFullscreen) {
                    WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                } else {
                    ScaffoldDefaults.contentWindowInsets
                },
            content = content,
        )
    }
}

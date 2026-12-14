package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.utils.settings.safeGetBoolean
import com.swordfish.lemuroid.app.utils.settings.safeGetString
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

private val LightColorScheme =
    lightColorScheme(
        primary = md_theme_light_primary,
        onPrimary = md_theme_light_onPrimary,
        primaryContainer = md_theme_light_primaryContainer,
        onPrimaryContainer = md_theme_light_onPrimaryContainer,
        secondary = md_theme_light_secondary,
        onSecondary = md_theme_light_onSecondary,
        secondaryContainer = md_theme_light_secondaryContainer,
        onSecondaryContainer = md_theme_light_onSecondaryContainer,
        tertiary = md_theme_light_tertiary,
        onTertiary = md_theme_light_onTertiary,
        tertiaryContainer = md_theme_light_tertiaryContainer,
        onTertiaryContainer = md_theme_light_onTertiaryContainer,
        error = md_theme_light_error,
        errorContainer = md_theme_light_errorContainer,
        onError = md_theme_light_onError,
        onErrorContainer = md_theme_light_onErrorContainer,
        background = md_theme_light_background,
        onBackground = md_theme_light_onBackground,
        surface = md_theme_light_surface,
        onSurface = md_theme_light_onSurface,
        surfaceVariant = md_theme_light_surfaceVariant,
        onSurfaceVariant = md_theme_light_onSurfaceVariant,
        outline = md_theme_light_outline,
        inverseOnSurface = md_theme_light_inverseOnSurface,
        inverseSurface = md_theme_light_inverseSurface,
        inversePrimary = md_theme_light_inversePrimary,
        surfaceTint = md_theme_light_surfaceTint,
        outlineVariant = md_theme_light_outlineVariant,
        scrim = md_theme_light_scrim,
    )

val LocalAmoledBlack = compositionLocalOf { false }

fun resolveAppColorScheme(context: Context): ColorScheme {
    val prefs = SharedPreferencesHelper.getSharedPreferences(context)
    val themePrefKey = context.getString(R.string.pref_key_app_theme)
    val amoledPrefKey = context.getString(R.string.pref_key_amoled_black)
    val selectedThemeKey = prefs.safeGetString(themePrefKey, AppThemeOption.AUTO_KEY)
    val amoledBlack = prefs.safeGetBoolean(amoledPrefKey, false)
    return AppThemeOption.resolve(selectedThemeKey)
        .resolveColorScheme(context, amoledBlack = amoledBlack)
}

@Composable
fun AppTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) { SharedPreferencesHelper.getSharedPreferences(context) }
    val themePrefKey = context.getString(R.string.pref_key_app_theme)
    val amoledPrefKey = context.getString(R.string.pref_key_amoled_black)

    var selectedThemeKey by remember(prefs, themePrefKey) {
        mutableStateOf(prefs.safeGetString(themePrefKey, AppThemeOption.AUTO_KEY))
    }
    var amoledBlack by remember(prefs, amoledPrefKey) {
        mutableStateOf(prefs.safeGetBoolean(amoledPrefKey, false))
    }

    DisposableEffect(prefs, themePrefKey, amoledPrefKey) {
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, changedKey ->
                if (changedKey == null || changedKey == themePrefKey) {
                    selectedThemeKey = prefs.safeGetString(themePrefKey, AppThemeOption.AUTO_KEY)
                }
                if (changedKey == null || changedKey == amoledPrefKey) {
                    amoledBlack = prefs.safeGetBoolean(amoledPrefKey, false)
                }
            }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    val colors =
        if (!darkTheme) {
            if (AppThemeOption.supportsDynamicColor()) {
                dynamicLightColorScheme(context)
            } else {
                LightColorScheme
            }
        } else {
            AppThemeOption.resolve(selectedThemeKey)
                .resolveColorScheme(context, amoledBlack = amoledBlack)
        }

    CompositionLocalProvider(LocalAmoledBlack provides (darkTheme && amoledBlack)) {
        MaterialTheme(colorScheme = colors) {
            content()
        }
    }
}

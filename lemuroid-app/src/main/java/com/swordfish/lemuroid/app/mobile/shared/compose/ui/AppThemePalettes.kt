package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.ui.graphics.Color
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.utils.settings.safeGetBoolean
import com.swordfish.lemuroid.app.utils.settings.safeGetString
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

private fun buildDarkThemeScheme(
    primary: Color,
    onPrimary: Color,
    primaryContainer: Color,
    onPrimaryContainer: Color,
    secondary: Color,
    onSecondary: Color,
    secondaryContainer: Color,
    onSecondaryContainer: Color,
    tertiary: Color,
    onTertiary: Color,
    tertiaryContainer: Color,
    onTertiaryContainer: Color,
    background: Color,
    surface: Color,
    surfaceVariant: Color,
    surfaceContainerLowest: Color,
    surfaceContainerLow: Color,
    surfaceContainer: Color,
    surfaceContainerHigh: Color,
    surfaceContainerHighest: Color,
    onSurface: Color,
    onSurfaceVariant: Color,
    outline: Color,
    outlineVariant: Color,
    inversePrimary: Color = primaryContainer,
): ColorScheme {
    return darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        error = Color(0xFFFFB4AB),
        errorContainer = Color(0xFF93000A),
        onError = Color(0xFF690005),
        onErrorContainer = Color(0xFFFFDAD6),
        background = background,
        onBackground = onSurface,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        surfaceDim = surfaceContainerLowest,
        surfaceBright = surfaceContainerHighest,
        surfaceContainerLowest = surfaceContainerLowest,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        outline = outline,
        outlineVariant = outlineVariant,
        inverseOnSurface = background,
        inverseSurface = onSurface,
        inversePrimary = inversePrimary,
        surfaceTint = primary,
        scrim = Color.Black,
    )
}

internal val AlphaBlueDarkColorScheme =
    buildDarkThemeScheme(
        primary = Color(0xFFB7C4FF),
        onPrimary = Color(0xFF1D2C61),
        primaryContainer = Color(0xFF354479),
        onPrimaryContainer = Color(0xFFDCE1FF),
        secondary = Color(0xFFC2C5DD),
        onSecondary = Color(0xFF2B3042),
        secondaryContainer = Color(0xFF424659),
        onSecondaryContainer = Color(0xFFDFE1F9),
        tertiary = Color(0xFFE4BADA),
        onTertiary = Color(0xFF43273F),
        tertiaryContainer = Color(0xFF5C3D57),
        onTertiaryContainer = Color(0xFFFFD6F6),
        background = Color(0xFF121318),
        surface = Color(0xFF121318),
        surfaceVariant = Color(0xFF45464F),
        surfaceContainerLowest = Color(0xFF0D0E13),
        surfaceContainerLow = Color(0xFF1A1B21),
        surfaceContainer = Color(0xFF1E2026),
        surfaceContainerHigh = Color(0xFF282A31),
        surfaceContainerHighest = Color(0xFF33353C),
        onSurface = Color(0xFFE3E2E9),
        onSurfaceVariant = Color(0xFFC6C6D0),
        outline = Color(0xFF8F909A),
        outlineVariant = Color(0xFF45464F),
    )

internal val ClassicGreenDarkColorScheme =
    buildDarkThemeScheme(
        primary = Color(0xFF3EE366),
        onPrimary = Color(0xFF003911),
        primaryContainer = Color(0xFF00531C),
        onPrimaryContainer = Color(0xFF6BFF84),
        secondary = Color(0xFFB9CCB5),
        onSecondary = Color(0xFF243424),
        secondaryContainer = Color(0xFF3A4B39),
        onSecondaryContainer = Color(0xFFD4E8D0),
        tertiary = Color(0xFFA1CED6),
        onTertiary = Color(0xFF00363C),
        tertiaryContainer = Color(0xFF1F4D53),
        onTertiaryContainer = Color(0xFFBCEBF2),
        background = Color(0xFF111410),
        surface = Color(0xFF111410),
        surfaceVariant = Color(0xFF424940),
        surfaceContainerLowest = Color(0xFF0C0F0B),
        surfaceContainerLow = Color(0xFF191D18),
        surfaceContainer = Color(0xFF1D211C),
        surfaceContainerHigh = Color(0xFF282B26),
        surfaceContainerHighest = Color(0xFF333630),
        onSurface = Color(0xFFE2E3DD),
        onSurfaceVariant = Color(0xFFC2C9BD),
        outline = Color(0xFF8C9389),
        outlineVariant = Color(0xFF424940),
    )

internal val CrimsonDarkColorScheme =
    buildDarkThemeScheme(
        primary = Color(0xFFFFB4AB),
        onPrimary = Color(0xFF690005),
        primaryContainer = Color(0xFF93000A),
        onPrimaryContainer = Color(0xFFFFDAD6),
        secondary = Color(0xFFE7BDB8),
        onSecondary = Color(0xFF442926),
        secondaryContainer = Color(0xFF5D3F3C),
        onSecondaryContainer = Color(0xFFFFDAD6),
        tertiary = Color(0xFFE0C38C),
        onTertiary = Color(0xFF3F2E04),
        tertiaryContainer = Color(0xFF584419),
        onTertiaryContainer = Color(0xFFFDE0A6),
        background = Color(0xFF1A1110),
        surface = Color(0xFF1A1110),
        surfaceVariant = Color(0xFF534341),
        surfaceContainerLowest = Color(0xFF140C0B),
        surfaceContainerLow = Color(0xFF231918),
        surfaceContainer = Color(0xFF271D1C),
        surfaceContainerHigh = Color(0xFF322826),
        surfaceContainerHighest = Color(0xFF3D3231),
        onSurface = Color(0xFFF1DEDC),
        onSurfaceVariant = Color(0xFFD8C2BF),
        outline = Color(0xFFA08C8A),
        outlineVariant = Color(0xFF534341),
    )

internal val AmethystDarkColorScheme =
    buildDarkThemeScheme(
        primary = Color(0xFFD3BCFF),
        onPrimary = Color(0xFF381E72),
        primaryContainer = Color(0xFF4F378B),
        onPrimaryContainer = Color(0xFFEADDFF),
        secondary = Color(0xFFCBC2DB),
        onSecondary = Color(0xFF332D41),
        secondaryContainer = Color(0xFF4A4458),
        onSecondaryContainer = Color(0xFFE8DEF8),
        tertiary = Color(0xFFEFB8C8),
        onTertiary = Color(0xFF492532),
        tertiaryContainer = Color(0xFF633B48),
        onTertiaryContainer = Color(0xFFFFD8E4),
        background = Color(0xFF141218),
        surface = Color(0xFF141218),
        surfaceVariant = Color(0xFF49454F),
        surfaceContainerLowest = Color(0xFF0F0D13),
        surfaceContainerLow = Color(0xFF1D1B22),
        surfaceContainer = Color(0xFF211F26),
        surfaceContainerHigh = Color(0xFF2B2930),
        surfaceContainerHighest = Color(0xFF36343B),
        onSurface = Color(0xFFE6E1E5),
        onSurfaceVariant = Color(0xFFCAC4D0),
        outline = Color(0xFF938F99),
        outlineVariant = Color(0xFF49454F),
    )

internal val AmberGoldDarkColorScheme =
    buildDarkThemeScheme(
        primary = Color(0xFFFFC759),
        onPrimary = Color(0xFF422C00),
        primaryContainer = Color(0xFF5F4100),
        onPrimaryContainer = Color(0xFFFFDEA4),
        secondary = Color(0xFFD9C4A0),
        onSecondary = Color(0xFF3B2F15),
        secondaryContainer = Color(0xFF53452A),
        onSecondaryContainer = Color(0xFFF6E0BB),
        tertiary = Color(0xFFB1CFA9),
        onTertiary = Color(0xFF1E361B),
        tertiaryContainer = Color(0xFF344D30),
        onTertiaryContainer = Color(0xFFCDEBC4),
        background = Color(0xFF16130D),
        surface = Color(0xFF16130D),
        surfaceVariant = Color(0xFF4D4639),
        surfaceContainerLowest = Color(0xFF110E08),
        surfaceContainerLow = Color(0xFF1F1B14),
        surfaceContainer = Color(0xFF231F18),
        surfaceContainerHigh = Color(0xFF2E2922),
        surfaceContainerHighest = Color(0xFF39342C),
        onSurface = Color(0xFFEAE1D5),
        onSurfaceVariant = Color(0xFFD0C5B4),
        outline = Color(0xFF999080),
        outlineVariant = Color(0xFF4D4639),
    )

internal val OceanTealDarkColorScheme =
    buildDarkThemeScheme(
        primary = Color(0xFF66DBDC),
        onPrimary = Color(0xFF003738),
        primaryContainer = Color(0xFF004F50),
        onPrimaryContainer = Color(0xFF84F7F8),
        secondary = Color(0xFFB0CCCB),
        onSecondary = Color(0xFF1B3535),
        secondaryContainer = Color(0xFF324B4B),
        onSecondaryContainer = Color(0xFFCCE8E7),
        tertiary = Color(0xFFB4C8E8),
        onTertiary = Color(0xFF1D314B),
        tertiaryContainer = Color(0xFF354863),
        onTertiaryContainer = Color(0xFFD4E3FF),
        background = Color(0xFF0E1515),
        surface = Color(0xFF0E1515),
        surfaceVariant = Color(0xFF3F4949),
        surfaceContainerLowest = Color(0xFF090F0F),
        surfaceContainerLow = Color(0xFF161D1D),
        surfaceContainer = Color(0xFF1A2121),
        surfaceContainerHigh = Color(0xFF252B2B),
        surfaceContainerHighest = Color(0xFF2F3636),
        onSurface = Color(0xFFDDE4E3),
        onSurfaceVariant = Color(0xFFBEC9C8),
        outline = Color(0xFF899392),
        outlineVariant = Color(0xFF3F4949),
    )

enum class AppThemeOption(
    val key: String,
    @StringRes val labelRes: Int,
    private val presetScheme: ColorScheme?,
) {
    DYNAMIC(
        key = "dynamic",
        labelRes = R.string.theme_option_dynamic,
        presetScheme = null,
    ),
    ALPHA_BLUE(
        key = "alpha_blue",
        labelRes = R.string.theme_option_alpha_blue,
        presetScheme = AlphaBlueDarkColorScheme,
    ),
    CLASSIC_GREEN(
        key = "classic_green",
        labelRes = R.string.theme_option_classic_green,
        presetScheme = ClassicGreenDarkColorScheme,
    ),
    CRIMSON(
        key = "crimson",
        labelRes = R.string.theme_option_crimson,
        presetScheme = CrimsonDarkColorScheme,
    ),
    AMETHYST(
        key = "amethyst",
        labelRes = R.string.theme_option_amethyst,
        presetScheme = AmethystDarkColorScheme,
    ),
    AMBER_GOLD(
        key = "amber_gold",
        labelRes = R.string.theme_option_amber_gold,
        presetScheme = AmberGoldDarkColorScheme,
    ),
    OCEAN_TEAL(
        key = "ocean_teal",
        labelRes = R.string.theme_option_ocean_teal,
        presetScheme = OceanTealDarkColorScheme,
    ),
    ;

    fun resolveColorScheme(
        context: Context,
        amoledBlack: Boolean = false,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): ColorScheme {
        val baseScheme =
            when {
                this == DYNAMIC && supportsDynamicColor(sdkInt) -> dynamicDarkColorScheme(context)
                presetScheme != null -> presetScheme
                else -> AlphaBlueDarkColorScheme
            }
        return if (amoledBlack) applyAmoledOverride(baseScheme) else baseScheme
    }

    companion object {
        const val AUTO_KEY = "auto"

        fun supportsDynamicColor(sdkInt: Int = Build.VERSION.SDK_INT): Boolean {
            return sdkInt >= Build.VERSION_CODES.S
        }

        fun availableOptions(sdkInt: Int = Build.VERSION.SDK_INT): List<AppThemeOption> {
            return if (supportsDynamicColor(sdkInt)) {
                entries
            } else {
                entries.filterNot { it == DYNAMIC }
            }
        }

        fun resolve(
            rawKey: String?,
            sdkInt: Int = Build.VERSION.SDK_INT,
        ): AppThemeOption {
            val defaultOption = if (supportsDynamicColor(sdkInt)) DYNAMIC else ALPHA_BLUE
            if (rawKey.isNullOrBlank() || rawKey == AUTO_KEY) {
                return defaultOption
            }
            val matched = entries.firstOrNull { it.key == rawKey } ?: return defaultOption
            return if (matched == DYNAMIC && !supportsDynamicColor(sdkInt)) ALPHA_BLUE else matched
        }

        fun readSelectedOption(context: Context): AppThemeOption {
            val prefs = SharedPreferencesHelper.getSharedPreferences(context)
            val keyName = context.getString(R.string.pref_key_app_theme)
            return resolve(prefs.safeGetString(keyName, AUTO_KEY))
        }

        fun readAmoledBlack(context: Context): Boolean {
            val prefs = SharedPreferencesHelper.getSharedPreferences(context)
            val keyName = context.getString(R.string.pref_key_amoled_black)
            return prefs.safeGetBoolean(keyName, false)
        }
    }
}

fun applyAmoledOverride(scheme: ColorScheme): ColorScheme {
    return scheme.copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceBright = Color(0xFF121212),
        surfaceVariant = Color(0xFF141414),
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color.Black,
        surfaceContainer = Color.Black,
        surfaceContainerHigh = Color.Black,
        surfaceContainerHighest = Color(0xFF141414),
        outlineVariant = Color(0xFF282828),
        inverseOnSurface = Color.Black,
    )
}

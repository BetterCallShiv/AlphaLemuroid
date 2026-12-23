package com.swordfish.touchinput.radial.settings

import android.content.SharedPreferences
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.max
import androidx.core.content.edit
import com.swordfish.lemuroid.common.compose.pxToDp
import com.swordfish.touchinput.radial.HudVisualStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import timber.log.Timber
import kotlin.math.roundToInt

class TouchControllerSettingsManager(private val sharedPreferences: SharedPreferences) {
    enum class Orientation {
        PORTRAIT,
        LANDSCAPE,
    }

    @Serializable
    data class HudControlOverride(
        val xFraction: Float,
        val yFraction: Float,
        val scale: Float = 1.0f,
        val visible: Boolean = true,
        val opacity: Float? = null,
        val explicitVisibility: Boolean = false,
        val toggleMode: Boolean = false,
        val toggleChildIds: Set<String> = emptySet(),
    )

    @Serializable
    data class HudViewportRect(
        val xFraction: Float,
        val yFraction: Float,
        val widthFraction: Float,
        val heightFraction: Float,
    )

    data class SavedHudComboTemplate(
        val controllerId: TouchControllerID,
        val orientation: Orientation,
        val config: HudComboButtonConfig,
    )

    @Serializable
    enum class HudComboHoldMode {
        HOLD,
        TOGGLE,
        TURBO,
    }

    @Serializable
    data class HudComboButtonConfig(
        val id: String,
        val memberKeys: List<Int>,
        val customLabel: String? = null,
        val holdMode: HudComboHoldMode = HudComboHoldMode.HOLD,
        val turboEnabled: Boolean = false,
        val turboSpeed: Float = DEFAULT_TURBO_SPEED,
    ) {
        val isTurboEnabled: Boolean
            get() = turboEnabled || holdMode == HudComboHoldMode.TURBO

        val effectiveTriggerMode: HudComboHoldMode
            get() =
                if (holdMode == HudComboHoldMode.TOGGLE) {
                    HudComboHoldMode.TOGGLE
                } else {
                    HudComboHoldMode.HOLD
                }
    }

    @Serializable
    data class Settings(
        val scale: Float = DEFAULT_SCALE,
        val rotation: Float = DEFAULT_ROTATION,
        val marginX: Float = DEFAULT_MARGIN_X,
        val marginY: Float = DEFAULT_MARGIN_Y,
        val opacity: Float = DEFAULT_OPACITY,
        val hudStyle: HudVisualStyle? = null,
        val customHudEnabled: Boolean = false,
        val ungroupDpad: Boolean = false,
        val ungroupFaceButtons: Boolean = false,
        val ungroupSecondaryDpad: Boolean = false,
        val customViewport: HudViewportRect? = null,
        val controlOverrides: Map<String, HudControlOverride> = emptyMap(),
        val comboButtons: List<HudComboButtonConfig> = emptyList(),
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun computeInsetsPaddings(
        density: Density,
        insets: WindowInsets,
    ): PaddingValues {
        val result =
            PaddingValues(
                insets.getLeft(density, layoutDirection = LayoutDirection.Ltr).pxToDp(density),
                insets.getTop(density).pxToDp(density),
                insets.getRight(density, layoutDirection = LayoutDirection.Ltr).pxToDp(density),
                insets.getBottom(density).pxToDp(density),
            )
        return result
    }

    private val cachedSettings = mutableMapOf<String, MutableStateFlow<Settings?>>()

    fun observeSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        density: Density,
        insets: WindowInsets,
    ): Flow<Settings> {
        val paddings = computeInsetsPaddings(density, insets)
        val horizontalPadding =
            max(
                paddings.calculateLeftPadding(LayoutDirection.Ltr),
                paddings.calculateRightPadding(LayoutDirection.Ltr),
            )
        val verticalPadding = paddings.calculateBottomPadding()
        val defaultSettings =
            defaultPresetFor(touchControllerID, orientation)
                ?: Settings(
                    scale = DEFAULT_SCALE,
                    rotation = DEFAULT_ROTATION,
                    marginX = horizontalPadding.value / MAX_MARGINS,
                    marginY = verticalPadding.value / MAX_MARGINS,
                )
        val settingsKey = getPreferenceString(touchControllerID, orientation)
        val cachedStateFlow =
            cachedSettings.getOrPut(settingsKey) {
                val currentSettings =
                    sharedPreferences.getString(settingsKey, null)
                        ?.let { raw ->
                            runCatching { json.decodeFromString(Settings.serializer(), raw) }
                                .onFailure { Timber.w(it, "Failed to decode touch controller settings for $settingsKey") }
                                .getOrNull()
                        }

                MutableStateFlow(currentSettings)
            }
        return cachedStateFlow.map { it ?: defaultSettings }
    }

    fun getStoredSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
    ): Settings? {
        val cacheKey = getPreferenceString(touchControllerID, orientation)
        cachedSettings[cacheKey]?.let { return it.value }
        return sharedPreferences.getString(cacheKey, null)?.let { raw ->
            runCatching { json.decodeFromString(Settings.serializer(), raw) }
                .onFailure { Timber.w(it, "Failed to decode touch controller settings for $cacheKey") }
                .getOrNull()
        }
    }

    fun updateCachedSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        settings: Settings?,
    ) {
        val cacheKey = getPreferenceString(touchControllerID, orientation)
        val cacheFlow = cachedSettings.getOrPut(cacheKey) { MutableStateFlow(settings) }
        cacheFlow.value = settings
    }

    suspend fun storeSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
        settings: Settings,
    ) {
        Timber.d("Updating touch settings for $touchControllerID at $orientation to $settings")
        updateCachedSettings(touchControllerID, orientation, settings)
        withContext(Dispatchers.IO) {
            sharedPreferences.edit {
                putString(
                    getPreferenceString(touchControllerID, orientation),
                    json.encodeToString(Settings.serializer(), settings),
                )
            }
        }
    }

    suspend fun resetSettings(
        touchControllerID: TouchControllerID,
        orientation: Orientation,
    ) {
        updateCachedSettings(touchControllerID, orientation, null)
        withContext(Dispatchers.IO) {
            sharedPreferences.edit {
                remove(getPreferenceString(touchControllerID, orientation))
            }
        }
    }

    companion object {
        private const val PREF_PREFIX = "touch_controller_settings_"
        const val DEFAULT_SCALE = 0.5f
        const val DEFAULT_ROTATION = 0.0f
        const val DEFAULT_MARGIN_X = 0.0f
        const val DEFAULT_MARGIN_Y = 0.0f
        const val DEFAULT_OPACITY = 1.0f
        const val MIN_OPACITY = 0.05f
        const val MAX_OPACITY = 1.0f
        const val TURBO_SPEED_MIN = 0.0f
        const val TURBO_SPEED_MAX = 1.0f
        const val DEFAULT_TURBO_SPEED = 0.5f

        fun quantizeTurboSpeed(value: Float): Float {
            if (!value.isFinite()) return DEFAULT_TURBO_SPEED
            val step = (value.coerceIn(TURBO_SPEED_MIN, TURBO_SPEED_MAX) * 4f).roundToInt()
            return step / 4f
        }

        fun quantizeOpacity(value: Float): Float {
            if (!value.isFinite()) return DEFAULT_OPACITY
            return ((value * 100f).roundToInt() / 100f).coerceIn(MIN_OPACITY, MAX_OPACITY)
        }

        fun quantizeCustomControlScale(value: Float): Float {
            if (!value.isFinite()) return 1.0f
            return ((value * 10f).roundToInt() / 10f).coerceIn(MIN_CUSTOM_CONTROL_SCALE, MAX_CUSTOM_CONTROL_SCALE)
        }

        const val MAX_ROTATION = 45f
        const val MIN_SCALE = 0.75f
        const val MAX_SCALE = 1.5f

        const val MIN_CUSTOM_CONTROL_SCALE = 0.5f
        const val MAX_CUSTOM_CONTROL_SCALE = 2.2f

        const val MIN_VIEWPORT_WIDTH = 0.20f
        const val MIN_VIEWPORT_HEIGHT = 0.12f

        const val MAX_MARGINS = 96f

        private fun colecoDefaultPreset(
            marginX: Float,
            viewport: HudViewportRect,
            controls: Map<String, HudControlOverride>,
        ): Settings =
            Settings(
                scale = DEFAULT_SCALE,
                rotation = DEFAULT_ROTATION,
                marginX = marginX,
                marginY = DEFAULT_MARGIN_Y,
                opacity = DEFAULT_OPACITY,
                hudStyle = null,
                customHudEnabled = true,
                ungroupDpad = false,
                ungroupFaceButtons = false,
                ungroupSecondaryDpad = false,
                customViewport = viewport,
                controlOverrides = controls,
            )

        private fun keypadPortraitPreset(
            leftControlId: String,
            keypadId: String,
            showStartAndSelect: Boolean,
            keypadVisibleByDefault: Boolean = true,
            keypadY: Float = 0.5917f,
            keypadScale: Float = 1.5f,
        ): Settings =
            colecoDefaultPreset(
                marginX = DEFAULT_MARGIN_X,
                viewport =
                    HudViewportRect(
                        xFraction = 0.0f,
                        yFraction = 0.0875f,
                        widthFraction = 1.0f,
                        heightFraction = 0.3375f,
                    ),
                controls =
                    buildMap {
                        put(leftControlId, HudControlOverride(0.1944f, 0.8667f, scale = 1.0f))
                        put(HudControlIds.RIGHT_FACE, HudControlOverride(0.8056f, 0.8667f, scale = 1.0f))
                        put(
                            HudControlIds.BTN_SELECT,
                            if (showStartAndSelect) {
                                HudControlOverride(0.0926f, 0.6605f, scale = 1.0f, visible = true)
                            } else {
                                HudControlOverride(0.1f, 0.47f, scale = 1.1f, visible = false)
                            },
                        )
                        put(HudControlIds.BTN_FAST_FORWARD, HudControlOverride(0.0926f, 0.4771f, scale = 1.0f))
                        put(
                            HudControlIds.BTN_KEYPAD_TOGGLE,
                            HudControlOverride(
                                0.9074f,
                                0.6605f,
                                scale = 1.0f,
                                visible = !keypadVisibleByDefault,
                            ),
                        )
                        put(HudControlIds.BTN_MENU, HudControlOverride(0.9074f, 0.4771f, scale = 1.0f))
                        put(
                            HudControlIds.BTN_START,
                            if (showStartAndSelect) {
                                HudControlOverride(0.9074f, 0.5688f, scale = 1.0f, visible = true)
                            } else {
                                HudControlOverride(0.9074f, 0.5917f, scale = 0.8f, visible = false)
                            },
                        )
                        put(keypadId, HudControlOverride(0.5f, keypadY, scale = keypadScale))
                        put(HudControlIds.BTN_SCREENSHOT, HudControlOverride(0.0926f, 0.5688f, scale = 1.0f))
                    },
            )

        private fun keypadLandscapePreset(
            leftControlId: String,
            keypadId: String,
        ): Settings =
            colecoDefaultPreset(
                marginX = 0.3864f,
                viewport =
                    HudViewportRect(
                        xFraction = 0.2213f,
                        yFraction = 0.0f,
                        widthFraction = 0.6f,
                        heightFraction = 1.0f,
                    ),
                controls =
                    mapOf(
                        leftControlId to HudControlOverride(0.1104f, 0.8056f, scale = 1.0f),
                        HudControlIds.RIGHT_FACE to HudControlOverride(0.9125f, 0.8056f, scale = 1.0f),
                        HudControlIds.BTN_SELECT to HudControlOverride(0.1563f, 0.3981f, scale = 1.0f),
                        HudControlIds.BTN_FAST_FORWARD to HudControlOverride(0.1563f, 0.0926f, scale = 1.0f),
                        HudControlIds.BTN_KEYPAD_TOGGLE to HudControlOverride(0.1563f, 0.2454f, scale = 1.0f),
                        HudControlIds.BTN_MENU to HudControlOverride(0.8896f, 0.0926f, scale = 1.0f),
                        HudControlIds.BTN_START to HudControlOverride(0.8896f, 0.3981f, scale = 1.0f),
                        keypadId to HudControlOverride(0.5002f, 0.544f, scale = 1.4f),
                        HudControlIds.BTN_SCREENSHOT to HudControlOverride(0.8896f, 0.2454f, scale = 1.0f),
                    ),
            )

        private val COLECOVISION_PORTRAIT_DEFAULT_SETTINGS =
            keypadPortraitPreset(HudControlIds.LEFT_DPAD, HudControlIds.COLECO_KEYPAD, showStartAndSelect = false)

        private val COLECOVISION_LANDSCAPE_DEFAULT_SETTINGS =
            keypadLandscapePreset(HudControlIds.LEFT_DPAD, HudControlIds.COLECO_KEYPAD)

        private val ATARI5200_PORTRAIT_DEFAULT_SETTINGS =
            keypadPortraitPreset(
                HudControlIds.LEFT_DPAD,
                HudControlIds.ATARI5200_KEYPAD,
                showStartAndSelect = true,
                keypadVisibleByDefault = false,
                keypadY = 0.60f,
                keypadScale = 1.2f,
            )

        private val ATARI5200_LANDSCAPE_DEFAULT_SETTINGS =
            keypadLandscapePreset(HudControlIds.LEFT_DPAD, HudControlIds.ATARI5200_KEYPAD)

        private val ATARI5200_ANALOG_PORTRAIT_DEFAULT_SETTINGS =
            keypadPortraitPreset(
                HudControlIds.LEFT_ANALOG,
                HudControlIds.ATARI5200_KEYPAD,
                showStartAndSelect = true,
                keypadVisibleByDefault = false,
                keypadY = 0.60f,
                keypadScale = 1.2f,
            )

        private val ATARI5200_ANALOG_LANDSCAPE_DEFAULT_SETTINGS =
            keypadLandscapePreset(HudControlIds.LEFT_ANALOG, HudControlIds.ATARI5200_KEYPAD)

        private val ATARI_JAGUAR_PORTRAIT_DEFAULT_SETTINGS =
            keypadPortraitPreset(
                HudControlIds.LEFT_DPAD,
                HudControlIds.JAGUAR_KEYPAD,
                showStartAndSelect = true,
                keypadVisibleByDefault = false,
                keypadY = 0.60f,
                keypadScale = 1.2f,
            )

        private val ATARI_JAGUAR_LANDSCAPE_DEFAULT_SETTINGS =
            keypadLandscapePreset(HudControlIds.LEFT_DPAD, HudControlIds.JAGUAR_KEYPAD)

        private val J2ME_LANDSCAPE_VIEWPORT =
            HudViewportRect(
                xFraction = 0.0f,
                yFraction = 0.0f,
                widthFraction = 1.0f,
                heightFraction = 1.0f,
            )

        private val J2ME_PHONE_PORTRAIT_DEFAULT_SETTINGS =
            colecoDefaultPreset(
                marginX = DEFAULT_MARGIN_X,
                viewport =
                    HudViewportRect(
                        xFraction = 0.0f,
                        yFraction = 0.0458f,
                        widthFraction = 1.0f,
                        heightFraction = 0.4536f,
                    ),
                controls =
                    mapOf(
                        HudControlIds.LEFT_DPAD to HudControlOverride(0.50f, 0.6025f, scale = 1.0f),
                        HudControlIds.BTN_SOFT_LEFT to HudControlOverride(0.1600f, 0.5441f, scale = 1.0f),
                        HudControlIds.BTN_SOFT_RIGHT to HudControlOverride(0.8400f, 0.5441f, scale = 1.0f),
                        HudControlIds.BTN_MENU to HudControlOverride(0.9150f, 0.6334f, scale = 0.9f),
                        HudControlIds.BTN_FAST_FORWARD to HudControlOverride(0.2230f, 0.6334f, scale = 0.9f),
                        HudControlIds.BTN_SCREENSHOT to HudControlOverride(0.7770f, 0.6334f, scale = 0.9f),
                        HudControlIds.BTN_CLEAR to HudControlOverride(0.0850f, 0.6334f, scale = 0.9f),
                        HudControlIds.PHONE_KEYPAD to HudControlOverride(0.50f, 0.8465f, scale = 1.0f),
                    ),
            )

        private val J2ME_PHONE_LANDSCAPE_DEFAULT_SETTINGS =
            colecoDefaultPreset(
                marginX = DEFAULT_MARGIN_X,
                viewport = J2ME_LANDSCAPE_VIEWPORT,
                controls =
                    mapOf(
                        HudControlIds.LEFT_DPAD to HudControlOverride(0.1649f, 0.6361f, scale = 1.2f),
                        HudControlIds.BTN_SOFT_LEFT to HudControlOverride(0.0859f, 0.1247f, scale = 1.0f),
                        HudControlIds.BTN_SOFT_RIGHT to HudControlOverride(0.9141f, 0.1247f, scale = 1.0f),
                        HudControlIds.BTN_MENU to HudControlOverride(0.8064f, 0.1247f, scale = 0.9f),
                        HudControlIds.BTN_FAST_FORWARD to HudControlOverride(0.2657f, 0.1247f, scale = 0.9f),
                        HudControlIds.BTN_SCREENSHOT to HudControlOverride(0.7331f, 0.1247f, scale = 0.9f),
                        HudControlIds.BTN_CLEAR to HudControlOverride(0.1924f, 0.1247f, scale = 0.9f),
                        HudControlIds.PHONE_KEYPAD to HudControlOverride(0.8340f, 0.6361f, scale = 0.8f),
                    ),
            )

        private val J2ME_KEYPAD_PORTRAIT_DEFAULT_SETTINGS =
            colecoDefaultPreset(
                marginX = DEFAULT_MARGIN_X,
                viewport =
                    HudViewportRect(
                        xFraction = 0.0f,
                        yFraction = 0.0515f,
                        widthFraction = 1.0f,
                        heightFraction = 0.5097f,
                    ),
                controls =
                    mapOf(
                        HudControlIds.LEFT_DPAD to HudControlOverride(0.2188f, 0.8763f, scale = 1.0f),
                        HudControlIds.BTN_OK to HudControlOverride(0.1272f, 0.7194f, scale = 1.2f),
                        HudControlIds.BTN_CLEAR to HudControlOverride(0.3257f, 0.7194f, scale = 1.0f),
                        HudControlIds.BTN_SOFT_LEFT to HudControlOverride(0.0916f, 0.6094f, scale = 1.0f),
                        HudControlIds.BTN_FAST_FORWARD to HudControlOverride(0.2952f, 0.6094f, scale = 1.0f),
                        HudControlIds.BTN_SCREENSHOT to HudControlOverride(0.50f, 0.6094f, scale = 1.0f),
                        HudControlIds.BTN_MENU to HudControlOverride(0.7048f, 0.6094f, scale = 1.0f),
                        HudControlIds.BTN_SOFT_RIGHT to HudControlOverride(0.9084f, 0.6094f, scale = 1.0f),
                        HudControlIds.BTN_KEYPAD_TOGGLE to HudControlOverride(0.5522f, 0.7194f, scale = 1.0f, visible = false),
                        HudControlIds.J2ME_KEYPAD to HudControlOverride(0.7303f, 0.8190f, scale = 1.4f),
                    ),
            )

        private val J2ME_KEYPAD_LANDSCAPE_DEFAULT_SETTINGS =
            colecoDefaultPreset(
                marginX = DEFAULT_MARGIN_X,
                viewport = J2ME_LANDSCAPE_VIEWPORT,
                controls =
                    mapOf(
                        HudControlIds.LEFT_DPAD to HudControlOverride(0.1100f, 0.7888f, scale = 1.0f),
                        HudControlIds.BTN_SOFT_LEFT to HudControlOverride(0.0687f, 0.3817f, scale = 1.0f),
                        HudControlIds.BTN_FAST_FORWARD to HudControlOverride(0.0687f, 0.1145f, scale = 1.0f),
                        HudControlIds.BTN_SCREENSHOT to HudControlOverride(0.1432f, 0.1145f, scale = 1.0f),
                        HudControlIds.BTN_MENU to HudControlOverride(0.9507f, 0.1145f, scale = 1.0f),
                        HudControlIds.BTN_CLEAR to HudControlOverride(0.7110f, 0.4071f, scale = 1.0f),
                        HudControlIds.BTN_SOFT_RIGHT to HudControlOverride(0.7110f, 0.6107f, scale = 1.0f),
                        HudControlIds.BTN_OK to HudControlOverride(0.7110f, 0.8397f, scale = 1.2f),
                        HudControlIds.BTN_KEYPAD_TOGGLE to HudControlOverride(0.2176f, 0.1145f, scale = 1.0f, visible = false),
                        HudControlIds.J2ME_KEYPAD to HudControlOverride(0.8763f, 0.6361f, scale = 1.4f),
                    ),
            )

        fun defaultPresetFor(
            controllerId: TouchControllerID,
            orientation: Orientation,
        ): Settings? {
            return when (controllerId) {
                TouchControllerID.COLECOVISION ->
                    when (orientation) {
                        Orientation.PORTRAIT -> COLECOVISION_PORTRAIT_DEFAULT_SETTINGS
                        Orientation.LANDSCAPE -> COLECOVISION_LANDSCAPE_DEFAULT_SETTINGS
                    }
                TouchControllerID.ATARI5200 ->
                    when (orientation) {
                        Orientation.PORTRAIT -> ATARI5200_PORTRAIT_DEFAULT_SETTINGS
                        Orientation.LANDSCAPE -> ATARI5200_LANDSCAPE_DEFAULT_SETTINGS
                    }
                TouchControllerID.ATARI5200_ANALOG ->
                    when (orientation) {
                        Orientation.PORTRAIT -> ATARI5200_ANALOG_PORTRAIT_DEFAULT_SETTINGS
                        Orientation.LANDSCAPE -> ATARI5200_ANALOG_LANDSCAPE_DEFAULT_SETTINGS
                    }
                TouchControllerID.ATARI_JAGUAR ->
                    when (orientation) {
                        Orientation.PORTRAIT -> ATARI_JAGUAR_PORTRAIT_DEFAULT_SETTINGS
                        Orientation.LANDSCAPE -> ATARI_JAGUAR_LANDSCAPE_DEFAULT_SETTINGS
                    }
                TouchControllerID.J2ME_PHONE ->
                    when (orientation) {
                        Orientation.PORTRAIT -> J2ME_PHONE_PORTRAIT_DEFAULT_SETTINGS
                        Orientation.LANDSCAPE -> J2ME_PHONE_LANDSCAPE_DEFAULT_SETTINGS
                    }
                TouchControllerID.J2ME_KEYPAD ->
                    when (orientation) {
                        Orientation.PORTRAIT -> J2ME_KEYPAD_PORTRAIT_DEFAULT_SETTINGS
                        Orientation.LANDSCAPE -> J2ME_KEYPAD_LANDSCAPE_DEFAULT_SETTINGS
                    }
                else -> null
            }
        }
    }

    private fun getPreferenceString(
        controllerID: TouchControllerID,
        orientation: Orientation,
    ): String {
        return "${PREF_PREFIX}${controllerID}_${orientation.ordinal}"
    }

    fun readAllSavedComboTemplates(): List<SavedHudComboTemplate> {
        val seen = HashSet<String>()
        val templates = mutableListOf<SavedHudComboTemplate>()
        for ((prefKey, rawValue) in sharedPreferences.all.entries.sortedBy { it.key }) {
            if (!prefKey.startsWith(PREF_PREFIX)) continue
            val rawString = rawValue as? String ?: continue
            val suffix = prefKey.removePrefix(PREF_PREFIX)
            val lastUnderscore = suffix.lastIndexOf('_')
            if (lastUnderscore <= 0) continue
            val controllerName = suffix.substring(0, lastUnderscore)
            val orientationOrd = suffix.substring(lastUnderscore + 1).toIntOrNull() ?: continue
            val controllerId = TouchControllerID.entries.firstOrNull { it.name == controllerName } ?: continue
            val orientation = Orientation.entries.getOrNull(orientationOrd) ?: continue
            val settings =
                runCatching { json.decodeFromString(Settings.serializer(), rawString) }
                    .getOrNull()
                    ?: continue
            val sanitizedCombos = sanitizeComboButtons(controllerId, settings.comboButtons)
            for (combo in sanitizedCombos) {
                val dedupeKey =
                    listOf(
                        controllerId.name,
                        combo.memberKeys.joinToString(","),
                        combo.effectiveTriggerMode.name,
                        combo.isTurboEnabled.toString(),
                        combo.turboSpeed.toString(),
                        combo.customLabel.orEmpty(),
                    ).joinToString("|")
                if (seen.add(dedupeKey)) {
                    templates.add(SavedHudComboTemplate(controllerId, orientation, combo))
                }
            }
        }
        return templates
    }
}

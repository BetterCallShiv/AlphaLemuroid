package com.swordfish.lemuroid.lib.overlay

import java.io.File

enum class OverlayKind {
    BEZEL,
    EFFECT,
    INTERACTIVE,
}

enum class OverlayHitboxShape {
    RECT,
    RADIAL,
}

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)

    fun isValid(): Boolean =
        left in 0f..1f &&
            top in 0f..1f &&
            right in 0f..1f &&
            bottom in 0f..1f &&
            width >= 0.05f &&
            height >= 0.05f
}

sealed interface OverlayInputAction {
    data object None : OverlayInputAction

    data class Buttons(val names: List<String>) : OverlayInputAction

    data object DpadArea : OverlayInputAction

    data object AbxyArea : OverlayInputAction

    data object AnalogLeft : OverlayInputAction

    data object AnalogRight : OverlayInputAction

    data class OverlayNext(val targetName: String?) : OverlayInputAction

    data class Hotkey(val name: String) : OverlayInputAction
}

data class OverlayDescriptor(
    val index: Int,
    val rawAction: String,
    val action: OverlayInputAction,
    val x: Float,
    val y: Float,
    val shape: OverlayHitboxShape,
    val rangeX: Float,
    val rangeY: Float,
    val normalized: Boolean,
    val overlayImageFile: File?,
    val rangeMod: Float,
    val rangeModExclusive: Boolean,
    val alphaMod: Float,
    val movable: Boolean,
    val exclusive: Boolean,
    val reachUp: Float,
    val reachDown: Float,
    val reachLeft: Float,
    val reachRight: Float,
    val nextTarget: String?,
    val pct: Float,
) {
    val isInteractive: Boolean
        get() = action !is OverlayInputAction.None && reachUp + reachDown > 0f && reachLeft + reachRight > 0f
}

data class OverlayPage(
    val index: Int,
    val name: String?,
    val backgroundImageFile: File?,
    val fullScreen: Boolean,
    val normalized: Boolean,
    val rect: NormalizedRect,
    val aspectRatio: Float?,
    val backgroundAspectRatio: Float? = null,
    val autoScale: Boolean,
    val defaultRangeMod: Float,
    val defaultAlphaMod: Float,
    val descriptors: List<OverlayDescriptor>,
) {
    val hasInteractiveInputs: Boolean
        get() = descriptors.any { it.isInteractive }

    val hasRenderableContent: Boolean
        get() = backgroundImageFile != null || hasInteractiveInputs || descriptors.any { it.overlayImageFile != null }

    val hasMenuToggle: Boolean
        get() =
            descriptors.any { desc ->
                val action = desc.action
                action is OverlayInputAction.Hotkey && action.name == "menu_toggle"
            }
}

data class OverlayConfig(
    val id: String,
    val displayName: String,
    val cfgFile: File,
    val pages: List<OverlayPage>,
    val explicitViewport: NormalizedRect?,
    val visualKind: OverlayKind = OverlayKind.BEZEL,
) {
    val kind: OverlayKind
        get() = if (pages.any { it.hasInteractiveInputs }) OverlayKind.INTERACTIVE else visualKind

    val hasRenderableContent: Boolean
        get() = pages.any { it.hasRenderableContent }

    val hasMenuToggle: Boolean
        get() = pages.any { it.hasMenuToggle }

    fun findPageIndexByName(name: String?): Int? {
        if (name.isNullOrBlank()) return null
        val idx = pages.indexOfFirst { it.name.equals(name, ignoreCase = true) }
        return if (idx >= 0) idx else null
    }

    fun selectInitialPageIndex(isLandscape: Boolean): Int {
        if (pages.size <= 1) return 0
        val desiredToken = if (isLandscape) "landscape" else "portrait"
        val exactMatch = pages.indexOfFirst { it.name.equals(desiredToken, ignoreCase = true) }
        if (exactMatch >= 0) return exactMatch
        val containsMatch = pages.indexOfFirst { it.name?.contains(desiredToken, ignoreCase = true) == true }
        if (containsMatch >= 0) return containsMatch
        return 0
    }
}

data class OverlayEntry(
    val id: String,
    val displayName: String,
    val groupName: String,
    val cfgFile: File,
    val previewImageFile: File?,
    val kind: OverlayKind,
    val pageCount: Int,
)

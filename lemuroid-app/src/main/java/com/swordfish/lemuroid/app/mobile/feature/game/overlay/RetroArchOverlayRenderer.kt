package com.swordfish.lemuroid.app.mobile.feature.game.overlay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import timber.log.Timber
import com.swordfish.lemuroid.app.shared.settings.HapticFeedbackMode
import com.swordfish.lemuroid.lib.overlay.OverlayConfig
import com.swordfish.lemuroid.lib.overlay.OverlayDescriptor
import com.swordfish.lemuroid.lib.overlay.OverlayHitboxShape
import com.swordfish.lemuroid.lib.overlay.OverlayInputAction
import com.swordfish.lemuroid.lib.overlay.OverlayKind
import com.swordfish.lemuroid.lib.overlay.OverlayPage
import com.swordfish.lemuroid.lib.overlay.OverlaySettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

private data class LoadedOverlayBitmaps(
    val background: ImageBitmap?,
    val backgroundHasFineScanlines: Boolean,
    val backgroundIsTileablePattern: Boolean,
    val descriptorBitmaps: Map<Int, ImageBitmap>,
)

private data class DescriptorGeometry(
    val descriptor: OverlayDescriptor,
    val centerX: Float,
    val centerY: Float,
    val halfW: Float,
    val halfH: Float,
    val hitLeft: Float,
    val hitTop: Float,
    val hitRight: Float,
    val hitBottom: Float,
)

data class DisplayCutoutInsetsPx(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
) {
    companion object {
        val Zero = DisplayCutoutInsetsPx()
    }
}

@Composable
fun RetroArchOverlayLayer(
    config: OverlayConfig,
    pageIndex: Int,
    settings: OverlaySettings,
    viewportRectPx: Rect?,
    cutoutInsets: DisplayCutoutInsetsPx = DisplayCutoutInsetsPx.Zero,
    isEffectLayer: Boolean = (config.kind == OverlayKind.EFFECT),
    interactiveEnabled: Boolean,
    hapticFeedbackMode: HapticFeedbackMode,
    inputBridge: RetroArchInputBridge?,
    onPageSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val page = config.pages.getOrNull(pageIndex) ?: config.pages.firstOrNull() ?: return
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var loadedBitmaps by remember(config, page) {
        mutableStateOf<LoadedOverlayBitmaps?>(null)
    }

    LaunchedEffect(config, page) {
        loadedBitmaps = loadPageBitmaps(page)
    }

    val pressedDescriptors = remember(config, page) { mutableStateMapOf<Int, Boolean>() }
    val movableOffsets = remember(config, page) { mutableStateMapOf<Int, Offset>() }
    var visualRevision by remember(config, page) { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner, config, page, interactiveEnabled, inputBridge) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE) {
                    pressedDescriptors.clear()
                    movableOffsets.clear()
                    visualRevision++
                    inputBridge?.releaseAll()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            pressedDescriptors.clear()
            movableOffsets.clear()
            inputBridge?.releaseAll()
        }
    }

    val isInteractivePage = !isEffectLayer && interactiveEnabled && page.hasInteractiveInputs && inputBridge != null

    val touchModifier =
        if (isInteractivePage) {
            Modifier.pointerInput(config, page, settings.scale, viewportRectPx, cutoutInsets, hapticFeedbackMode) {
                var lastSize = IntSize.Zero
                var geometries: List<DescriptorGeometry> = emptyList()

                fun ensureGeometries() {
                    if (size != lastSize || geometries.isEmpty()) {
                        lastSize = size
                        val canvasW = size.width.toFloat().coerceAtLeast(1f)
                        val canvasH = size.height.toFloat().coerceAtLeast(1f)
                        val pageRect = computePageRectPx(page, canvasW, canvasH, viewportRectPx, settings.scale, cutoutInsets)
                        geometries = computeDescriptorGeometries(page, pageRect)
                    }
                }
                ensureGeometries()

                val pointerHits = HashMap<PointerId, MutableSet<Int>>()
                val analogLeftPointer = HashMap<PointerId, DescriptorGeometry>()
                val analogRightPointer = HashMap<PointerId, DescriptorGeometry>()
                var pendingOverlayNextTarget: String? = null
                var hasPendingOverlayNext = false

                fun performHaptic(isPress: Boolean) {
                    val shouldTrigger =
                        when (hapticFeedbackMode) {
                            HapticFeedbackMode.NONE -> false
                            HapticFeedbackMode.PRESS -> isPress
                            HapticFeedbackMode.PRESS_RELEASE -> true
                        }
                    if (shouldTrigger) {
                        val constant =
                            if (isPress) {
                                HapticFeedbackConstants.VIRTUAL_KEY
                            } else {
                                HapticFeedbackConstants.VIRTUAL_KEY_RELEASE
                            }
                        view.performHapticFeedback(constant)
                    }
                }

                fun recomputeInputs(activePointers: Map<PointerId, Offset>) {
                    val activeButtonNames = HashSet<String>()
                    val activeHotkeys = HashSet<String>()
                    val nextPressed = HashSet<Int>()
                    var leftAxis: Offset? = null
                    var rightAxis: Offset? = null

                    val nextMovable = HashMap<Int, Offset>()

                    activePointers.forEach { (pointerId, pos) ->
                        val prevHeld = pointerHits[pointerId].orEmpty()
                        val matched = findMatchingDescriptors(geometries, pos, prevHeld)
                        if (matched.isNotEmpty()) {
                            pointerHits[pointerId] = matched.mapTo(HashSet()) { it.descriptor.index }
                        } else {
                            pointerHits.remove(pointerId)
                        }

                        matched.forEach { geom ->
                            val desc = geom.descriptor
                            nextPressed.add(desc.index)
                            when (val action = desc.action) {
                                is OverlayInputAction.Buttons -> {
                                    activeButtonNames.addAll(action.names)
                                }
                                is OverlayInputAction.DpadArea -> {
                                    activeButtonNames.addAll(resolveDpadAreaButtons(geom, pos))
                                    if (desc.movable) {
                                        nextMovable[desc.index] = computeClampedOffset(geom, pos)
                                    }
                                }
                                is OverlayInputAction.AbxyArea -> {
                                    activeButtonNames.addAll(resolveAbxyAreaButtons(geom, pos))
                                }
                                is OverlayInputAction.AnalogLeft -> {
                                    analogLeftPointer[pointerId] = geom
                                    val axis = computeAnalogAxes(geom, pos)
                                    leftAxis = axis
                                    if (desc.movable) {
                                        nextMovable[desc.index] = computeClampedOffset(geom, pos)
                                    }
                                }
                                is OverlayInputAction.AnalogRight -> {
                                    analogRightPointer[pointerId] = geom
                                    val axis = computeAnalogAxes(geom, pos)
                                    rightAxis = axis
                                    if (desc.movable) {
                                        nextMovable[desc.index] = computeClampedOffset(geom, pos)
                                    }
                                }
                                is OverlayInputAction.Hotkey -> {
                                    activeHotkeys.add(action.name)
                                }
                                is OverlayInputAction.OverlayNext -> {
                                    hasPendingOverlayNext = true
                                    pendingOverlayNextTarget = action.targetName
                                }
                                is OverlayInputAction.None -> Unit
                            }
                        }

                        analogLeftPointer[pointerId]?.let { geom ->
                            if (leftAxis == null) {
                                nextPressed.add(geom.descriptor.index)
                                leftAxis = computeAnalogAxes(geom, pos)
                                if (geom.descriptor.movable) {
                                    nextMovable[geom.descriptor.index] = computeClampedOffset(geom, pos)
                                }
                            }
                        }
                        analogRightPointer[pointerId]?.let { geom ->
                            if (rightAxis == null) {
                                nextPressed.add(geom.descriptor.index)
                                rightAxis = computeAnalogAxes(geom, pos)
                                if (geom.descriptor.movable) {
                                    nextMovable[geom.descriptor.index] = computeClampedOffset(geom, pos)
                                }
                            }
                        }
                    }

                    val stalePointers =
                        (pointerHits.keys + analogLeftPointer.keys + analogRightPointer.keys)
                            .filter { it !in activePointers }
                    stalePointers.forEach { id ->
                        pointerHits.remove(id)
                        analogLeftPointer.remove(id)
                        analogRightPointer.remove(id)
                    }

                    val previouslyPressed = pressedDescriptors.keys.toSet()
                    val newlyPressed = nextPressed - previouslyPressed
                    val newlyReleased = previouslyPressed - nextPressed
                    if (newlyPressed.isNotEmpty()) performHaptic(true)
                    if (newlyReleased.isNotEmpty()) performHaptic(false)

                    val visualChanged =
                        newlyPressed.isNotEmpty() ||
                            newlyReleased.isNotEmpty() ||
                            nextMovable != movableOffsets

                    if (visualChanged) {
                        pressedDescriptors.clear()
                        nextPressed.forEach { pressedDescriptors[it] = true }
                        movableOffsets.clear()
                        movableOffsets.putAll(nextMovable)
                        visualRevision++
                    }

                    inputBridge.updateButtonsForSource("overlay", activeButtonNames)

                    if (leftAxis != null) {
                        inputBridge.updateAnalogLeft(leftAxis!!.x, leftAxis!!.y, true)
                    } else {
                        inputBridge.updateAnalogLeft(0f, 0f, false)
                    }
                    if (rightAxis != null) {
                        inputBridge.updateAnalogRight(rightAxis!!.x, rightAxis!!.y, true)
                    } else {
                        inputBridge.updateAnalogRight(0f, 0f, false)
                    }

                    inputBridge.updateHotkeys(activeHotkeys)
                }

                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        ensureGeometries()
                        val previouslyOwned = pointerHits.keys + analogLeftPointer.keys + analogRightPointer.keys
                        val activePointers = HashMap<PointerId, Offset>()
                        event.changes.forEach { change ->
                            if (change.pressed) {
                                activePointers[change.id] = change.position
                            }
                        }

                        val hadPendingNext = hasPendingOverlayNext
                        val savedNextTarget = pendingOverlayNextTarget
                        hasPendingOverlayNext = false
                        pendingOverlayNextTarget = null

                        recomputeInputs(activePointers)

                        event.changes.forEach { change ->
                            val isOwnedNow = !pointerHits[change.id].isNullOrEmpty() ||
                                change.id in analogLeftPointer ||
                                change.id in analogRightPointer
                            if (isOwnedNow || change.id in previouslyOwned) {
                                change.consume()
                            }
                        }

                        if (hadPendingNext && !hasPendingOverlayNext && config.pages.size > 1) {
                            val targetIdx =
                                config.findPageIndexByName(savedNextTarget)
                                    ?: ((page.index + 1) % config.pages.size)
                            if (targetIdx != page.index) {
                                inputBridge.releaseAll()
                                onPageSelected(targetIdx)
                            }
                        }
                    }
                }
            }
        } else {
            Modifier
        }

    val rawAlpha = if (isEffectLayer) settings.effectOpacity else settings.opacity
    val baseAlpha = rawAlpha.coerceIn(OverlaySettings.MIN_OPACITY, OverlaySettings.MAX_OPACITY)
    val layerModifier =
        if (baseAlpha < 0.999f) {
            Modifier.graphicsLayer {
                alpha = baseAlpha
                compositingStrategy = CompositingStrategy.Offscreen
            }
        } else {
            Modifier
        }

    Canvas(modifier = modifier.fillMaxSize().then(layerModifier).then(touchModifier)) {
        val currentRevision = visualRevision
        if (currentRevision < 0) return@Canvas
        val bitmaps = loadedBitmaps ?: return@Canvas
        val canvasW = size.width.coerceAtLeast(1f)
        val canvasH = size.height.coerceAtLeast(1f)

        if (isEffectLayer) {
            val targetRect =
                viewportRectPx?.takeIf { it.width > 1f && it.height > 1f }
                    ?: computeSafeCanvasRect(canvasW, canvasH, cutoutInsets)
            val filterQuality =
                if (bitmaps.backgroundHasFineScanlines || bitmaps.backgroundIsTileablePattern) {
                    FilterQuality.None
                } else {
                    FilterQuality.Medium
                }
            bitmaps.background?.let { bgBitmap ->
                if (bitmaps.backgroundIsTileablePattern && bgBitmap.width >= 32 && bgBitmap.height >= 32) {
                    drawTiledEffectBitmap(
                        bitmap = bgBitmap,
                        targetRect = targetRect,
                        filterQuality = filterQuality,
                    )
                } else {
                    clipRect(targetRect.left, targetRect.top, targetRect.right, targetRect.bottom) {
                        drawBitmapIntoRect(
                            bitmap = bgBitmap,
                            rect = targetRect,
                            alpha = 1f,
                            filterQuality = filterQuality,
                        )
                    }
                }
            }
            if (bitmaps.descriptorBitmaps.isNotEmpty()) {
                clipRect(targetRect.left, targetRect.top, targetRect.right, targetRect.bottom) {
                    computeDescriptorGeometries(page, targetRect).forEach { geom ->
                        val descBitmap = bitmaps.descriptorBitmaps[geom.descriptor.index] ?: return@forEach
                        val descRect =
                            Rect(
                                left = geom.centerX - geom.halfW,
                                top = geom.centerY - geom.halfH,
                                right = geom.centerX + geom.halfW,
                                bottom = geom.centerY + geom.halfH,
                            )
                        drawBitmapIntoRect(
                            bitmap = descBitmap,
                            rect = descRect,
                            alpha = 1f,
                            filterQuality = FilterQuality.Medium,
                        )
                    }
                }
            }
            return@Canvas
        }

        val pageRect = computePageRectPx(page, canvasW, canvasH, viewportRectPx, settings.scale, cutoutInsets)
        val bgFilterQuality =
            if (bitmaps.backgroundHasFineScanlines) {
                FilterQuality.None
            } else {
                FilterQuality.Medium
            }

        bitmaps.background?.let { bgBitmap ->
            drawBitmapIntoRect(
                bitmap = bgBitmap,
                rect = pageRect,
                alpha = 1f,
                filterQuality = bgFilterQuality,
            )
        }

        val geometries = computeDescriptorGeometries(page, pageRect)
        geometries.forEach { geom ->
            val desc = geom.descriptor
            val isPressed = pressedDescriptors[desc.index] == true
            val shift = movableOffsets[desc.index] ?: Offset.Zero
            val descRect =
                Rect(
                    left = geom.centerX - geom.halfW + shift.x,
                    top = geom.centerY - geom.halfH + shift.y,
                    right = geom.centerX + geom.halfW + shift.x,
                    bottom = geom.centerY + geom.halfH + shift.y,
                )
            val effectiveAlpha =
                if (isPressed) {
                    desc.alphaMod.coerceIn(0f, 3f)
                } else {
                    1f
                }
            val descBitmap = bitmaps.descriptorBitmaps[desc.index]
            if (descBitmap != null) {
                drawBitmapIntoRect(
                    bitmap = descBitmap,
                    rect = descRect,
                    alpha = effectiveAlpha,
                    filterQuality = FilterQuality.Medium,
                )
            } else if (isPressed && desc.isInteractive && desc.alphaMod != 1f) {
                val highlightAlpha = 0.22f
                if (desc.shape == OverlayHitboxShape.RADIAL) {
                    drawCircle(
                        color = Color.White.copy(alpha = highlightAlpha),
                        radius = minOf(geom.halfW, geom.halfH),
                        center = Offset(geom.centerX + shift.x, geom.centerY + shift.y),
                    )
                } else {
                    drawRect(
                        color = Color.White.copy(alpha = highlightAlpha),
                        topLeft = Offset(descRect.left, descRect.top),
                        size = descRect.size,
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawTiledEffectBitmap(
    bitmap: ImageBitmap,
    targetRect: Rect,
    filterQuality: FilterQuality,
) {
    val startLeft = targetRect.left.roundToInt()
    val startTop = targetRect.top.roundToInt()
    val targetWidthPx = targetRect.width.roundToInt().coerceAtLeast(1)
    val targetHeightPx = targetRect.height.roundToInt().coerceAtLeast(1)

    val ratio = minOf(targetRect.width / bitmap.width.toFloat(), targetRect.height / bitmap.height.toFloat())
    val integerScale = max(1, ratio.roundToInt()).coerceAtMost(4)
    val tileW = (bitmap.width * integerScale).coerceAtLeast(32)
    val tileH = (bitmap.height * integerScale).coerceAtLeast(32)
    val srcSize = IntSize(bitmap.width, bitmap.height)
    val dstSize = IntSize(tileW, tileH)

    clipRect(
        left = targetRect.left,
        top = targetRect.top,
        right = targetRect.right,
        bottom = targetRect.bottom,
    ) {
        var y = 0
        while (y < targetHeightPx) {
            var x = 0
            while (x < targetWidthPx) {
                drawImage(
                    image = bitmap,
                    srcOffset = IntOffset.Zero,
                    srcSize = srcSize,
                    dstOffset = IntOffset(startLeft + x, startTop + y),
                    dstSize = dstSize,
                    alpha = 1f,
                    filterQuality = filterQuality,
                )
                x += tileW
            }
            y += tileH
        }
    }
}

private fun DrawScope.drawBitmapIntoRect(
    bitmap: ImageBitmap,
    rect: Rect,
    alpha: Float,
    filterQuality: FilterQuality = FilterQuality.Medium,
) {
    val dstLeft = rect.left.roundToInt()
    val dstTop = rect.top.roundToInt()
    val dstWidth = rect.width.roundToInt().coerceAtLeast(1)
    val dstHeight = rect.height.roundToInt().coerceAtLeast(1)
    val drawAlpha = alpha.coerceIn(0f, 1f)
    val colorFilter =
        if (alpha > 1.01f) {
            ColorFilter.colorMatrix(
                ColorMatrix().apply {
                    set(3, 3, alpha.coerceAtMost(3f))
                },
            )
        } else {
            null
        }
    drawImage(
        image = bitmap,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(bitmap.width, bitmap.height),
        dstOffset = IntOffset(dstLeft, dstTop),
        dstSize = IntSize(dstWidth, dstHeight),
        alpha = drawAlpha,
        colorFilter = colorFilter,
        filterQuality = filterQuality,
    )
}

private fun computeSafeCanvasRect(
    canvasW: Float,
    canvasH: Float,
    cutoutInsets: DisplayCutoutInsetsPx,
): Rect {
    val safeLeft = cutoutInsets.left.coerceIn(0f, canvasW * 0.25f)
    val safeTop = cutoutInsets.top.coerceIn(0f, canvasH * 0.25f)
    val safeRight = (canvasW - cutoutInsets.right.coerceIn(0f, canvasW * 0.25f)).coerceAtLeast(safeLeft + 1f)
    val safeBottom = (canvasH - cutoutInsets.bottom.coerceIn(0f, canvasH * 0.25f)).coerceAtLeast(safeTop + 1f)
    return Rect(safeLeft, safeTop, safeRight, safeBottom)
}

internal fun computePageRectPx(
    page: OverlayPage,
    canvasW: Float,
    canvasH: Float,
    viewportRectPx: Rect?,
    scale: Float,
    cutoutInsets: DisplayCutoutInsetsPx = DisplayCutoutInsetsPx.Zero,
): Rect {
    val safeCanvasRect = computeSafeCanvasRect(canvasW, canvasH, cutoutInsets)
    val baseRect =
        if (page.fullScreen || viewportRectPx == null || viewportRectPx.width <= 1f || viewportRectPx.height <= 1f) {
            safeCanvasRect
        } else {
            val clampedLeft = maxOf(viewportRectPx.left, safeCanvasRect.left)
            val clampedTop = maxOf(viewportRectPx.top, safeCanvasRect.top)
            val clampedRight = minOf(viewportRectPx.right, safeCanvasRect.right)
            val clampedBottom = minOf(viewportRectPx.bottom, safeCanvasRect.bottom)
            if (clampedRight - clampedLeft > 1f && clampedBottom - clampedTop > 1f) {
                Rect(clampedLeft, clampedTop, clampedRight, clampedBottom)
            } else {
                viewportRectPx
            }
        }

    val subLeft = baseRect.left + page.rect.left * baseRect.width
    val subTop = baseRect.top + page.rect.top * baseRect.height
    val subW = page.rect.width * baseRect.width
    val subH = page.rect.height * baseRect.height
    var fittedRect = Rect(subLeft, subTop, subLeft + subW, subTop + subH)

    val isBezel = !page.hasInteractiveInputs
    val isPortraitCanvas = canvasH > canvasW
    val bgAspect = page.backgroundAspectRatio
    val isOrientationMismatch =
        isBezel &&
            bgAspect != null &&
            ((isPortraitCanvas && bgAspect > 1.05f) || (!isPortraitCanvas && bgAspect < 0.95f))
    val targetAspect =
        page.aspectRatio
            ?: if (isOrientationMismatch) bgAspect else null

    if (page.autoScale && targetAspect != null && targetAspect > 0.05f && fittedRect.width > 1f && fittedRect.height > 1f) {
        val isLandscapeBezel = isBezel && targetAspect > 1.05f
        val currentAspect = fittedRect.width / fittedRect.height
        val aspectTolerance = if (isPortraitCanvas && page.fullScreen && cutoutInsets.top > 0f) 1.07f else 1.01f
        if (currentAspect > targetAspect * aspectTolerance) {
            val newW = fittedRect.height * targetAspect
            val dx = (fittedRect.width - newW) * 0.5f
            fittedRect = Rect(fittedRect.left + dx, fittedRect.top, fittedRect.left + dx + newW, fittedRect.bottom)
        } else if (currentAspect < targetAspect / aspectTolerance) {
            val newH = fittedRect.width / targetAspect
            val top =
                if (isPortraitCanvas && page.fullScreen && (isLandscapeBezel || isBezel)) {
                    fittedRect.top
                } else {
                    fittedRect.top + (fittedRect.height - newH) * 0.5f
                }
            fittedRect = Rect(fittedRect.left, top, fittedRect.right, top + newH)
        }
    }

    val clampedScale = scale.coerceIn(OverlaySettings.MIN_SCALE, OverlaySettings.MAX_SCALE)
    if (clampedScale != 1f) {
        val cx = (fittedRect.left + fittedRect.right) * 0.5f
        val cy = (fittedRect.top + fittedRect.bottom) * 0.5f
        val halfW = fittedRect.width * 0.5f * clampedScale
        val halfH = fittedRect.height * 0.5f * clampedScale
        fittedRect = Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
    }

    return fittedRect
}

private fun computeDescriptorGeometries(
    page: OverlayPage,
    pageRect: Rect,
): List<DescriptorGeometry> {
    val pageW = pageRect.width.coerceAtLeast(1f)
    val pageH = pageRect.height.coerceAtLeast(1f)
    return page.descriptors.map { desc ->
        val cx = pageRect.left + desc.x * pageW
        val cy = pageRect.top + desc.y * pageH
        val halfW = desc.rangeX * desc.pct * pageW
        val halfH = desc.rangeY * desc.pct * pageH
        DescriptorGeometry(
            descriptor = desc,
            centerX = cx,
            centerY = cy,
            halfW = halfW,
            halfH = halfH,
            hitLeft = cx - halfW * desc.reachLeft,
            hitTop = cy - halfH * desc.reachUp,
            hitRight = cx + halfW * desc.reachRight,
            hitBottom = cy + halfH * desc.reachDown,
        )
    }
}

private fun isPointInsideDescriptor(
    geom: DescriptorGeometry,
    point: Offset,
    held: Boolean,
): Boolean {
    val desc = geom.descriptor
    if (!desc.isInteractive) return false
    val mod = if (held) desc.rangeMod else 1f
    if (desc.shape == OverlayHitboxShape.RADIAL) {
        val rx = max(1f, ((geom.hitRight - geom.hitLeft) * 0.5f) * mod)
        val ry = max(1f, ((geom.hitBottom - geom.hitTop) * 0.5f) * mod)
        val hitCx = (geom.hitLeft + geom.hitRight) * 0.5f
        val hitCy = (geom.hitTop + geom.hitBottom) * 0.5f
        val dx = (point.x - hitCx) / rx
        val dy = (point.y - hitCy) / ry
        return (dx * dx + dy * dy) <= 1f
    } else {
        val hitCx = (geom.hitLeft + geom.hitRight) * 0.5f
        val hitCy = (geom.hitTop + geom.hitBottom) * 0.5f
        val halfW = ((geom.hitRight - geom.hitLeft) * 0.5f) * mod
        val halfH = ((geom.hitBottom - geom.hitTop) * 0.5f) * mod
        return point.x >= hitCx - halfW &&
            point.x <= hitCx + halfW &&
            point.y >= hitCy - halfH &&
            point.y <= hitCy + halfH
    }
}

private fun findMatchingDescriptors(
    geometries: List<DescriptorGeometry>,
    point: Offset,
    prevHeldIndices: Set<Int>,
): List<DescriptorGeometry> {
    val matches = ArrayList<DescriptorGeometry>(2)
    for (geom in geometries) {
        val idx = geom.descriptor.index
        val wasHeld = idx in prevHeldIndices
        if (isPointInsideDescriptor(geom, point, held = wasHeld)) {
            if (geom.descriptor.exclusive || (wasHeld && geom.descriptor.rangeModExclusive)) {
                return listOf(geom)
            }
            matches.add(geom)
        }
    }
    return matches
}

private fun resolveDpadAreaButtons(
    geom: DescriptorGeometry,
    point: Offset,
): Set<String> {
    val dx = (point.x - geom.centerX) / geom.halfW.coerceAtLeast(1f)
    val dy = (point.y - geom.centerY) / geom.halfH.coerceAtLeast(1f)
    val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
    if (dist < 0.18f) return emptySet()

    val angleDeg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).let { if (it < 0.0) it + 360.0 else it }
    return when {
        angleDeg < 22.5 || angleDeg >= 337.5 -> setOf("right")
        angleDeg < 67.5 -> setOf("right", "down")
        angleDeg < 112.5 -> setOf("down")
        angleDeg < 157.5 -> setOf("down", "left")
        angleDeg < 202.5 -> setOf("left")
        angleDeg < 247.5 -> setOf("left", "up")
        angleDeg < 292.5 -> setOf("up")
        else -> setOf("up", "right")
    }
}

private fun resolveAbxyAreaButtons(
    geom: DescriptorGeometry,
    point: Offset,
): Set<String> {
    val dx = (point.x - geom.centerX) / geom.halfW.coerceAtLeast(1f)
    val dy = (point.y - geom.centerY) / geom.halfH.coerceAtLeast(1f)
    val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
    if (dist < 0.15f) return emptySet()

    val angleDeg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).let { if (it < 0.0) it + 360.0 else it }
    return when {
        angleDeg < 22.5 || angleDeg >= 337.5 -> setOf("a")
        angleDeg < 67.5 -> setOf("a", "b")
        angleDeg < 112.5 -> setOf("b")
        angleDeg < 157.5 -> setOf("b", "y")
        angleDeg < 202.5 -> setOf("y")
        angleDeg < 247.5 -> setOf("y", "x")
        angleDeg < 292.5 -> setOf("x")
        else -> setOf("x", "a")
    }
}

private fun computeAnalogAxes(
    geom: DescriptorGeometry,
    point: Offset,
): Offset {
    val nx = (point.x - geom.centerX) / geom.halfW.coerceAtLeast(1f)
    val ny = (point.y - geom.centerY) / geom.halfH.coerceAtLeast(1f)
    val len = hypot(nx.toDouble(), ny.toDouble()).toFloat()
    if (len < 0.08f) return Offset.Zero
    return if (len > 1f) {
        Offset(nx / len, ny / len)
    } else {
        Offset(nx, ny)
    }
}

private fun computeClampedOffset(
    geom: DescriptorGeometry,
    point: Offset,
): Offset {
    val dx = point.x - geom.centerX
    val dy = point.y - geom.centerY
    val maxX = geom.halfW * 0.45f
    val maxY = geom.halfH * 0.45f
    val nx = dx / maxX.coerceAtLeast(1f)
    val ny = dy / maxY.coerceAtLeast(1f)
    val len = hypot(nx.toDouble(), ny.toDouble()).toFloat()
    return if (len > 1f) {
        Offset(dx / len, dy / len)
    } else {
        Offset(dx, dy)
    }
}

private fun inspectBitmapFeatures(
    bitmap: Bitmap,
    checkTileable: Boolean,
): Pair<Boolean, Boolean> {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 8 || h < 8) return false to false

    val stripLen = minOf(64, h)
    val yStart = ((h - stripLen) / 2).coerceAtLeast(0)
    var hasFineScanlines = false
    for (sampleX in intArrayOf(w / 4, w / 2, (3 * w) / 4)) {
        val x = sampleX.coerceIn(0, w - 1)
        var transitions = 0
        var prevAlpha = (bitmap.getPixel(x, yStart) ushr 24) and 0xFF
        for (y in (yStart + 1) until (yStart + stripLen)) {
            val a = (bitmap.getPixel(x, y) ushr 24) and 0xFF
            if (abs(a - prevAlpha) >= 36) {
                transitions++
            }
            prevAlpha = a
        }
        if (transitions >= 8) {
            hasFineScanlines = true
            break
        }
    }

    var isTileable = false
    if (checkTileable && w in 32..256 && h in 32..256) {
        val patch = 16
        val blockOffsets =
            arrayOf(
                0 to 0,
                w - patch to 0,
                0 to h - patch,
                w - patch to h - patch,
                (w - patch) / 2 to (h - patch) / 2,
            )
        var minAlpha = 255f
        var maxAlpha = 0f
        var minLuma = 255f
        var maxLuma = 0f
        val blockPixels = IntArray(patch * patch)
        for ((bx, by) in blockOffsets) {
            bitmap.getPixels(blockPixels, 0, patch, bx, by, patch, patch)
            var aSum = 0L
            var lSum = 0L
            for (px in blockPixels) {
                val a = (px ushr 24) and 0xFF
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                aSum += a
                lSum += (r + g + b) / 3
            }
            val avgA = aSum.toFloat() / blockPixels.size
            val avgL = lSum.toFloat() / blockPixels.size
            minAlpha = minOf(minAlpha, avgA)
            maxAlpha = maxOf(maxAlpha, avgA)
            minLuma = minOf(minLuma, avgL)
            maxLuma = maxOf(maxLuma, avgL)
        }
        isTileable = (maxAlpha - minAlpha) <= 18f && (maxLuma - minLuma) <= 22f
    }

    return hasFineScanlines to isTileable
}

private suspend fun loadPageBitmaps(page: OverlayPage): LoadedOverlayBitmaps =
    withContext(Dispatchers.IO) {
        val rawBg = page.backgroundImageFile?.let { decodeSampledBitmap(it, 2560) }
        val (hasFineScanlines, isTileable) =
            if (rawBg != null) {
                inspectBitmapFeatures(rawBg, checkTileable = !page.hasInteractiveInputs)
            } else {
                false to false
            }
        val bg = rawBg?.asImageBitmap()

        val descMap = HashMap<Int, ImageBitmap>()
        val fileCache = HashMap<String, ImageBitmap?>()
        page.descriptors.forEach { desc ->
            val file = desc.overlayImageFile ?: return@forEach
            val path = file.absolutePath
            val cached =
                if (fileCache.containsKey(path)) {
                    fileCache[path]
                } else {
                    val decoded = decodeSampledBitmap(file, 1024)?.asImageBitmap()
                    fileCache[path] = decoded
                    decoded
                }
            if (cached != null) {
                descMap[desc.index] = cached
            }
        }
        LoadedOverlayBitmaps(
            background = bg,
            backgroundHasFineScanlines = hasFineScanlines,
            backgroundIsTileablePattern = isTileable,
            descriptorBitmaps = descMap,
        )
    }

private fun decodeSampledBitmap(
    file: File,
    maxDimension: Int,
): Bitmap? {
    if (!file.exists() || !file.isFile) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= maxDimension ||
            bounds.outHeight / (sampleSize * 2) >= maxDimension
        ) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }.onFailure {
        Timber.w(it, "Failed decoding overlay bitmap: %s", file.name)
    }.getOrNull()
}

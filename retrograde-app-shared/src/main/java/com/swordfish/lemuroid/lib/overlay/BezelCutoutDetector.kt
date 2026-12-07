package com.swordfish.lemuroid.lib.overlay

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt

object BezelCutoutDetector {
    private const val MAX_GRID_DIMENSION = 256
    private const val MAX_DECODE_DIMENSION = 2048
    private const val STRICT_TRANSPARENT_ALPHA = 24
    private const val WINDOW_ALPHA_THRESHOLD = 180

    data class ImageAnalysis(
        val isFrameBezel: Boolean,
        val cutout: NormalizedRect?,
    )

    private data class CacheKey(
        val path: String,
        val lastModified: Long,
        val length: Long,
    )

    private data class AnalysisCacheEntry(
        val analysis: ImageAnalysis?,
    )

    private sealed interface CacheEntry {
        data object None : CacheEntry

        data class Found(val rect: NormalizedRect) : CacheEntry
    }

    private val analysisCache = ConcurrentHashMap<CacheKey, AnalysisCacheEntry>()
    private val compositeCache = ConcurrentHashMap<CacheKey, CacheEntry>()

    fun analyzeImageFile(imageFile: File): ImageAnalysis? {
        if (!imageFile.exists() || !imageFile.isFile) return null
        val key = CacheKey(imageFile.absolutePath, imageFile.lastModified(), imageFile.length())
        analysisCache[key]?.let { return it.analysis }
        val result = runCatching { scanImageFile(imageFile) }.getOrNull()
        analysisCache[key] = AnalysisCacheEntry(result)
        return result
    }

    fun analyzePage(page: OverlayPage): ImageAnalysis {
        if (page.hasInteractiveInputs) {
            val cutout = detectPageCutout(page)
            return ImageAnalysis(isFrameBezel = cutout != null, cutout = cutout)
        }
        page.backgroundImageFile?.let { bg ->
            return analyzeImageFile(bg) ?: ImageAnalysis(isFrameBezel = false, cutout = null)
        }
        val cutout = detectPageCutout(page)
        return ImageAnalysis(isFrameBezel = cutout != null, cutout = cutout)
    }

    fun detectCutout(imageFile: File): NormalizedRect? {
        return analyzeImageFile(imageFile)?.cutout
    }

    fun detectPageCutout(page: OverlayPage): NormalizedRect? {
        page.backgroundImageFile?.let { bg ->
            return detectCutout(bg)
        }
        val decorativeLayers =
            page.descriptors.filter { desc ->
                desc.action is OverlayInputAction.None && desc.overlayImageFile != null
            }
        if (decorativeLayers.isEmpty()) return null

        val keySignature =
            buildString {
                append("composite:")
                append(page.aspectRatio ?: 1f)
                decorativeLayers.forEach { d ->
                    val f = d.overlayImageFile!!
                    append('|').append(f.absolutePath).append(':').append(f.lastModified())
                        .append(':').append(d.x).append(',').append(d.y)
                        .append(',').append(d.rangeX).append(',').append(d.rangeY)
                }
            }
        val key = CacheKey(keySignature, decorativeLayers.size.toLong(), 0L)
        compositeCache[key]?.let { entry ->
            return (entry as? CacheEntry.Found)?.rect
        }

        val detected = runCatching { scanCompositeDescriptors(page, decorativeLayers) }.getOrNull()
        compositeCache[key] = if (detected != null) CacheEntry.Found(detected) else CacheEntry.None
        return detected
    }

    fun clearCache() {
        analysisCache.clear()
        compositeCache.clear()
    }

    private fun scanCompositeDescriptors(
        page: OverlayPage,
        layers: List<OverlayDescriptor>,
    ): NormalizedRect? {
        val aspect = page.aspectRatio?.takeIf { it > 0.1f && it < 10f } ?: 1f
        val canvasW: Int
        val canvasH: Int
        if (aspect >= 1f) {
            canvasW = MAX_GRID_DIMENSION
            canvasH = (MAX_GRID_DIMENSION / aspect).roundToInt().coerceIn(32, MAX_GRID_DIMENSION)
        } else {
            canvasH = MAX_GRID_DIMENSION
            canvasW = (MAX_GRID_DIMENSION * aspect).roundToInt().coerceIn(32, MAX_GRID_DIMENSION)
        }

        val composite = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(composite)
        try {
            val bitmapCache = HashMap<String, Bitmap?>()
            try {
                layers.forEach { desc ->
                    val file = desc.overlayImageFile ?: return@forEach
                    val path = file.absolutePath
                    val bmp =
                        if (bitmapCache.containsKey(path)) {
                            bitmapCache[path]
                        } else {
                            val decoded = decodeSampledBitmap(file, MAX_GRID_DIMENSION)
                            bitmapCache[path] = decoded
                            decoded
                        }
                    if (bmp != null) {
                        val halfW = desc.rangeX * desc.pct * canvasW
                        val halfH = desc.rangeY * desc.pct * canvasH
                        val cx = desc.x * canvasW
                        val cy = desc.y * canvasH
                        val dst = RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
                        canvas.drawBitmap(bmp, null, dst, null)
                    }
                }
            } finally {
                bitmapCache.values.forEach { it?.recycle() }
            }

            val pixels = IntArray(canvasW * canvasH)
            composite.getPixels(pixels, 0, canvasW, 0, 0, canvasW, canvasH)
            val alphas = IntArray(pixels.size) { index -> (pixels[index] ushr 24) and 0xFF }
            val opaqueCount = alphas.count { it >= STRICT_TRANSPARENT_ALPHA }
            if (opaqueCount < (alphas.size * 0.25f).toInt()) {
                return null
            }
            return findBestInteriorCutout(
                avgAlphas = alphas,
                width = canvasW,
                height = canvasH,
                maxTouchedOuterEdges = 1,
                allowSemiTransparentFallback = false,
            )
        } finally {
            composite.recycle()
        }
    }

    private fun decodeSampledBitmap(
        imageFile: File,
        maxDim: Int,
    ): Bitmap? {
        if (!imageFile.exists() || !imageFile.isFile) return null
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(imageFile.absolutePath, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var sampleSize = 1
        while (boundsOpts.outWidth / sampleSize > maxDim ||
            boundsOpts.outHeight / sampleSize > maxDim
        ) {
            sampleSize *= 2
        }
        val decodeOpts =
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        return BitmapFactory.decodeFile(imageFile.absolutePath, decodeOpts)
    }

    private fun scanImageFile(imageFile: File): ImageAnalysis? {
        val bitmap = decodeSampledBitmap(imageFile, MAX_DECODE_DIMENSION) ?: return null
        try {
            val width = bitmap.width
            val height = bitmap.height
            if (width < 8 || height < 8) return null

            val gridW: Int
            val gridH: Int
            if (width >= height) {
                gridW = minOf(width, MAX_GRID_DIMENSION)
                gridH = max(8, (gridW * height.toFloat() / width.toFloat()).roundToInt())
            } else {
                gridH = minOf(height, MAX_GRID_DIMENSION)
                gridW = max(8, (gridH * width.toFloat() / height.toFloat()).roundToInt())
            }

            val totalCells = gridW * gridH
            val alphaSums = LongArray(totalCells)
            val counts = IntArray(totalCells)
            val rowPixels = IntArray(width)
            val xMap = IntArray(width) { x -> ((x * gridW) / width).coerceIn(0, gridW - 1) }

            for (y in 0 until height) {
                bitmap.getPixels(rowPixels, 0, width, 0, y, width, 1)
                val gy = ((y * gridH) / height).coerceIn(0, gridH - 1)
                val rowBase = gy * gridW
                for (x in 0 until width) {
                    val cell = rowBase + xMap[x]
                    alphaSums[cell] += ((rowPixels[x] ushr 24) and 0xFF).toLong()
                    counts[cell]++
                }
            }

            val avgAlphas =
                IntArray(totalCells) { i ->
                    val c = counts[i]
                    if (c > 0) (alphaSums[i] / c).toInt() else 255
                }

            return analyzeAlphaGrid(avgAlphas, gridW, gridH)
        } finally {
            bitmap.recycle()
        }
    }

    internal fun analyzeAlphaGrid(
        avgAlphas: IntArray,
        width: Int,
        height: Int,
    ): ImageAnalysis {
        if (hasEnclosingOpaqueFrame(avgAlphas, width, height)) {
            val cutout =
                findBestInteriorCutout(
                    avgAlphas = avgAlphas,
                    width = width,
                    height = height,
                    maxTouchedOuterEdges = 2,
                    allowSemiTransparentFallback = true,
                )
            return ImageAnalysis(isFrameBezel = true, cutout = cutout)
        }

        val enclosedCutout =
            findBestInteriorCutout(
                avgAlphas = avgAlphas,
                width = width,
                height = height,
                maxTouchedOuterEdges = 0,
                allowSemiTransparentFallback = false,
            )
        if (enclosedCutout != null && isCutoutSurroundedByOpaqueFrame(avgAlphas, width, height, enclosedCutout)) {
            return ImageAnalysis(isFrameBezel = true, cutout = enclosedCutout)
        }

        return ImageAnalysis(isFrameBezel = false, cutout = null)
    }

    private fun regionAvgAlpha(
        avgAlphas: IntArray,
        width: Int,
        xStart: Int,
        yStart: Int,
        xEnd: Int,
        yEnd: Int,
    ): Float {
        var sum = 0L
        var count = 0
        for (y in yStart until yEnd) {
            val rowOff = y * width
            for (x in xStart until xEnd) {
                sum += avgAlphas[rowOff + x]
                count++
            }
        }
        return if (count > 0) sum.toFloat() / count.toFloat() else 255f
    }

    private fun isCutoutSurroundedByOpaqueFrame(
        avgAlphas: IntArray,
        width: Int,
        height: Int,
        rect: NormalizedRect,
    ): Boolean {
        val left = (rect.left * width).roundToInt().coerceIn(1, width - 2)
        val right = (rect.right * width).roundToInt().coerceIn(left + 1, width - 1)
        val top = (rect.top * height).roundToInt().coerceIn(1, height - 2)
        val bottom = (rect.bottom * height).roundToInt().coerceIn(top + 1, height - 1)

        var leftRimOpaque = 0
        var rightRimOpaque = 0
        val ySpan = (bottom - top).coerceAtLeast(1)
        for (y in top until bottom) {
            val rowOff = y * width
            if (avgAlphas[rowOff + left - 1] >= WINDOW_ALPHA_THRESHOLD) leftRimOpaque++
            if (avgAlphas[rowOff + right] >= WINDOW_ALPHA_THRESHOLD) rightRimOpaque++
        }

        var topRimOpaque = 0
        var bottomRimOpaque = 0
        val xSpan = (right - left).coerceAtLeast(1)
        val topOff = (top - 1) * width
        val bottomOff = bottom * width
        for (x in left until right) {
            if (avgAlphas[topOff + x] >= WINDOW_ALPHA_THRESHOLD) topRimOpaque++
            if (avgAlphas[bottomOff + x] >= WINDOW_ALPHA_THRESHOLD) bottomRimOpaque++
        }

        return leftRimOpaque.toFloat() / ySpan >= 0.75f &&
            rightRimOpaque.toFloat() / ySpan >= 0.75f &&
            topRimOpaque.toFloat() / xSpan >= 0.75f &&
            bottomRimOpaque.toFloat() / xSpan >= 0.75f
    }

    private fun hasEnclosingOpaqueFrame(
        avgAlphas: IntArray,
        width: Int,
        height: Int,
    ): Boolean {
        val bandW = max(2, width / 16)
        val bandH = max(2, height / 16)

        var leftOpaque = 0
        var leftTotal = 0
        var rightOpaque = 0
        var rightTotal = 0
        for (y in 0 until height) {
            val rowOff = y * width
            for (x in 0 until bandW) {
                leftTotal++
                if (avgAlphas[rowOff + x] >= WINDOW_ALPHA_THRESHOLD) leftOpaque++
            }
            for (x in (width - bandW) until width) {
                rightTotal++
                if (avgAlphas[rowOff + x] >= WINDOW_ALPHA_THRESHOLD) rightOpaque++
            }
        }

        var topOpaque = 0
        var topTotal = 0
        var bottomOpaque = 0
        var bottomTotal = 0
        for (y in 0 until bandH) {
            val rowOff = y * width
            for (x in 0 until width) {
                topTotal++
                if (avgAlphas[rowOff + x] >= WINDOW_ALPHA_THRESHOLD) topOpaque++
            }
        }
        for (y in (height - bandH) until height) {
            val rowOff = y * width
            for (x in 0 until width) {
                bottomTotal++
                if (avgAlphas[rowOff + x] >= WINDOW_ALPHA_THRESHOLD) bottomOpaque++
            }
        }

        val centerAvg =
            regionAvgAlpha(
                avgAlphas = avgAlphas,
                width = width,
                xStart = width / 3,
                yStart = height / 4,
                xEnd = (2 * width) / 3,
                yEnd = (3 * height) / 4,
            )
        val portraitUpperAvg =
            if (height > width) {
                regionAvgAlpha(
                    avgAlphas = avgAlphas,
                    width = width,
                    xStart = width / 4,
                    yStart = height / 12,
                    xEnd = (3 * width) / 4,
                    yEnd = height / 2,
                )
            } else {
                255f
            }

        val sidesOpaque =
            leftTotal > 0 && rightTotal > 0 &&
                leftOpaque.toFloat() / leftTotal > 0.75f &&
                rightOpaque.toFloat() / rightTotal > 0.75f
        val topBottomOpaque =
            topTotal > 0 && bottomTotal > 0 &&
                topOpaque.toFloat() / topTotal > 0.75f &&
                bottomOpaque.toFloat() / bottomTotal > 0.75f

        return (sidesOpaque || topBottomOpaque) && (centerAvg < 175f || portraitUpperAvg < 175f)
    }

    private fun findBestInteriorCutout(
        avgAlphas: IntArray,
        width: Int,
        height: Int,
        maxTouchedOuterEdges: Int,
        allowSemiTransparentFallback: Boolean,
    ): NormalizedRect? {
        val strictMask = BooleanArray(width * height) { i -> avgAlphas[i] < STRICT_TRANSPARENT_ALPHA }
        detectLargestInteriorRect(
            mask = strictMask,
            width = width,
            height = height,
            maxTouchedOuterEdges = maxTouchedOuterEdges,
        )?.let { return it }

        if (!allowSemiTransparentFallback) return null

        val semiMask = BooleanArray(width * height) { i -> avgAlphas[i] < WINDOW_ALPHA_THRESHOLD }
        return detectLargestInteriorRect(
            mask = semiMask,
            width = width,
            height = height,
            maxTouchedOuterEdges = maxTouchedOuterEdges,
        )
    }

    internal fun detectLargestInteriorTransparentRect(
        alphas: IntArray,
        width: Int,
        height: Int,
        maxTouchedOuterEdges: Int = 3,
    ): NormalizedRect? {
        val mask = BooleanArray(width * height) { i -> alphas[i] < STRICT_TRANSPARENT_ALPHA }
        return detectLargestInteriorRect(mask, width, height, maxTouchedOuterEdges)
    }

    private fun detectLargestInteriorRect(
        mask: BooleanArray,
        width: Int,
        height: Int,
        maxTouchedOuterEdges: Int,
    ): NormalizedRect? {
        if (width < 8 || height < 8 || mask.size < width * height) return null

        val trueCount = mask.count { it }
        val totalPixels = width * height
        if (trueCount < (totalPixels * 0.04f).toInt() || trueCount > (totalPixels * 0.96f).toInt()) {
            return null
        }

        val heights = IntArray(width)
        val stack = IntArray(width + 1)
        var bestArea = 0
        var bestLeft = 0
        var bestTop = 0
        var bestRight = 0
        var bestBottom = 0

        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                heights[x] = if (mask[rowOffset + x]) heights[x] + 1 else 0
            }

            var top = -1
            for (x in 0..width) {
                val currentHeight = if (x == width) 0 else heights[x]
                while (top >= 0 && heights[stack[top]] > currentHeight) {
                    val h = heights[stack[top--]]
                    val left = if (top < 0) 0 else stack[top] + 1
                    val right = x
                    val w = right - left
                    val area = w * h
                    if (area > bestArea) {
                        val candidateTop = y - h + 1
                        val candidateBottom = y + 1
                        var touchedEdges = 0
                        if (left == 0) touchedEdges++
                        if (candidateTop == 0) touchedEdges++
                        if (right == width) touchedEdges++
                        if (candidateBottom == height) touchedEdges++
                        if (touchedEdges <= maxTouchedOuterEdges) {
                            bestArea = area
                            bestLeft = left
                            bestTop = candidateTop
                            bestRight = right
                            bestBottom = candidateBottom
                        }
                    }
                }
                stack[++top] = x
            }
        }

        if (bestArea <= 0) return null
        var rectWidth = bestRight - bestLeft
        var rectHeight = bestBottom - bestTop
        if (rectWidth < max(4, (width * 0.15f).toInt()) || rectHeight < max(4, (height * 0.15f).toInt())) {
            return null
        }

        val expanded =
            maybeSpanStackedDualScreens(
                mask = mask,
                width = width,
                height = height,
                initLeft = bestLeft,
                initTop = bestTop,
                initRight = bestRight,
                initBottom = bestBottom,
            )
        val refined =
            expandRoundedCutoutEdges(
                mask = mask,
                width = width,
                height = height,
                initLeft = expanded[0],
                initTop = expanded[1],
                initRight = expanded[2],
                initBottom = expanded[3],
            )
        bestLeft = refined[0]
        bestTop = refined[1]
        bestRight = refined[2]
        bestBottom = refined[3]
        rectWidth = bestRight - bestLeft
        rectHeight = bestBottom - bestTop

        if (rectWidth >= (width * 0.97f).toInt() && rectHeight >= (height * 0.97f).toInt()) {
            return null
        }

        val result =
            NormalizedRect(
                left = bestLeft.toFloat() / width.toFloat(),
                top = bestTop.toFloat() / height.toFloat(),
                right = bestRight.toFloat() / width.toFloat(),
                bottom = bestBottom.toFloat() / height.toFloat(),
            )
        return result.takeIf { it.isValid() }
    }

    private fun maybeSpanStackedDualScreens(
        mask: BooleanArray,
        width: Int,
        height: Int,
        initLeft: Int,
        initTop: Int,
        initRight: Int,
        initBottom: Int,
    ): IntArray {
        val boxW = initRight - initLeft
        val boxH = initBottom - initTop
        if (boxW <= 0 || boxH >= (height * 0.50f).toInt() || boxW >= (width * 0.60f).toInt()) {
            return intArrayOf(initLeft, initTop, initRight, initBottom)
        }

        val rowTransparent =
            BooleanArray(height) { y ->
                val rowOff = y * width
                var open = 0
                for (x in initLeft until initRight) {
                    if (mask[rowOff + x]) open++
                }
                open >= (boxW * 0.80f).toInt()
            }

        var topMin = initTop
        var bottomMax = initBottom

        val maxHingeGap = max(4, (height * 0.22f).toInt())
        var gap = 0
        var y = initTop - 1
        var aboveFound = false
        var candidateTop = initTop
        while (y >= 0 && gap <= maxHingeGap) {
            if (rowTransparent[y]) {
                aboveFound = true
                candidateTop = y
                gap = 0
            } else if (!aboveFound) {
                gap++
            } else {
                break
            }
            y--
        }
        if (aboveFound && (initTop - candidateTop) >= max(4, (boxH * 0.50f).toInt())) {
            topMin = candidateTop
        }

        gap = 0
        y = initBottom
        var belowFound = false
        var candidateBottom = initBottom
        while (y < height && gap <= maxHingeGap) {
            if (rowTransparent[y]) {
                belowFound = true
                candidateBottom = y + 1
                gap = 0
            } else if (!belowFound) {
                gap++
            } else {
                break
            }
            y++
        }
        if (belowFound && (candidateBottom - initBottom) >= max(4, (boxH * 0.50f).toInt())) {
            bottomMax = candidateBottom
        }

        val spannedHeight = bottomMax - topMin
        if (spannedHeight <= boxH) {
            return intArrayOf(initLeft, initTop, initRight, initBottom)
        }
        val transparentRows = (topMin until bottomMax).count { rowTransparent[it] }
        return if (transparentRows.toFloat() / spannedHeight.toFloat() >= 0.60f) {
            intArrayOf(initLeft, topMin, initRight, bottomMax)
        } else {
            intArrayOf(initLeft, initTop, initRight, initBottom)
        }
    }

    private fun expandRoundedCutoutEdges(
        mask: BooleanArray,
        width: Int,
        height: Int,
        initLeft: Int,
        initTop: Int,
        initRight: Int,
        initBottom: Int,
    ): IntArray {
        val boxW = initRight - initLeft
        val boxH = initBottom - initTop
        if (boxW < 8 || boxH < 8) {
            return intArrayOf(initLeft, initTop, initRight, initBottom)
        }

        val bandLeft = (initLeft + (boxW * 0.20f).toInt()).coerceIn(initLeft, initRight - 1)
        val bandRight = (initRight - (boxW * 0.20f).toInt()).coerceIn(bandLeft + 1, initRight)
        val bandTop = (initTop + (boxH * 0.20f).toInt()).coerceIn(initTop, initBottom - 1)
        val bandBottom = (initBottom - (boxH * 0.20f).toInt()).coerceIn(bandTop + 1, initBottom)
        val bandW = bandRight - bandLeft
        val bandH = bandBottom - bandTop

        fun isRowOpen(y: Int): Boolean {
            val rowOff = y * width
            var open = 0
            for (x in bandLeft until bandRight) {
                if (mask[rowOff + x]) open++
            }
            return open >= (bandW * 0.85f).toInt()
        }

        fun isColOpen(x: Int): Boolean {
            var open = 0
            for (y in bandTop until bandBottom) {
                if (mask[y * width + x]) open++
            }
            return open >= (bandH * 0.85f).toInt()
        }

        val maxExpandX = max(2, (boxW * 0.08f).toInt())
        val maxExpandY = max(2, (boxH * 0.08f).toInt())
        val minLeft = if (initLeft > 0) max(1, initLeft - maxExpandX) else 0
        val minTop = if (initTop > 0) max(1, initTop - maxExpandY) else 0
        val maxRight = if (initRight < width) minOf(width - 1, initRight + maxExpandX) else width
        val maxBottom = if (initBottom < height) minOf(height - 1, initBottom + maxExpandY) else height

        var left = initLeft
        while (left > minLeft && isColOpen(left - 1)) {
            left--
        }
        var right = initRight
        while (right < maxRight && isColOpen(right)) {
            right++
        }
        var top = initTop
        while (top > minTop && isRowOpen(top - 1)) {
            top--
        }
        var bottom = initBottom
        while (bottom < maxBottom && isRowOpen(bottom)) {
            bottom++
        }

        return intArrayOf(left, top, right, bottom)
    }
}

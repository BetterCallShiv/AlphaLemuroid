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
    private const val MAX_SCAN_DIMENSION = 256
    private const val TRANSPARENT_ALPHA_THRESHOLD = 24

    private data class CacheKey(
        val path: String,
        val lastModified: Long,
        val length: Long,
    )

    private sealed interface CacheEntry {
        data object None : CacheEntry

        data class Found(val rect: NormalizedRect) : CacheEntry
    }

    private val cache = ConcurrentHashMap<CacheKey, CacheEntry>()

    fun detectCutout(imageFile: File): NormalizedRect? {
        if (!imageFile.exists() || !imageFile.isFile) return null
        val key = CacheKey(imageFile.absolutePath, imageFile.lastModified(), imageFile.length())
        cache[key]?.let { entry ->
            return (entry as? CacheEntry.Found)?.rect
        }

        val detected = runCatching { scanImageFile(imageFile) }.getOrNull()
        cache[key] = if (detected != null) CacheEntry.Found(detected) else CacheEntry.None
        return detected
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
        cache[key]?.let { entry ->
            return (entry as? CacheEntry.Found)?.rect
        }

        val detected = runCatching { scanCompositeDescriptors(page, decorativeLayers) }.getOrNull()
        cache[key] = if (detected != null) CacheEntry.Found(detected) else CacheEntry.None
        return detected
    }

    fun clearCache() {
        cache.clear()
    }

    private fun scanCompositeDescriptors(
        page: OverlayPage,
        layers: List<OverlayDescriptor>,
    ): NormalizedRect? {
        val aspect = page.aspectRatio?.takeIf { it > 0.1f && it < 10f } ?: 1f
        val canvasW: Int
        val canvasH: Int
        if (aspect >= 1f) {
            canvasW = MAX_SCAN_DIMENSION
            canvasH = (MAX_SCAN_DIMENSION / aspect).roundToInt().coerceIn(32, MAX_SCAN_DIMENSION)
        } else {
            canvasH = MAX_SCAN_DIMENSION
            canvasW = (MAX_SCAN_DIMENSION * aspect).roundToInt().coerceIn(32, MAX_SCAN_DIMENSION)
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
                            val decoded = decodeSampledBitmap(file, MAX_SCAN_DIMENSION)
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
            val opaqueCount = alphas.count { it >= TRANSPARENT_ALPHA_THRESHOLD }
            if (opaqueCount < (alphas.size * 0.25f).toInt()) {
                return null
            }
            return detectLargestInteriorTransparentRect(
                alphas = alphas,
                width = canvasW,
                height = canvasH,
                maxTouchedOuterEdges = 1,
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
        while (boundsOpts.outWidth / (sampleSize * 2) >= maxDim ||
            boundsOpts.outHeight / (sampleSize * 2) >= maxDim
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

    private fun scanImageFile(imageFile: File): NormalizedRect? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(imageFile.absolutePath, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var sampleSize = 1
        while (boundsOpts.outWidth / (sampleSize * 2) >= MAX_SCAN_DIMENSION ||
            boundsOpts.outHeight / (sampleSize * 2) >= MAX_SCAN_DIMENSION
        ) {
            sampleSize *= 2
        }

        val decodeOpts =
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath, decodeOpts) ?: return null
        try {
            val width = bitmap.width
            val height = bitmap.height
            if (width < 8 || height < 8) return null
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            val alphas = IntArray(pixels.size) { index -> (pixels[index] ushr 24) and 0xFF }
            return detectLargestInteriorTransparentRect(alphas, width, height)
        } finally {
            bitmap.recycle()
        }
    }

    internal fun detectLargestInteriorTransparentRect(
        alphas: IntArray,
        width: Int,
        height: Int,
        maxTouchedOuterEdges: Int = 3,
    ): NormalizedRect? {
        if (width < 8 || height < 8 || alphas.size < width * height) return null

        val isTransparent = BooleanArray(width * height) { i -> alphas[i] < TRANSPARENT_ALPHA_THRESHOLD }
        val transparentCount = isTransparent.count { it }
        val totalPixels = width * height
        if (transparentCount < (totalPixels * 0.04f).toInt() || transparentCount > (totalPixels * 0.96f).toInt()) {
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
                heights[x] = if (isTransparent[rowOffset + x]) heights[x] + 1 else 0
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
        val rectWidth = bestRight - bestLeft
        val rectHeight = bestBottom - bestTop
        if (rectWidth < max(4, (width * 0.15f).toInt()) || rectHeight < max(4, (height * 0.15f).toInt())) {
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
}

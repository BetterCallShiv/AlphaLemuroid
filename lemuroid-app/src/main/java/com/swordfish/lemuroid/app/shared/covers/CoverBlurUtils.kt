package com.swordfish.lemuroid.app.shared.covers

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

object CoverBlurUtils {
    const val BACKDROP_SCRIM_ALPHA = 88

    private const val BLUR_SIZE = 48
    private const val BLUR_RADIUS = 4
    private const val BLUR_ZOOM = 1.25f
    private const val BLUR_SATURATION = 1.35f
    private const val EDGE_BLUR_SHARE = 0.03f
    private const val MIN_OPAQUE_ALPHA = 200
    private const val MIN_OPAQUE_SHARE = 0.8f
    private const val BLUR_PASSES = 3
    private const val MAX_CACHED_COVER_BLURS = 128
    private const val MAX_OPAQUE_KEYS = 512

    private val coverBlurCache = LruCache<String, Bitmap>(MAX_CACHED_COVER_BLURS)
    private val opaqueCoverKeys: MutableSet<String> = ConcurrentHashMap.newKeySet()

    class Edges(
        val start: Bitmap,
        val end: Bitmap,
    )

    fun createHorizontalEdges(source: Bitmap): Edges? {
        val width = source.width
        val top = IntArray(width).also { source.getPixels(it, 0, width, 0, 0, width, 1) }
        val bottom = IntArray(width).also { source.getPixels(it, 0, width, 0, source.height - 1, width, 1) }
        return createEdges(top, bottom) { Bitmap.createBitmap(it, width, 1, Bitmap.Config.ARGB_8888) }
    }

    fun createVerticalEdges(source: Bitmap): Edges? {
        val height = source.height
        val left = IntArray(height).also { source.getPixels(it, 0, 1, 0, 0, 1, height) }
        val right = IntArray(height).also { source.getPixels(it, 0, 1, source.width - 1, 0, 1, height) }
        return createEdges(left, right) { Bitmap.createBitmap(it, 1, height, Bitmap.Config.ARGB_8888) }
    }

    private fun createEdges(
        start: IntArray,
        end: IntArray,
        toBitmap: (IntArray) -> Bitmap,
    ): Edges? {
        val smoothStart = smoothEdge(start) ?: return null
        val smoothEnd = smoothEdge(end) ?: return null
        return Edges(toBitmap(smoothStart), toBitmap(smoothEnd))
    }

    private fun smoothEdge(edge: IntArray): IntArray? {
        val opaque = edge.indices.filter { Color.alpha(edge[it]) >= MIN_OPAQUE_ALPHA }
        if (opaque.isEmpty() || opaque.size < edge.size * MIN_OPAQUE_SHARE) return null
        val filled =
            IntArray(edge.size) { index ->
                if (Color.alpha(edge[index]) >= MIN_OPAQUE_ALPHA) edge[index] else edge[opaque.minBy { abs(it - index) }]
            }
        val radius = (edge.size * EDGE_BLUR_SHARE).roundToInt().coerceAtLeast(1)
        val channels =
            listOf(16, 8, 0).map { shift ->
                var values = IntArray(filled.size) { (filled[it] shr shift) and 0xFF }
                repeat(BLUR_PASSES) {
                    val blurred = IntArray(values.size)
                    boxBlurHorizontal(values, blurred, values.size, 1, radius)
                    values = blurred
                }
                values
            }
        return IntArray(filled.size) { Color.rgb(channels[0][it], channels[1][it], channels[2][it]) }
    }

    fun getCachedCoverBackdrop(cacheKey: String): Bitmap? = coverBlurCache[cacheKey]

    fun drawableMayNeedBackdrop(
        drawable: Drawable,
        isFitted: Boolean,
    ): Boolean {
        if (isFitted) return true
        val bitmap = (drawable as? BitmapDrawable)?.bitmap ?: return false
        return !bitmap.isRecycled && bitmap.hasAlpha()
    }

    fun resolveCoverBackdrop(
        cacheKey: String,
        drawable: Drawable,
        isFitted: Boolean,
    ): Bitmap? {
        coverBlurCache[cacheKey]?.let { return it }
        if (!isFitted && cacheKey in opaqueCoverKeys) return null
        val source = (drawable as? BitmapDrawable)?.bitmap ?: return null
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return null
        val isHardware =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE
        val readable =
            if (isHardware) {
                runCatching { source.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return null
            } else {
                source
            }
        try {
            if (!isFitted && !hasTransparency(readable)) {
                if (opaqueCoverKeys.size >= MAX_OPAQUE_KEYS) opaqueCoverKeys.clear()
                opaqueCoverKeys.add(cacheKey)
                return null
            }
            val blurred = createBlurredBackdrop(readable) ?: return null
            coverBlurCache.put(cacheKey, blurred)
            return blurred
        } finally {
            if (readable !== source) {
                readable.recycle()
            }
        }
    }

    fun hasTransparency(bitmap: Bitmap): Boolean {
        if (bitmap.isRecycled || !bitmap.hasAlpha() || bitmap.width <= 0 || bitmap.height <= 0) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
            return false
        }
        val w = bitmap.width
        val h = bitmap.height
        val sampleXs = intArrayOf(0, w / 4, w / 2, (w * 3) / 4, w - 1)
        val sampleYs = intArrayOf(0, h / 4, h / 2, (h * 3) / 4, h - 1)
        for (x in sampleXs) {
            if (Color.alpha(bitmap.getPixel(x, 0)) < 245) return true
            if (Color.alpha(bitmap.getPixel(x, h - 1)) < 245) return true
        }
        for (y in sampleYs) {
            if (Color.alpha(bitmap.getPixel(0, y)) < 245) return true
            if (Color.alpha(bitmap.getPixel(w - 1, y)) < 245) return true
        }
        return false
    }

    fun createBlurredBackdrop(source: Bitmap): Bitmap? {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return null
        val isHardware =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE
        val readable =
            if (isHardware) {
                runCatching { source.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return null
            } else {
                source
            }
        try {
            val work = Bitmap.createBitmap(BLUR_SIZE, BLUR_SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(work)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
            val side = (minOf(readable.width, readable.height) / BLUR_ZOOM).toInt().coerceAtLeast(1)
            val left = (readable.width - side) / 2
            val top = (readable.height - side) / 2
            canvas.drawBitmap(
                readable,
                Rect(left, top, left + side, top + side),
                RectF(0f, 0f, BLUR_SIZE.toFloat(), BLUR_SIZE.toFloat()),
                paint,
            )

            val count = BLUR_SIZE * BLUR_SIZE
            val pixels = IntArray(count)
            work.getPixels(pixels, 0, BLUR_SIZE, 0, 0, BLUR_SIZE, BLUR_SIZE)

            val a = IntArray(count)
            val r = IntArray(count)
            val g = IntArray(count)
            val b = IntArray(count)
            for (i in 0 until count) {
                val p = pixels[i]
                val alpha = (p ushr 24) and 0xFF
                a[i] = alpha
                r[i] = (((p ushr 16) and 0xFF) * alpha) / 255
                g[i] = (((p ushr 8) and 0xFF) * alpha) / 255
                b[i] = ((p and 0xFF) * alpha) / 255
            }

            val tmpA = IntArray(count)
            val tmpR = IntArray(count)
            val tmpG = IntArray(count)
            val tmpB = IntArray(count)

            repeat(BLUR_PASSES) {
                boxBlurHorizontal(a, tmpA, BLUR_SIZE, BLUR_SIZE, BLUR_RADIUS)
                boxBlurHorizontal(r, tmpR, BLUR_SIZE, BLUR_SIZE, BLUR_RADIUS)
                boxBlurHorizontal(g, tmpG, BLUR_SIZE, BLUR_SIZE, BLUR_RADIUS)
                boxBlurHorizontal(b, tmpB, BLUR_SIZE, BLUR_SIZE, BLUR_RADIUS)

                boxBlurVertical(tmpA, a, BLUR_SIZE, BLUR_SIZE, BLUR_RADIUS)
                boxBlurVertical(tmpR, r, BLUR_SIZE, BLUR_SIZE, BLUR_RADIUS)
                boxBlurVertical(tmpG, g, BLUR_SIZE, BLUR_SIZE, BLUR_RADIUS)
                boxBlurVertical(tmpB, b, BLUR_SIZE, BLUR_SIZE, BLUR_RADIUS)
            }

            for (i in 0 until count) {
                val alpha = a[i].coerceIn(0, 255)
                if (alpha == 0) {
                    pixels[i] = 0
                } else {
                    val gray = (r[i] * 0.299f + g[i] * 0.587f + b[i] * 0.114f) * 255f / alpha
                    val red = saturate(r[i] * 255f / alpha, gray)
                    val green = saturate(g[i] * 255f / alpha, gray)
                    val blue = saturate(b[i] * 255f / alpha, gray)
                    pixels[i] = (alpha shl 24) or (red shl 16) or (green shl 8) or blue
                }
            }

            work.setPixels(pixels, 0, BLUR_SIZE, 0, 0, BLUR_SIZE, BLUR_SIZE)
            return work
        } finally {
            if (readable !== source) {
                readable.recycle()
            }
        }
    }

    private fun saturate(
        channel: Float,
        gray: Float,
    ): Int = (gray + (channel - gray) * BLUR_SATURATION).roundToInt().coerceIn(0, 255)

    private fun boxBlurHorizontal(
        src: IntArray,
        dst: IntArray,
        width: Int,
        height: Int,
        radius: Int,
    ) {
        val span = radius * 2 + 1
        val lastX = width - 1
        for (y in 0 until height) {
            val row = y * width
            var sum = src[row] * (radius + 1)
            for (i in 1..radius) {
                sum += src[row + i.coerceAtMost(lastX)]
            }
            for (x in 0 until width) {
                dst[row + x] = (sum + radius) / span
                val removeX = (x - radius).coerceAtLeast(0)
                val addX = (x + radius + 1).coerceAtMost(lastX)
                sum += src[row + addX] - src[row + removeX]
            }
        }
    }

    private fun boxBlurVertical(
        src: IntArray,
        dst: IntArray,
        width: Int,
        height: Int,
        radius: Int,
    ) {
        val span = radius * 2 + 1
        val lastY = height - 1
        for (x in 0 until width) {
            var sum = src[x] * (radius + 1)
            for (i in 1..radius) {
                sum += src[i.coerceAtMost(lastY) * width + x]
            }
            for (y in 0 until height) {
                dst[y * width + x] = (sum + radius) / span
                val removeY = (y - radius).coerceAtLeast(0)
                val addY = (y + radius + 1).coerceAtMost(lastY)
                sum += src[addY * width + x] - src[removeY * width + x]
            }
        }
    }
}

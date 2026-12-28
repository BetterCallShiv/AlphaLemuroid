package com.swordfish.lemuroid.app.shared.covers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class GameIconDrawable(
    context: Context,
    private val game: Game,
    private val placeholder: Drawable,
) : Drawable() {
    private val appContext = context.applicationContext
    private val paint = Paint()
    private val backdropPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val scrimPaint = Paint().apply {
        style = Paint.Style.FILL
        color = Color.BLACK
    }
    private var icon = GameIcons.getCached(game)
    private var isLoading = false

    init {
        if (GameIcons.isDynamic(game) && icon?.bitmap == null) {
            GameIcons.registerDynamicDrawable(this)
        }
    }

    internal fun resetForRefresh() {
        if (icon?.bitmap != null) return
        icon = GameIcons.getCached(game)
        isLoading = false
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        if (icon == null) icon = GameIcons.getCached(game)
        val current = icon
        val bitmap = current?.bitmap
        when {
            bitmap != null -> drawIcon(canvas, bitmap, current)
            current != null -> {
                placeholder.bounds = bounds
                placeholder.draw(canvas)
            }
            else -> loadIcon()
        }
    }

    private fun loadIcon() {
        if (isLoading) return
        isLoading = true
        CoroutineScope(GameIcons.dispatcher).launch {
            val loaded = GameIcons.load(appContext, game)
            withContext(Dispatchers.Main) {
                icon = loaded
                invalidateSelf()
            }
        }
    }

    private fun drawIcon(
        canvas: Canvas,
        bitmap: Bitmap,
        icon: GameIcons.Icon,
    ) {
        val bw = bounds.width().toFloat()
        val bh = bounds.height().toFloat()
        if (bw <= 0f || bh <= 0f || bitmap.width <= 0 || bitmap.height <= 0) return
        val bitmapAspect = bitmap.width.toFloat() / bitmap.height
        val scaleX = bw / bitmap.width
        val scaleY = bh / bitmap.height
        val aspectDiff = abs(bitmapAspect - (bw / bh))
        val scale = if (aspectDiff <= 0.04f) max(scaleX, scaleY) else min(scaleX, scaleY)
        val width = bitmap.width * scale
        val height = bitmap.height * scale
        val left = bounds.exactCenterX() - width / 2f
        val top = bounds.exactCenterY() - height / 2f
        paint.isFilterBitmap = scale < 2f || max(bitmap.width, bitmap.height) > PIXEL_ART_MAX_SIDE
        val hasSideBars = width < bw - 0.5f
        val hasLetterbox = hasSideBars || height < bh - 0.5f
        val saveCount = canvas.save()
        canvas.clipRect(bounds)
        if (hasLetterbox || icon.hasTransparency) {
            backdropPaint.alpha = paint.alpha
            val edges = if (hasSideBars) icon.verticalEdges else icon.horizontalEdges
            if (edges != null) {
                drawEdges(canvas, edges, hasSideBars)
            } else {
                icon.blurredBackdrop?.let { drawBlurredBackdrop(canvas, it) }
            }
        }
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + width, top + height), paint)
        canvas.restoreToCount(saveCount)
    }

    private fun drawEdges(
        canvas: Canvas,
        edges: CoverBlurUtils.Edges,
        hasSideBars: Boolean,
    ) {
        val area = RectF(bounds)
        if (hasSideBars) {
            canvas.drawBitmap(edges.start, null, RectF(area.left, area.top, area.centerX(), area.bottom), backdropPaint)
            canvas.drawBitmap(edges.end, null, RectF(area.centerX(), area.top, area.right, area.bottom), backdropPaint)
        } else {
            canvas.drawBitmap(edges.start, null, RectF(area.left, area.top, area.right, area.centerY()), backdropPaint)
            canvas.drawBitmap(edges.end, null, RectF(area.left, area.centerY(), area.right, area.bottom), backdropPaint)
        }
    }

    private fun drawBlurredBackdrop(
        canvas: Canvas,
        backdrop: Bitmap,
    ) {
        val aspect = bounds.width().toFloat() / bounds.height()
        val sourceWidth = (backdrop.width * min(aspect, 1f)).toInt().coerceAtLeast(1)
        val sourceHeight = (backdrop.height * min(1f / aspect, 1f)).toInt().coerceAtLeast(1)
        val left = (backdrop.width - sourceWidth) / 2
        val top = (backdrop.height - sourceHeight) / 2
        canvas.drawBitmap(backdrop, Rect(left, top, left + sourceWidth, top + sourceHeight), bounds, backdropPaint)
        scrimPaint.alpha = (CoverBlurUtils.BACKDROP_SCRIM_ALPHA * paint.alpha) / 255
        canvas.drawRect(bounds, scrimPaint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        backdropPaint.alpha = alpha
        scrimPaint.alpha = (CoverBlurUtils.BACKDROP_SCRIM_ALPHA * alpha) / 255
        placeholder.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        backdropPaint.colorFilter = colorFilter
        placeholder.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val PIXEL_ART_MAX_SIDE = 64
    }
}

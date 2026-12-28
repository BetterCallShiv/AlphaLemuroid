package com.swordfish.lemuroid.app.shared.covers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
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
    private var icon = GameIcons.getCached(game)
    private var isLoading = false

    override fun draw(canvas: Canvas) {
        if (icon == null) icon = GameIcons.getCached(game)
        val bitmap = icon?.bitmap
        when {
            bitmap != null -> drawIcon(canvas, bitmap)
            icon != null -> {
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
    ) {
        val bw = bounds.width().toFloat()
        val bh = bounds.height().toFloat()
        if (bw <= 0f || bh <= 0f || bitmap.width <= 0 || bitmap.height <= 0) return
        val scaleX = bw / bitmap.width
        val scaleY = bh / bitmap.height
        val aspectDiff = abs((bitmap.width.toFloat() / bitmap.height) - (bw / bh))
        val scale = if (aspectDiff <= 0.15f) max(scaleX, scaleY) else min(scaleX, scaleY)
        val width = bitmap.width * scale
        val height = bitmap.height * scale
        val left = bounds.exactCenterX() - width / 2f
        val top = bounds.exactCenterY() - height / 2f
        paint.isFilterBitmap = scale < 2f
        val saveCount = canvas.save()
        canvas.clipRect(bounds)
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + width, top + height), paint)
        canvas.restoreToCount(saveCount)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        placeholder.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        placeholder.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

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
import kotlin.math.floor
import kotlin.math.min

class JavaIconDrawable(
    context: Context,
    private val game: Game,
    private val placeholder: Drawable,
) : Drawable() {
    private val appContext = context.applicationContext
    private val paint = Paint()
    private var icon = JavaGameIcons.getCached(game)
    private var isLoading = false

    override fun draw(canvas: Canvas) {
        if (icon == null) icon = JavaGameIcons.getCached(game)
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
        CoroutineScope(Dispatchers.IO).launch {
            val loaded = JavaGameIcons.load(appContext, game)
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
        val fit = ICON_SHARE * min(bounds.width().toFloat() / bitmap.width, bounds.height().toFloat() / bitmap.height)
        val scale = if (fit >= 2f) floor(fit) else fit
        val width = bitmap.width * scale
        val height = bitmap.height * scale
        val left = bounds.exactCenterX() - width / 2
        val top = bounds.exactCenterY() - height / 2
        paint.isFilterBitmap = scale != floor(scale)
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + width, top + height), paint)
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

    private companion object {
        const val ICON_SHARE = 0.75f
    }
}

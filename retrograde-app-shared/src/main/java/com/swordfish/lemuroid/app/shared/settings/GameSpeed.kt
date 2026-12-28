package com.swordfish.lemuroid.app.shared.settings

import kotlin.math.abs

object GameSpeed {
    const val DEFAULT = 2
    const val NORMAL_FRAME_SPEED = 1f

    private const val PERCENT = 100f
    private const val MIN_FAST = 2
    private const val MAX_FAST = 10

    val SLOW_OPTIONS = listOf(25, 50, 75)
    val FAST_OPTIONS = listOf(MIN_FAST, 3, 4, 5, 8, MAX_FAST)
    val OPTIONS = SLOW_OPTIONS + FAST_OPTIONS

    fun isSlow(speed: Int): Boolean = speed in SLOW_OPTIONS

    fun normalize(speed: Int): Int = if (isSlow(speed)) speed else speed.coerceIn(MIN_FAST, MAX_FAST)

    fun nearestOption(speed: Int): Int =
        if (isSlow(speed)) speed else FAST_OPTIONS.minByOrNull { abs(it - speed) } ?: DEFAULT

    fun toFrameSpeed(speed: Int): Float = if (isSlow(speed)) speed / PERCENT else speed.toFloat()

    fun label(speed: Int): String = if (isSlow(speed)) "0.${speed}x" else "${speed}x"
}

package com.swordfish.lemuroid.app.shared.settings

import android.content.SharedPreferences
import android.graphics.RectF

data class OverscanCropConfig(
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0,
) {
    val isZero: Boolean
        get() = left == 0 && top == 0 && right == 0 && bottom == 0

    val isUniform: Boolean
        get() = left == top && top == right && right == bottom

    fun clamped(): OverscanCropConfig =
        OverscanCropConfig(
            left = left.coerceIn(0, MAX_CROP_PERCENT),
            top = top.coerceIn(0, MAX_CROP_PERCENT),
            right = right.coerceIn(0, MAX_CROP_PERCENT),
            bottom = bottom.coerceIn(0, MAX_CROP_PERCENT),
        )

    fun toNormalizedRectF(): RectF {
        val c = clamped()
        return RectF(
            c.left / 100f,
            c.top / 100f,
            c.right / 100f,
            c.bottom / 100f,
        )
    }

    fun serialize(): String {
        val c = clamped()
        return "${c.left},${c.top},${c.right},${c.bottom}"
    }

    fun formatShortSummary(): String? {
        val c = clamped()
        if (c.isZero) return null
        return if (c.isUniform) {
            "Crop ${c.left}%"
        } else {
            "Crop L${c.left} T${c.top} R${c.right} B${c.bottom}%"
        }
    }

    companion object {
        const val MAX_CROP_PERCENT = 25
        private const val PREFIX_GAME = "overscan_crop_game_"
        private const val PREFIX_SYSTEM = "overscan_crop_system_"

        fun parse(raw: String?): OverscanCropConfig {
            if (raw.isNullOrBlank()) return OverscanCropConfig()
            val parts = raw.split(",")
            if (parts.size != 4) return OverscanCropConfig()
            return OverscanCropConfig(
                left = parts[0].trim().toIntOrNull() ?: 0,
                top = parts[1].trim().toIntOrNull() ?: 0,
                right = parts[2].trim().toIntOrNull() ?: 0,
                bottom = parts[3].trim().toIntOrNull() ?: 0,
            ).clamped()
        }

        fun gameKey(gameId: Int): String = "$PREFIX_GAME$gameId"

        fun systemKey(systemId: String): String = "$PREFIX_SYSTEM$systemId"

        fun resolve(
            prefs: SharedPreferences,
            gameId: Int,
            systemId: String,
        ): OverscanCropConfig {
            val gKey = gameKey(gameId)
            if (prefs.contains(gKey)) {
                return parse(prefs.getString(gKey, null))
            }
            val sKey = systemKey(systemId)
            if (prefs.contains(sKey)) {
                return parse(prefs.getString(sKey, null))
            }
            return OverscanCropConfig()
        }

        fun saveForGame(
            prefs: SharedPreferences,
            gameId: Int,
            systemId: String,
            config: OverscanCropConfig,
        ) {
            val c = config.clamped()
            val gKey = gameKey(gameId)
            val hasSystemDefault = prefs.contains(systemKey(systemId))
            prefs.edit().apply {
                if (c.isZero && !hasSystemDefault) {
                    remove(gKey)
                } else {
                    putString(gKey, c.serialize())
                }
            }.apply()
        }

        fun saveForSystem(
            prefs: SharedPreferences,
            systemId: String,
            config: OverscanCropConfig,
        ) {
            val c = config.clamped()
            val sKey = systemKey(systemId)
            prefs.edit().apply {
                if (c.isZero) {
                    remove(sKey)
                } else {
                    putString(sKey, c.serialize())
                }
            }.apply()
        }
    }
}

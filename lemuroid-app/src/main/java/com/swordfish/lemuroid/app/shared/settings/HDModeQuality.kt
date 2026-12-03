package com.swordfish.lemuroid.app.shared.settings

import androidx.annotation.StringRes
import com.swordfish.lemuroid.R

enum class HDModeQuality {
    LOW,
    MEDIUM,
    HIGH,
    VERY_HIGH,
    ULTRA,
    ;

    @StringRes
    fun labelResId(): Int =
        when (this) {
            LOW -> R.string.settings_hd_quality_low
            MEDIUM -> R.string.settings_hd_quality_medium
            HIGH -> R.string.settings_hd_quality_high
            VERY_HIGH -> R.string.settings_hd_quality_very_high
            ULTRA -> R.string.settings_hd_quality_ultra
        }

    companion object {
        fun parse(value: Int): HDModeQuality {
            return entries.getOrNull(value) ?: MEDIUM
        }
    }
}

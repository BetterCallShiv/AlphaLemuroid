package com.swordfish.lemuroid.lib.scraper

enum class MediaQuality(
    val prefValue: String,
) {
    LOW("LOW"),
    MEDIUM("MEDIUM"),
    MAX("MAX"),
    ;

    companion object {
        const val MIN_ADVANCED_PERCENT = 5
        const val MAX_ADVANCED_PERCENT = 100
        const val DEFAULT_ADVANCED_PERCENT = 85

        val DEFAULT = MEDIUM

        fun fromPreference(value: String?): MediaQuality {
            return entries.firstOrNull { it.prefValue.equals(value, ignoreCase = true) } ?: DEFAULT
        }

        fun clampPercent(value: Int): Int = value.coerceIn(MIN_ADVANCED_PERCENT, MAX_ADVANCED_PERCENT)
    }
}

enum class MediaQualityTarget {
    BOX_ART,
    BANNER,
    LOGO,
    SCREENSHOTS,
    TITLES,
    FANART,
    VIDEO,
}

data class MediaQualityConfig(
    val boxArt: MediaQuality = MediaQuality.DEFAULT,
    val banner: MediaQuality = MediaQuality.DEFAULT,
    val logo: MediaQuality = MediaQuality.DEFAULT,
    val screenshots: MediaQuality = MediaQuality.DEFAULT,
    val titles: MediaQuality = MediaQuality.DEFAULT,
    val fanart: MediaQuality = MediaQuality.DEFAULT,
    val video: MediaQuality = MediaQuality.DEFAULT,
    val advancedEnabled: Boolean = false,
    val advancedDownscaleResolution: Boolean = false,
    val advancedVideoRaw: Boolean = false,
    val boxArtPercent: Int = MediaQuality.DEFAULT_ADVANCED_PERCENT,
    val bannerPercent: Int = MediaQuality.DEFAULT_ADVANCED_PERCENT,
    val logoPercent: Int = MediaQuality.DEFAULT_ADVANCED_PERCENT,
    val screenshotsPercent: Int = MediaQuality.DEFAULT_ADVANCED_PERCENT,
    val titlesPercent: Int = MediaQuality.DEFAULT_ADVANCED_PERCENT,
    val fanartPercent: Int = MediaQuality.DEFAULT_ADVANCED_PERCENT,
) {
    fun qualityFor(target: MediaQualityTarget): MediaQuality {
        return when (target) {
            MediaQualityTarget.BOX_ART -> boxArt
            MediaQualityTarget.BANNER -> banner
            MediaQualityTarget.LOGO -> logo
            MediaQualityTarget.SCREENSHOTS -> screenshots
            MediaQualityTarget.TITLES -> titles
            MediaQualityTarget.FANART -> fanart
            MediaQualityTarget.VIDEO -> video
        }
    }

    fun percentFor(target: MediaQualityTarget): Int {
        val raw =
            when (target) {
                MediaQualityTarget.BOX_ART -> boxArtPercent
                MediaQualityTarget.BANNER -> bannerPercent
                MediaQualityTarget.LOGO -> logoPercent
                MediaQualityTarget.SCREENSHOTS -> screenshotsPercent
                MediaQualityTarget.TITLES -> titlesPercent
                MediaQualityTarget.FANART -> fanartPercent
                MediaQualityTarget.VIDEO ->
                    if (advancedVideoRaw) MediaQuality.MAX_ADVANCED_PERCENT else 50
            }
        return MediaQuality.clampPercent(raw)
    }

    fun downloadQualityFor(target: MediaQualityTarget): MediaQuality {
        if (!advancedEnabled) return qualityFor(target)
        return if (target == MediaQualityTarget.VIDEO) {
            if (advancedVideoRaw) MediaQuality.MAX else MediaQuality.MEDIUM
        } else {
            MediaQuality.MAX
        }
    }

    fun compressionPercentFor(target: MediaQualityTarget): Int? {
        if (!advancedEnabled || target == MediaQualityTarget.VIDEO) return null
        return percentFor(target)
    }

    fun isUniform(): MediaQuality? {
        val all = listOf(boxArt, banner, logo, screenshots, titles, fanart, video)
        val first = all.first()
        return if (all.all { it == first }) first else null
    }
}

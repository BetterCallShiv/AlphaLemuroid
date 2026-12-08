package com.swordfish.lemuroid.lib.scraper

enum class MediaQuality(
    val prefValue: String,
) {
    LOW("LOW"),
    MEDIUM("MEDIUM"),
    MAX("MAX"),
    ;

    companion object {
        val DEFAULT = MEDIUM

        fun fromPreference(value: String?): MediaQuality {
            return entries.firstOrNull { it.prefValue.equals(value, ignoreCase = true) } ?: DEFAULT
        }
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

    fun isUniform(): MediaQuality? {
        val all = listOf(boxArt, banner, logo, screenshots, titles, fanart, video)
        val first = all.first()
        return if (all.all { it == first }) first else null
    }
}

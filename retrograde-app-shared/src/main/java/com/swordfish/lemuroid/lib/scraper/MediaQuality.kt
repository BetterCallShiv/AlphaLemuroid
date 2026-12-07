package com.swordfish.lemuroid.lib.scraper

enum class MediaQuality(
    val prefValue: String,
) {
    LOW("LOW"),
    MEDIUM("MEDIUM"),
    MAX("MAX"),
    ;

    companion object {
        fun fromPreference(value: String?): MediaQuality {
            return entries.firstOrNull { it.prefValue.equals(value, ignoreCase = true) } ?: MAX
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
    val boxArt: MediaQuality = MediaQuality.MAX,
    val banner: MediaQuality = MediaQuality.MAX,
    val logo: MediaQuality = MediaQuality.MAX,
    val screenshots: MediaQuality = MediaQuality.MAX,
    val titles: MediaQuality = MediaQuality.MAX,
    val fanart: MediaQuality = MediaQuality.MAX,
    val video: MediaQuality = MediaQuality.MAX,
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

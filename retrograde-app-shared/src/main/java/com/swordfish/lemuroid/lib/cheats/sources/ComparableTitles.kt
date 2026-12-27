package com.swordfish.lemuroid.lib.cheats.sources

import com.swordfish.lemuroid.lib.scraper.ScreenScraperClient
import java.util.concurrent.ConcurrentHashMap

internal object ComparableTitles {
    private val titles = ConcurrentHashMap<String, String>()

    fun of(title: String): String = titles.getOrPut(title) { ScreenScraperClient.normalizeComparable(title) }
}

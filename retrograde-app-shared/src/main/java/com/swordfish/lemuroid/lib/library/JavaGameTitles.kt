package com.swordfish.lemuroid.lib.library

import android.content.Context
import android.net.Uri
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.scraper.JavaGameMatcher
import com.swordfish.lemuroid.lib.storage.local.DocumentFileParser

object JavaGameTitles {
    private val SIZE_LABEL_REGEX = Regex(" \\(\\d{2,4}x\\d{2,4}\\)$")

    fun withoutSize(title: String): String = title.replace(SIZE_LABEL_REGEX, "")

    fun withSize(
        title: String,
        screenSize: String,
    ): String = "${withoutSize(title)} ($screenSize)"

    fun hasSize(title: String): Boolean = SIZE_LABEL_REGEX.containsMatchIn(title)

    fun sizeOf(title: String): String? = SIZE_LABEL_REGEX.find(title)?.value?.trim(' ', '(', ')')

    fun scraperTitle(
        context: Context,
        game: Game,
    ): String {
        if (game.systemId != SystemID.J2ME.dbname) return game.displayName()
        return game.customName
            ?: DocumentFileParser.readJavaTitle(context, Uri.parse(game.fileUri), game.fileName)
            ?: JavaGameMatcher.titleFromFileName(game.fileName)
    }

    fun secondScraperTitle(
        game: Game,
        firstTitle: String,
        foundTitle: String?,
    ): String? =
        foundTitle?.takeIf {
            game.systemId == SystemID.J2ME.dbname && it.isNotBlank() && !it.equals(firstTitle, ignoreCase = true)
        }

    fun withSizeOf(
        game: Game,
        restoredTitle: String,
    ): String {
        if (game.systemId != SystemID.J2ME.dbname) return restoredTitle
        return keepSize(game, withoutSize(restoredTitle))
    }

    fun keepSize(
        game: Game,
        newTitle: String,
    ): String {
        if (game.systemId != SystemID.J2ME.dbname) return newTitle
        return newTitle + SIZE_LABEL_REGEX.find(game.title)?.value.orEmpty()
    }
}

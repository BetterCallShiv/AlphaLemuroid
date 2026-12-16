package com.swordfish.lemuroid.app.mobile.shared.controller

import java.text.Normalizer

data class LetterBucket(
    val letter: String,
    val firstItemIndex: Int,
    val count: Int,
)

data class LetterJumpTarget(
    val bucketIndex: Int,
    val letter: String,
    val firstItemIndex: Int,
)

object LibraryLetterIndexer {
    fun letterBucketForTitle(rawTitle: String): String {
        val trimmed = rawTitle.trimStart()
        if (trimmed.isEmpty()) return "#"

        val decomposed = Normalizer.normalize(trimmed.take(2), Normalizer.Form.NFD)
        var firstBaseChar: Char? = null
        for (c in decomposed) {
            if (Character.getType(c) != Character.NON_SPACING_MARK.toInt()) {
                firstBaseChar = c
                break
            }
        }

        val ch = (firstBaseChar ?: trimmed[0]).uppercaseChar()
        val mapped =
            when (ch) {
                'Æ' -> 'A'
                'Ø' -> 'O'
                'Œ' -> 'O'
                else -> ch
            }
        return if (mapped in 'A'..'Z') mapped.toString() else "#"
    }

    fun <T> buildBuckets(
        items: List<T>,
        titleSelector: (T) -> String,
    ): List<LetterBucket> {
        if (items.isEmpty()) return emptyList()
        val buckets = ArrayList<LetterBucket>(28)
        var currentLetter: String? = null
        var startIdx = 0
        var runCount = 0

        for (index in items.indices) {
            val letter = letterBucketForTitle(titleSelector(items[index]))
            if (currentLetter == null) {
                currentLetter = letter
                startIdx = index
                runCount = 1
            } else if (letter == currentLetter) {
                runCount += 1
            } else {
                buckets.add(LetterBucket(currentLetter, startIdx, runCount))
                currentLetter = letter
                startIdx = index
                runCount = 1
            }
        }
        if (currentLetter != null) {
            buckets.add(LetterBucket(currentLetter, startIdx, runCount))
        }
        return buckets
    }

    fun resolveJumpTarget(
        buckets: List<LetterBucket>,
        currentAnchorIndex: Int,
        direction: Int,
        activeBucketIndexHint: Int? = null,
    ): LetterJumpTarget? {
        if (buckets.isEmpty() || direction == 0) return null

        val currentBucketIdx =
            if (activeBucketIndexHint != null && activeBucketIndexHint in buckets.indices) {
                activeBucketIndexHint
            } else {
                val found = buckets.indexOfLast { it.firstItemIndex <= currentAnchorIndex }
                if (found >= 0) found else 0
            }

        val targetBucketIdx =
            if (direction > 0) {
                (currentBucketIdx + 1).coerceAtMost(buckets.lastIndex)
            } else {
                (currentBucketIdx - 1).coerceAtLeast(0)
            }

        val targetBucket = buckets[targetBucketIdx]
        return LetterJumpTarget(
            bucketIndex = targetBucketIdx,
            letter = targetBucket.letter,
            firstItemIndex = targetBucket.firstItemIndex,
        )
    }
}


package com.example.brawlcoach

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import kotlin.math.abs

data class BrawlerVisualMatch(
    val brawler: Brawler,
    val distance: Int,
    val similarityPercent: Int
)

object BrawlerVisualMatcher {

    /**
     * Compare un portrait déjà découpé avec les portraits
     * de référence téléchargés sur le téléphone.
     */
    fun findMatches(
        context: Context,
        portrait: Bitmap,
        brawlers: List<Brawler>,
        limit: Int = 3
    ): List<BrawlerVisualMatch> {

        if (portrait.isRecycled || portrait.width <= 0 || portrait.height <= 0) {
            return emptyList()
        }

        val portraitHash = calculateHash(portrait)
        val matches = mutableListOf<BrawlerVisualMatch>()

        for (brawler in brawlers) {

            val file = BrawlerReferenceImages.getCachedImage(
                context,
                brawler
            ) ?: continue

            val reference = BitmapFactory.decodeFile(file.absolutePath)
                ?: continue

            try {
                val referenceHash = calculateHash(reference)

                val distance = java.lang.Long.bitCount(
                    portraitHash xor referenceHash
                )

                val similarity = ((64 - distance) * 100) / 64

                matches.add(
                    BrawlerVisualMatch(
                        brawler = brawler,
                        distance = distance,
                        similarityPercent = similarity
                    )
                )

            } finally {
                reference.recycle()
            }
        }

        return matches
            .sortedBy { it.distance }
            .take(limit.coerceAtLeast(1))
    }

    /**
     * Calcule une empreinte visuelle simplifiée de l'image.
     */
    private fun calculateHash(bitmap: Bitmap): Long {

        val scaled = Bitmap.createScaledBitmap(
            bitmap,
            9,
            8,
            true
        )

        var hash = 0L
        var bit = 0

        for (y in 0 until 8) {
            for (x in 0 until 8) {

                val left = scaled.getPixel(x, y)
                val right = scaled.getPixel(x + 1, y)

                val leftGray =
                    Color.red(left) * 299 +
                    Color.green(left) * 587 +
                    Color.blue(left) * 114

                val rightGray =
                    Color.red(right) * 299 +
                    Color.green(right) * 587 +
                    Color.blue(right) * 114

                if (leftGray > rightGray) {
                    hash = hash or (1L shl bit)
                }

                bit++
            }
        }

        if (scaled !== bitmap) {
            scaled.recycle()
        }

        return hash
    }
}

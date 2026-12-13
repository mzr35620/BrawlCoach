
package com.example.brawlcoach

import android.content.Context
import android.graphics.Bitmap

data class DraftRecognitionResult(
    val cell: DraftGridCell,
    val matches: List<BrawlerVisualMatch>
)

object DraftRecognitionEngine {

    fun analyze(
        context: Context,
        bitmap: Bitmap,
        brawlers: List<Brawler>,
        minimumSimilarity: Int = 70
    ): List<DraftRecognitionResult> {

        if (bitmap.isRecycled ||
            bitmap.width <= 0 ||
            bitmap.height <= 0 ||
            brawlers.isEmpty()
        ) {
            return emptyList()
        }

        val cells = DraftGridDetector.detectCells(bitmap)
        val results = mutableListOf<DraftRecognitionResult>()

        for (cell in cells) {

            val portrait = DraftGridDetector.cropCell(
                bitmap,
                cell
            ) ?: continue

            try {
                val matches = BrawlerVisualMatcher.findMatches(
                    context = context,
                    portrait = portrait,
                    brawlers = brawlers,
                    limit = 3
                ).filter {
                    it.similarityPercent >= minimumSimilarity
                }

                if (matches.isNotEmpty()) {
                    results.add(
                        DraftRecognitionResult(
                            cell = cell,
                            matches = matches
                        )
                    )
                }

            } finally {
                portrait.recycle()
            }
        }

        return results
    }
}

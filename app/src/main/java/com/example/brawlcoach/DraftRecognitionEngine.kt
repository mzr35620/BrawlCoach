
package com.example.brawlcoach

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix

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

        if (
            bitmap.isRecycled ||
            bitmap.width <= 0 ||
            bitmap.height <= 0 ||
            brawlers.isEmpty()
        ) {
            return emptyList()
        }

        // Corrige uniquement les images reçues en portrait.
        val rotatedBitmap = if (bitmap.height > bitmap.width) {
            val matrix = Matrix().apply {
                postRotate(90f)
            }

            Bitmap.createBitmap(
                bitmap,
                0,
                0,
                bitmap.width,
                bitmap.height,
                matrix,
                true
            )
        } else {
            bitmap
        }

        try {
            val cells =
                DraftGridDetector.detectCells(rotatedBitmap)

            val results =
                mutableListOf<DraftRecognitionResult>()

            for (cell in cells) {

                val portrait =
                    DraftGridDetector.cropCell(
                        rotatedBitmap,
                        cell
                    ) ?: continue

                try {
                    val matches =
                        BrawlerVisualMatcher.findMatches(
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

        } finally {
            if (rotatedBitmap !== bitmap) {
                rotatedBitmap.recycle()
            }
        }
    }
}

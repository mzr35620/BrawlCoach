
package com.example.brawlcoach

import android.graphics.Bitmap

/**
 * Analyse de l'écran Brawl Stars.
 * Transmet l'image complète à l'analyseur OCR existant.
 */
object BrawlVisualAnalyzer {

    fun analyze(
        bitmap: Bitmap,
        onResult: (BrawlModeMapDetection) -> Unit
    ) {

        // Vérification de l'image
        if (bitmap.isRecycled ||
            bitmap.width <= 0 ||
            bitmap.height <= 0
        ) {
            onResult(
                BrawlModeMapDetection(
                    modeName = null,
                    mapName = null,
                    detectedText = "Image invalide"
                )
            )
            return
        }

        try {

            // Analyse de l'image complète
            BrawlModeMapAnalyzer.analyze(bitmap) { detection ->

                onResult(detection)
            }

        } catch (e: Exception) {

            onResult(
                BrawlModeMapDetection(
                    modeName = null,
                    mapName = null,
                    detectedText = "Erreur analyse : ${e.message}"
                )
            )
        }
    }
}


package com.example.brawlcoach

import android.graphics.Bitmap

/**
 * Analyse ciblée de la zone centrale de Brawl Stars.
 *
 * Cette première version utilise l'OCR existant
 * sur une image recadrée.
 *
 * Aucun changement nécessaire dans les anciens fichiers.
 */
object BrawlVisualAnalyzer {

    fun analyze(
        bitmap: Bitmap,
        onResult: (BrawlModeMapDetection) -> Unit
    ) {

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

        val left = (bitmap.width * 0.01f).toInt()
        val top = (bitmap.height * 0.16f).toInt()
        val right = (bitmap.width * 0.99f).toInt()
        val bottom = (bitmap.height * 0.90f).toInt()

        if (right <= left || bottom <= top) {
            onResult(
                BrawlModeMapDetection(
                    modeName = null,
                    mapName = null,
                    detectedText = "Zone d'analyse invalide"
                )
            )
            return
        }

        val croppedBitmap = try {
            Bitmap.createBitmap(
                bitmap,
                left,
                top,
                right - left,
                bottom - top
            )
        } catch (e: Exception) {
            onResult(
                BrawlModeMapDetection(
                    modeName = null,
                    mapName = null,
                    detectedText = "Erreur de recadrage : ${e.message}"
                )
            )
            return
        }

        try {
            BrawlModeMapAnalyzer.analyze(croppedBitmap) { detection ->

                if (!croppedBitmap.isRecycled) {
                    croppedBitmap.recycle()
                }

                onResult(detection)
            }

        } catch (e: Exception) {

            if (!croppedBitmap.isRecycled) {
                croppedBitmap.recycle()
            }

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

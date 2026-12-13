
package com.example.brawlcoach

import android.graphics.Bitmap
import android.graphics.Rect

data class DraftRegion(
    val name: String,
    val bounds: Rect
)

object DraftScreenLayout {

    // Coordonnées normalisées par rapport à la capture
    // de référence de 1891 x 864 pixels.
    private const val REF_WIDTH = 1891f
    private const val REF_HEIGHT = 864f

    private fun scaleRect(
        width: Int,
        height: Int,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ): Rect {
        return Rect(
            (left / REF_WIDTH * width).toInt(),
            (top / REF_HEIGHT * height).toInt(),
            (right / REF_WIDTH * width).toInt(),
            (bottom / REF_HEIGHT * height).toInt()
        )
    }

    fun getRegions(bitmap: Bitmap): List<DraftRegion> {

        if (bitmap.isRecycled ||
            bitmap.width <= 0 ||
            bitmap.height <= 0
        ) {
            return emptyList()
        }

        val width = bitmap.width
        val height = bitmap.height

        return listOf(

            DraftRegion(
                "EQUIPE_BLEUE",
                scaleRect(width, height, 0f, 145f, 680f, 610f)
            ),

            DraftRegion(
                "GRILLE_CENTRALE",
                scaleRect(width, height, 694f, 145f, 1127f, 752f)
            ),

            DraftRegion(
                "GRILLE_TIR_ELITE",
                scaleRect(width, height, 1300f, 145f, 1588f, 752f)
            ),

            DraftRegion(
                "GRILLE_ARTILLERIE",
                scaleRect(width, height, 1617f, 145f, 1891f, 752f)
            ),

            DraftRegion(
                "CHOIX_EQUIPE_ROUGE",
                scaleRect(width, height, 170f, 640f, 620f, 864f)
            )
        )
    }

    fun cropRegion(
        bitmap: Bitmap,
        region: DraftRegion
    ): Bitmap? {

        if (bitmap.isRecycled) return null

        val rect = Rect(region.bounds)

        rect.left = rect.left.coerceIn(0, bitmap.width)
        rect.top = rect.top.coerceIn(0, bitmap.height)
        rect.right = rect.right.coerceIn(0, bitmap.width)
        rect.bottom = rect.bottom.coerceIn(0, bitmap.height)

        if (rect.width() <= 0 || rect.height() <= 0) {
            return null
        }

        return Bitmap.createBitmap(
            bitmap,
            rect.left,
            rect.top,
            rect.width(),
            rect.height()
        )
    }
}

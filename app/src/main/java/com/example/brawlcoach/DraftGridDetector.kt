
package com.example.brawlcoach

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect

data class DraftGridCell(
    val regionName: String,
    val row: Int,
    val column: Int,
    val bounds: Rect
)

object DraftGridDetector {

    private const val REF_WIDTH = 1891f
    private const val REF_HEIGHT = 864f

    private data class GridSpec(
        val name: String,
        val left: Float,
        val top: Float,
        val cellWidth: Float,
        val cellHeight: Float,
        val gapX: Float,
        val gapY: Float,
        val rows: Int,
        val columns: Int
    )

    
private val grids = listOf(
    GridSpec(
        "GRILLE_GAUCHE",
        665f, 75f,
        96f, 96f,
        4f, 5f,
        6, 5
    ),
    GridSpec(
        "GRILLE_DROITE",
        1198f, 75f,
        103f, 96f,
        4f, 5f,
        6, 4
    )
)


    /**
     * Recherche la bande horizontale contenant le jeu.
     */
    fun findGameArea(bitmap: Bitmap): Rect? {

        if (bitmap.isRecycled ||
            bitmap.width <= 0 ||
            bitmap.height <= 0
        ) {
            return null
        }

        if (bitmap.width > bitmap.height) {
            return Rect(0, 0, bitmap.width, bitmap.height)
        }

        val sampleStep = 8
        val minimumRatio = 0.08f

        var firstRow = -1
        var lastRow = -1

        for (y in 0 until bitmap.height step 4) {

            var visiblePixels = 0
            var sampledPixels = 0

            for (x in 0 until bitmap.width step sampleStep) {

                val pixel = bitmap.getPixel(x, y)

                val red = Color.red(pixel)
                val green = Color.green(pixel)
                val blue = Color.blue(pixel)

                val brightness = maxOf(red, green, blue)

                if (brightness > 35) {
                    visiblePixels++
                }

                sampledPixels++
            }

            val ratio =
                if (sampledPixels > 0) {
                    visiblePixels.toFloat() / sampledPixels
                } else {
                    0f
                }

            if (ratio >= minimumRatio) {

                if (firstRow == -1) {
                    firstRow = y
                }

                lastRow = y
            }
        }

        if (firstRow == -1 || lastRow <= firstRow) {
            return null
        }

        val padding = ((lastRow - firstRow) * 0.015f).toInt()

        val top = (firstRow - padding).coerceAtLeast(0)
        val bottom =
            (lastRow + padding + 4).coerceAtMost(bitmap.height)

        val area = Rect(
            0,
            top,
            bitmap.width,
            bottom
        )

        val ratio = area.width().toFloat() / area.height()

        // Vérifie que la zone ressemble bien à un écran paysage.
        if (ratio < 1.5f || ratio > 3.0f) {
            return null
        }

        return area
    }

    fun detectCells(bitmap: Bitmap): List<DraftGridCell> {

        if (bitmap.isRecycled ||
            bitmap.width <= 0 ||
            bitmap.height <= 0
        ) {
            return emptyList()
        }

        val gameArea = findGameArea(bitmap) ?: return emptyList()

        val scaleX = gameArea.width().toFloat() / REF_WIDTH
        val scaleY = gameArea.height().toFloat() / REF_HEIGHT

        val cells = mutableListOf<DraftGridCell>()

        for (grid in grids) {

            for (row in 0 until grid.rows) {

                for (column in 0 until grid.columns) {

                    val left =
                        gameArea.left +
                        ((grid.left + column *
                            (grid.cellWidth + grid.gapX)) * scaleX).toInt()

                    val top =
                        gameArea.top +
                        ((grid.top + row *
                            (grid.cellHeight + grid.gapY)) * scaleY).toInt()

                    val right =
                        gameArea.left +
                        ((grid.left + column *
                            (grid.cellWidth + grid.gapX) +
                            grid.cellWidth) * scaleX).toInt()

                    val bottom =
                        gameArea.top +
                        ((grid.top + row *
                            (grid.cellHeight + grid.gapY) +
                            grid.cellHeight) * scaleY).toInt()

                    val bounds = Rect(
                        left.coerceIn(0, bitmap.width),
                        top.coerceIn(0, bitmap.height),
                        right.coerceIn(0, bitmap.width),
                        bottom.coerceIn(0, bitmap.height)
                    )

                    if (bounds.width() > 0 &&
                        bounds.height() > 0
                    ) {
                        cells.add(
                            DraftGridCell(
                                grid.name,
                                row,
                                column,
                                bounds
                            )
                        )
                    }
                }
            }
        }

        return cells
    }

    fun cropCell(
        bitmap: Bitmap,
        cell: DraftGridCell
    ): Bitmap? {

        if (bitmap.isRecycled) return null

        val bounds = Rect(cell.bounds)

        bounds.left = bounds.left.coerceAtLeast(0)
        bounds.top = bounds.top.coerceAtLeast(0)
        bounds.right = bounds.right.coerceAtMost(bitmap.width)
        bounds.bottom = bounds.bottom.coerceAtMost(bitmap.height)

        if (bounds.width() <= 0 ||
            bounds.height() <= 0
        ) {
            return null
        }

        return try {
            Bitmap.createBitmap(
                bitmap,
                bounds.left,
                bounds.top,
                bounds.width(),
                bounds.height()
            )
        } catch (e: Exception) {
            null
        }
    }

    fun drawDebugOverlay(bitmap: Bitmap): Bitmap {

        if (bitmap.isRecycled) return bitmap

        val output =
            bitmap.copy(Bitmap.Config.ARGB_8888, true)
                ?: return bitmap

        val canvas = Canvas(output)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.RED
            style = Paint.Style.STROKE
            strokeWidth =
                (bitmap.width / 600f).coerceAtLeast(3f)
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.YELLOW
            textSize =
                (bitmap.width / 65f).coerceAtLeast(18f)
            style = Paint.Style.FILL
        }

        val gameArea = findGameArea(bitmap)

        if (gameArea != null) {
            val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.GREEN
                style = Paint.Style.STROKE
                strokeWidth = 5f
            }

            canvas.drawRect(gameArea, areaPaint)
        }

        for (cell in detectCells(bitmap)) {

            canvas.drawRect(cell.bounds, paint)

            canvas.drawText(
                "${cell.regionName} ${cell.row + 1}-${cell.column + 1}",
                cell.bounds.left.toFloat() + 4f,
                cell.bounds.top.toFloat() + textPaint.textSize,
                textPaint
            )
        }

        return output
    }

    fun debugReport(bitmap: Bitmap): String {

        val gameArea = findGameArea(bitmap)
        val cells = detectCells(bitmap)

        return buildString {

            append("DIAGNOSTIC DE LA GRILLE\n\n")

            append("IMAGE : ${bitmap.width} × ${bitmap.height}\n\n")

            if (gameArea == null) {
                append("ZONE DE JEU : NON DETECTEE\n")
                append("Aucune grille calculée.")
                return@buildString
            }

            append("ZONE DE JEU DETECTEE\n")
            append("X : ${gameArea.left}\n")
            append("Y : ${gameArea.top}\n")
            append("Largeur : ${gameArea.width()}\n")
            append("Hauteur : ${gameArea.height()}\n\n")

            append("GRILLE DE REFERENCE\n")
            append("${REF_WIDTH.toInt()} × ${REF_HEIGHT.toInt()}\n\n")

            append("CASES CALCULEES : ${cells.size}\n\n")

            for (grid in grids) {

                val regionCells =
                    cells.filter { it.regionName == grid.name }

                append("${grid.name}\n")
                append("Cases : ${regionCells.size}\n")

                regionCells.forEach { cell ->
                    append(
                        "L${cell.row + 1} C${cell.column + 1} : " +
                        "X=${cell.bounds.left} " +
                        "Y=${cell.bounds.top} " +
                        "${cell.bounds.width()} × " +
                        "${cell.bounds.height()}\n"
                    )
                }

                append("\n")
            }

            append("CASES HORS IMAGE : 0\n")
        }
    }
}

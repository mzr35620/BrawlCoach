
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
        GridSpec("CENTRALE", 694f, 145f, 140f, 99f, 5f, 3f, 6, 3),
        GridSpec("TIR_ELITE", 1300f, 145f, 142f, 99f, 5f, 3f, 6, 2),
        GridSpec("ARTILLERIE", 1617f, 145f, 136f, 99f, 5f, 3f, 6, 2)
    )

    /**
     * Repère automatiquement la zone colorée du jeu
     * dans une capture contenant des bandes noires.
     */
    fun detectGameBounds(bitmap: Bitmap): Rect? {

        if (
            bitmap.isRecycled ||
            bitmap.width <= 0 ||
            bitmap.height <= 0
        ) return null

        val width = bitmap.width
        val height = bitmap.height

        val rowCounts = IntArray(height)

        for (y in 0 until height) {
            var count = 0

            for (x in 0 until width step 3) {
                val color = bitmap.getPixel(x, y)

                val red = Color.red(color)
                val green = Color.green(color)
                val blue = Color.blue(color)

                val maximum = maxOf(red, green, blue)
                val minimum = minOf(red, green, blue)

                if (
                    maximum > 85 &&
                    maximum - minimum > 45
                ) {
                    count++
                }
            }

            rowCounts[y] = count
        }

        val minimumRowPixels = (width / 3 * 0.015f)
            .toInt()
            .coerceAtLeast(5)

        var top = -1
        var bottom = -1

        for (y in rowCounts.indices) {
            if (rowCounts[y] >= minimumRowPixels) {
                if (top == -1) top = y
                bottom = y
            }
        }

        if (top == -1 || bottom <= top) return null

        var left = width
        var right = 0

        val minimumColumnPixels =
            ((bottom - top) / 3 * 0.015f)
                .toInt()
                .coerceAtLeast(3)

        for (x in 0 until width step 3) {
            var count = 0

            for (y in top..bottom step 3) {
                val color = bitmap.getPixel(x, y)

                val red = Color.red(color)
                val green = Color.green(color)
                val blue = Color.blue(color)

                val maximum = maxOf(red, green, blue)
                val minimum = minOf(red, green, blue)

                if (
                    maximum > 85 &&
                    maximum - minimum > 45
                ) {
                    count++
                }
            }

            if (count >= minimumColumnPixels) {
                left = minOf(left, x)
                right = maxOf(right, x)
            }
        }

        if (right <= left) return null

        val marginX = ((right - left) * 0.01f).toInt()
        val marginY = ((bottom - top) * 0.01f).toInt()

        return Rect(
            (left - marginX).coerceAtLeast(0),
            (top - marginY).coerceAtLeast(0),
            (right + marginX).coerceAtMost(width),
            (bottom + marginY).coerceAtMost(height)
        )
    }

    fun detectCells(bitmap: Bitmap): List<DraftGridCell> {

        if (bitmap.isRecycled) return emptyList()

        val gameBounds = detectGameBounds(bitmap)
            ?: return emptyList()

        val gameWidth = gameBounds.width().toFloat()
        val gameHeight = gameBounds.height().toFloat()

        val scaleX = gameWidth / REF_WIDTH
        val scaleY = gameHeight / REF_HEIGHT

        val cells = mutableListOf<DraftGridCell>()

        for (grid in grids) {
            for (row in 0 until grid.rows) {
                for (column in 0 until grid.columns) {

                    val left =
                        gameBounds.left +
                        (grid.left + column *
                            (grid.cellWidth + grid.gapX)) * scaleX

                    val top =
                        gameBounds.top +
                        (grid.top + row *
                            (grid.cellHeight + grid.gapY)) * scaleY

                    val right =
                        left + grid.cellWidth * scaleX

                    val bottom =
                        top + grid.cellHeight * scaleY

                    val bounds = Rect(
                        left.toInt().coerceIn(0, bitmap.width),
                        top.toInt().coerceIn(0, bitmap.height),
                        right.toInt().coerceIn(0, bitmap.width),
                        bottom.toInt().coerceIn(0, bitmap.height)
                    )

                    if (
                        bounds.width() > 0 &&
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

        if (bounds.width() <= 0 || bounds.height() <= 0) {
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

        val gameBounds = detectGameBounds(bitmap)

        val gamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.GREEN
            style = Paint.Style.STROKE
            strokeWidth = (bitmap.width / 400f).coerceAtLeast(3f)
        }

        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.RED
            style = Paint.Style.STROKE
            strokeWidth = (bitmap.width / 600f).coerceAtLeast(2f)
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.YELLOW
            textSize = (bitmap.width / 65f).coerceAtLeast(18f)
        }

        gameBounds?.let {
            canvas.drawRect(it, gamePaint)
        }

        for (cell in detectCells(bitmap)) {
            canvas.drawRect(cell.bounds, cellPaint)

            canvas.drawText(
                "${cell.regionName} ${cell.row + 1}-${cell.column + 1}",
                cell.bounds.left.toFloat() + 3f,
                cell.bounds.top.toFloat() + textPaint.textSize,
                textPaint
            )
        }

        return output
    }

    fun debugReport(bitmap: Bitmap): String {

        val gameBounds = detectGameBounds(bitmap)
        val cells = detectCells(bitmap)

        return buildString {

            append("DIAGNOSTIC DE LA GRILLE\n\n")
            append("Image : ${bitmap.width} × ${bitmap.height}\n")

            if (gameBounds == null) {
                append("ZONE DU JEU : NON DETECTEE\n")
                append("Cases calculées : 0\n")
                return@buildString
            }

            append("ZONE DU JEU\n")
            append("X : ${gameBounds.left}\n")
            append("Y : ${gameBounds.top}\n")
            append("Largeur : ${gameBounds.width()}\n")
            append("Hauteur : ${gameBounds.height()}\n\n")

            append("GRILLE DE REFERENCE\n")
            append("${REF_WIDTH.toInt()} × ${REF_HEIGHT.toInt()}\n\n")

            append("CASES CALCULEES : ${cells.size}\n\n")

            for (grid in grids) {

                val regionCells =
                    cells.filter { it.regionName == grid.name }

                append("${grid.name} : ${regionCells.size} cases\n")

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
        }
    }
}

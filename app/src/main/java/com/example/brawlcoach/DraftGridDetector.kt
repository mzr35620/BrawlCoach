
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

    fun detectCells(bitmap: Bitmap): List<DraftGridCell> {

        if (
            bitmap.isRecycled ||
            bitmap.width <= 0 ||
            bitmap.height <= 0
        ) {
            return emptyList()
        }

        val scaleX = bitmap.width / REF_WIDTH
        val scaleY = bitmap.height / REF_HEIGHT

        val cells = mutableListOf<DraftGridCell>()

        for (grid in grids) {

            for (row in 0 until grid.rows) {

                for (column in 0 until grid.columns) {

                    val left =
                        (grid.left + column *
                            (grid.cellWidth + grid.gapX)) * scaleX

                    val top =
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

        if (
            bounds.width() <= 0 ||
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

        for (cell in detectCells(bitmap)) {

            canvas.drawRect(
                cell.bounds,
                paint
            )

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

        val cells = detectCells(bitmap)

        val scaleX = bitmap.width / REF_WIDTH
        val scaleY = bitmap.height / REF_HEIGHT

        return buildString {

            append("DIAGNOSTIC DE LA GRILLE\n\n")

            append("IMAGE REÇUE\n")
            append("Largeur : ${bitmap.width}\n")
            append("Hauteur : ${bitmap.height}\n")
            append("Orientation : ")

            append(
                if (bitmap.width > bitmap.height) {
                    "PAYSAGE\n\n"
                } else {
                    "PORTRAIT\n\n"
                }
            )

            append("ÉCHELLE\n")
            append("Scale X : $scaleX\n")
            append("Scale Y : $scaleY\n\n")

            append("GRILLE DE RÉFÉRENCE\n")
            append("${REF_WIDTH.toInt()} × ${REF_HEIGHT.toInt()}\n\n")

            append("CASES CALCULÉES : ${cells.size}\n\n")

            for (grid in grids) {

                val regionCells =
                    cells.filter {
                        it.regionName == grid.name
                    }

                append("${grid.name}\n")
                append("Cases : ${regionCells.size}\n")

                append(
                    "Dimensions théoriques : " +
                    "${(grid.cellWidth * scaleX).toInt()} × " +
                    "${(grid.cellHeight * scaleY).toInt()}\n"
                )

                regionCells.forEach { cell ->

                    append(
                        "L${cell.row + 1} C${cell.column + 1} : "
                    )

                    append(
                        "X=${cell.bounds.left} "
                    )

                    append(
                        "Y=${cell.bounds.top} "
                    )

                    append(
                        "${cell.bounds.width()} × " +
                        "${cell.bounds.height()}\n"
                    )
                }

                append("\n")
            }

            val outside = cells.count {
                it.bounds.left < 0 ||
                it.bounds.top < 0 ||
                it.bounds.right > bitmap.width ||
                it.bounds.bottom > bitmap.height
            }

            append("CASES HORS IMAGE : $outside\n")
        }
    }
}

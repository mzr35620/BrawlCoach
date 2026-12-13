
package com.example.brawlcoach

import android.graphics.Bitmap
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
            name = "CENTRALE",
            left = 694f,
            top = 145f,
            cellWidth = 140f,
            cellHeight = 99f,
            gapX = 5f,
            gapY = 3f,
            rows = 6,
            columns = 3
        ),

        GridSpec(
            name = "TIR_ELITE",
            left = 1300f,
            top = 145f,
            cellWidth = 142f,
            cellHeight = 99f,
            gapX = 5f,
            gapY = 3f,
            rows = 6,
            columns = 2
        ),

        GridSpec(
            name = "ARTILLERIE",
            left = 1617f,
            top = 145f,
            cellWidth = 136f,
            cellHeight = 99f,
            gapX = 5f,
            gapY = 3f,
            rows = 6,
            columns = 2
        )
    )

    fun detectCells(bitmap: Bitmap): List<DraftGridCell> {

        if (bitmap.isRecycled ||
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

                    val left = (
                        grid.left +
                        column * (grid.cellWidth + grid.gapX)
                    ) * scaleX

                    val top = (
                        grid.top +
                        row * (grid.cellHeight + grid.gapY)
                    ) * scaleY

                    val right = left + grid.cellWidth * scaleX
                    val bottom = top + grid.cellHeight * scaleY

                    val bounds = Rect(
                        left.toInt(),
                        top.toInt(),
                        right.toInt().coerceAtMost(bitmap.width),
                        bottom.toInt().coerceAtMost(bitmap.height)
                    )

                    if (bounds.width() > 0 && bounds.height() > 0) {
                        cells.add(
                            DraftGridCell(
                                regionName = grid.name,
                                row = row,
                                column = column,
                                bounds = bounds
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

        return Bitmap.createBitmap(
            bitmap,
            bounds.left,
            bounds.top,
            bounds.width(),
            bounds.height()
        )
    }

    fun debugReport(bitmap: Bitmap): String {

        val cells = detectCells(bitmap)

        val report = StringBuilder()

        report.append("DIAGNOSTIC DE LA GRILLE\n\n")
        report.append("Image : ${bitmap.width} × ${bitmap.height}\n")
        report.append("Cases calculées : ${cells.size}\n\n")

        cells.groupBy { it.regionName }.forEach { (region, items) ->
            report.append("$region : ${items.size} cases\n")
        }

        report.append("\nPREMIÈRE CASE :\n")

        cells.firstOrNull()?.let {
            report.append("X=${it.bounds.left}, Y=${it.bounds.top}\n")
            report.append(
                "Largeur=${it.bounds.width()}, " +
                "Hauteur=${it.bounds.height()}"
            )
        }

        return report.toString()
    }
}

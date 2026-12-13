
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
        val horizontalGap: Float,
        val verticalGap: Float,
        val rows: Int,
        val columns: Int
    )

    // Repères initiaux tirés de la capture de draft fournie.
    private val grids = listOf(

        GridSpec(
            name = "CENTRALE",
            left = 694f,
            top = 145f,
            cellWidth = 140f,
            cellHeight = 99f,
            horizontalGap = 5f,
            verticalGap = 3f,
            rows = 6,
            columns = 3
        ),

        GridSpec(
            name = "TIR_ELITE",
            left = 1300f,
            top = 145f,
            cellWidth = 142f,
            cellHeight = 99f,
            horizontalGap = 5f,
            verticalGap = 3f,
            rows = 6,
            columns = 2
        ),

        GridSpec(
            name = "ARTILLERIE",
            left = 1617f,
            top = 145f,
            cellWidth = 136f,
            cellHeight = 99f,
            horizontalGap = 5f,
            verticalGap = 3f,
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

                    val left =
                        grid.left +
                        column * (grid.cellWidth + grid.horizontalGap)

                    val top =
                        grid.top +
                        row * (grid.cellHeight + grid.verticalGap)

                    val rect = Rect(
                        (left * scaleX).toInt(),
                        (top * scaleY).toInt(),
                        ((left + grid.cellWidth) * scaleX).toInt(),
                        ((top + grid.cellHeight) * scaleY).toInt()
                    )

                    rect.left = rect.left.coerceIn(0, bitmap.width)
                    rect.top = rect.top.coerceIn(0, bitmap.height)
                    rect.right = rect.right.coerceIn(0, bitmap.width)
                    rect.bottom = rect.bottom.coerceIn(0, bitmap.height)

                    if (rect.width() > 0 && rect.height() > 0) {
                        cells.add(
                            DraftGridCell(
                                regionName = grid.name,
                                row = row,
                                column = column,
                                bounds = rect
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

        val rect = Rect(cell.bounds)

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

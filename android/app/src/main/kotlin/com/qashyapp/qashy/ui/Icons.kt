package com.qashyapp.qashy.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Line icons on a 24 grid. Drawn here, so the app needs no icon library. */
object Icons {
    val home = line("M3 11l9-7 9 7v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z")
    val budget = line("M4 18a8 8 0 1 1 16 0M12 18l4-5")
    val subs = line("M17 2l4 4-4 4M3 11V9a3 3 0 0 1 3-3h15M7 22l-4-4 4-4M21 13v2a3 3 0 0 1-3 3H3")
    val settings = line("M4 6h9M17 6h3M4 12h3M11 12h9M4 18h11M19 18h1M15 4v4M9 10v4M17 16v4")
    val back = line("M15 5l-7 7 7 7", width = 2.4f)
    val forward = line("M9 5l7 7-7 7", width = 2.4f)
    val check = line("M5 12.5l4.5 4.5L19 7.5", width = 3f)
    val phone = line("M9 2.5h6a3 3 0 0 1 3 3v13a3 3 0 0 1-3 3H9a3 3 0 0 1-3-3v-13a3 3 0 0 1 3-3zM9.5 12l2 2 3.5-4", width = 2f)
    val lock = line("M8 10h8a3.5 3.5 0 0 1 3.5 3.5v4A3.5 3.5 0 0 1 16 21H8a3.5 3.5 0 0 1-3.5-3.5v-4A3.5 3.5 0 0 1 8 10zM8 10V7.5a4 4 0 0 1 8 0V10", width = 2f)

    private fun line(path: String, width: Float = 1.9f): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()
}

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
    val down = line("M6 9l6 6 6-6", width = 2.4f)
    val forward = line("M9 5l7 7-7 7", width = 2.4f)
    val check = line("M5 12.5l4.5 4.5L19 7.5", width = 3f)
    val pencil = line("M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4", width = 2f)
    val grip = line("M5 8h14M5 12h14M5 16h14", width = 2f)
    val phone = line("M9 2.5h6a3 3 0 0 1 3 3v13a3 3 0 0 1-3 3H9a3 3 0 0 1-3-3v-13a3 3 0 0 1 3-3zM9.5 12l2 2 3.5-4", width = 2f)
    val device = line("M8 2h8a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2zM11 18h2", width = 2f)
    val sync = line("M20 11a8 8 0 0 0-14.3-4.9L4 8M4 4v4h4M4 13a8 8 0 0 0 14.3 4.9L20 16M20 20v-4h-4", width = 2.2f)
    val lock = line("M8 10h8a3.5 3.5 0 0 1 3.5 3.5v4A3.5 3.5 0 0 1 16 21H8a3.5 3.5 0 0 1-3.5-3.5v-4A3.5 3.5 0 0 1 8 10zM8 10V7.5a4 4 0 0 1 8 0V10", width = 2f)

    val backspace = line("M9 5h12a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H9l-7-7zM12.5 9.5l5 5M17.5 9.5l-5 5", width = 2f)
    val plus = line("M12 5v14M5 12h14", width = 2.6f)
    val search = line("M10.5 4a6.5 6.5 0 1 1 0 13a6.5 6.5 0 0 1 0-13zM15.5 15.5L20 20", width = 2.2f)
    val calendar = line("M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2zM3 10h18M8 3v4M16 3v4", width = 2f)
    val image = line("M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM3 16l5-5 4 4 3-3 6 6M15.5 9h.01", width = 2f)

    val warning = line("M10.3 4.2 2.6 17.5A2 2 0 0 0 4.3 20.5h15.4a2 2 0 0 0 1.7-3L13.7 4.2a2 2 0 0 0-3.4 0zM12 9.5v4M12 17h.01", width = 2.2f)
    val bellOff = line("M9 4.6A6 6 0 0 1 18 10c0 2.6.5 4.4 1.2 5.6M6.3 8.2C6.1 8.8 6 9.4 6 10c0 4-1.6 6-2 6.5h12.5M10 20a2.2 2.2 0 0 0 4 0M3 3l18 18", width = 2.2f)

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

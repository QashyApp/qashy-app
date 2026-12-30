package com.qashyapp.qashy.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp

/**
 * The room things take. [compact] is 0 for roomy, as the app was first drawn, 1 for compact, and in
 * between while one turns into the other.
 */
@Immutable
class Room(val compact: Float) {
    /** From the screen's sides. */
    val side = lerp(20.dp, 14.dp, compact)

    /** Between one row and the next. */
    val gap = lerp(8.dp, 5.dp, compact)

    /** The least a row stands, and what is inside it beside and above what it holds. */
    val row = lerp(68.dp, 52.dp, compact)
    val rowSide = lerp(16.dp, 12.dp, compact)
    val rowPad = lerp(8.dp, 4.dp, compact)

    /** A logo's tile in a row. */
    val logo = lerp(42.dp, 34.dp, compact)

    /** Above a heading. */
    val section = lerp(22.dp, 14.dp, compact)

    /** A budget's card on Home. */
    val card = lerp(196.dp, 150.dp, compact)

    /** Above a screen's title. */
    val top = lerp(24.dp, 16.dp, compact)

    /** The ring on Home. */
    val ring = lerp(108.dp, 90.dp, compact)

    /** The big figure on Home, a long one, and the total on Subs, and a long one. */
    val figure = lerp(62.sp, 48.sp, compact)
    val longFigure = lerp(46.sp, 40.sp, compact)
    val total = lerp(46.sp, 38.sp, compact)
    val longTotal = lerp(38.sp, 32.sp, compact)

    /** The total's size, smaller once the figure grows past eight characters. */
    fun totalFor(figure: String) = if (figure.length > 8) longTotal else total

    /** Between cards, and inside one. */
    val between = lerp(12.dp, 8.dp, compact)
    val inside = lerp(18.dp, 14.dp, compact)
}

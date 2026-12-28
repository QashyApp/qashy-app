package com.qashyapp.qashy.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.qashyapp.qashy.data.Corners

/**
 * How round a corner is under these, given how round it is under [Corners.Round]. The app writes its
 * corners at those sizes, so this is the one place that turns them softer and sharper. Slivers, such
 * as the ends of a bar, stay as they are.
 */
fun Corners.of(round: Dp): Dp = when {
    this == Corners.Round || round < 8.dp -> round
    round >= 32.dp -> if (this == Corners.Soft) 20.dp else 8.dp
    round >= 22.dp -> if (this == Corners.Soft) 16.dp else 8.dp
    else -> minOf(round, if (this == Corners.Soft) 11.dp else 5.dp)
}

/** The same, on the way from one to another. [at] counts them: 0 is Round, 1.5 is from Soft halfway to Sharp. */
fun corner(round: Dp, at: Float): Dp {
    val from = Corners.entries[at.toInt().coerceIn(0, Corners.entries.lastIndex)]
    val to = Corners.entries[(from.ordinal + 1).coerceAtMost(Corners.entries.lastIndex)]
    return lerp(from.of(round), to.of(round), (at - from.ordinal).coerceIn(0f, 1f))
}

/** A shape whose corners follow the look. */
@Composable
@ReadOnlyComposable
fun rounded(round: Dp) = RoundedCornerShape(Qashy.corner(round))

/** Material's own shapes, which its sheets and dialogs are drawn with. Under Round they are its defaults. */
internal fun materialShapes(corners: Corners) = Shapes(
    extraSmall = RoundedCornerShape(corners.of(4.dp)),
    small = RoundedCornerShape(corners.of(8.dp)),
    medium = RoundedCornerShape(corners.of(12.dp)),
    large = RoundedCornerShape(corners.of(16.dp)),
    // A sheet is large enough to stay rounder than a card.
    extraLarge = RoundedCornerShape(
        when (corners) {
            Corners.Round -> 28.dp
            Corners.Soft -> 20.dp
            Corners.Sharp -> 12.dp
        },
    ),
)

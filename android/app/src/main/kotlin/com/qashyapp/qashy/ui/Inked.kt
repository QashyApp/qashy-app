package com.qashyapp.qashy.ui

import android.os.SystemClock
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil

/**
 * Draws what lies over the drop in [color] and the rest as it is, so that letters and icons change
 * color exactly where the glass is, half a letter at a time. [drop] is where it lies just now, in
 * [shape]; null draws everything as it is.
 */
@Composable
internal fun Modifier.inked(color: Color, shape: Shape, drop: () -> Rect?): Modifier {
    val layer = rememberGraphicsLayer()
    return drawWithCache {
        val path = Path()
        val tint = ColorFilter.tint(color)
        onDrawWithContent {
            val at = drop()
            if (at == null) {
                drawContent()
                return@onDrawWithContent
            }
            path.reset()
            path.addOutline(shape.createOutline(at.size, layoutDirection, this))
            path.translate(at.topLeft)
            clipPath(path, ClipOp.Difference) { this@onDrawWithContent.drawContent() }
            // The same again in one color, inside the drop only: no more than that is kept.
            val within = IntSize(ceil(at.width).toInt(), ceil(at.height).toInt())
            layer.colorFilter = tint
            layer.record(size = within) {
                translate(-at.left, -at.top) { this@onDrawWithContent.drawContent() }
            }
            clipPath(path) { translate(at.left, at.top) { drawLayer(layer) } }
        }
    }
}

/** A letter run or an icon a drop can pass: where it was laid out, and for words, how. */
internal class Ridge {
    var at: LayoutCoordinates? = null
    var text: TextLayoutResult? = null
}

/**
 * The letters and icons of a row, felt as a finger takes the drop over them: a light tick each time
 * either of its edges passes the middle of one, like a finger run along ridges.
 */
internal class Ridges(private val view: View) {
    private val all = mutableSetOf<Ridge>()

    /** What holds them all, which the drop's place is measured in. */
    var room: LayoutCoordinates? = null

    /** Whether a finger is taking the drop along. Only then is anything felt. */
    var live = false

    private var passed = 0L
    private var ticked = 0L

    fun add(ridge: Ridge) {
        all += ridge
    }

    fun remove(ridge: Ridge) {
        all -= ridge
    }

    /** The drop now lies at [drop]. */
    fun under(drop: Rect) {
        if (!live) return run { passed = -1L }
        val from = room?.takeIf { it.isAttached } ?: return
        var left = 0
        var right = 0
        fun count(spot: Offset) {
            if (spot.y !in drop.top..drop.bottom) return
            if (spot.x < drop.left) left++
            if (spot.x < drop.right) right++
        }
        for (ridge in all) {
            val at = ridge.at?.takeIf { it.isAttached } ?: continue
            val words = ridge.text
            if (words == null) {
                count(from.localPositionOf(at, Offset(at.size.width / 2f, at.size.height / 2f)))
            } else {
                val text = words.layoutInput.text
                for (i in text.indices) {
                    if (!text[i].isWhitespace()) count(from.localPositionOf(at, words.getBoundingBox(i).center))
                }
            }
        }
        // Both counts in one, to see whether either changed.
        val now = left.toLong() shl 32 or right.toLong()
        val time = SystemClock.uptimeMillis()
        // No closer together than can be told apart.
        if (passed >= 0 && now != passed && time - ticked >= 15) {
            ticked = time
            view.performHapticFeedback(Haptics.ridge)
        }
        passed = now
    }
}

/** The rows' ridges, when letters follow the glass; otherwise none. */
@Composable
internal fun rememberRidges(follows: Boolean): Ridges? {
    val view = LocalView.current
    val ridges = remember(view) { Ridges(view) }
    return ridges.takeIf { follows }
}

/** One of [ridges], for as long as it is shown. */
@Composable
internal fun rememberRidge(ridges: Ridges?): Ridge {
    val ridge = remember { Ridge() }
    DisposableEffect(ridges) {
        ridges?.add(ridge)
        onDispose { ridges?.remove(ridge) }
    }
    return ridge
}

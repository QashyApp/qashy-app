package com.qashyapp.qashy.home

import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.budget.Standing
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rounded
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The budget as a ring that fills with what is spent. The short line across it marks where even
 * spending would be by today; a month that is over has none.
 */
@Composable
fun RingCard(standing: Standing, title: String, note: String, spoken: String) {
    val share = standing.share.coerceIn(0f, 1f)
    // It fills the first time it is seen, and is simply there when it is scrolled back to.
    var filled by rememberSaveable { mutableStateOf(false) }
    val sweep = remember { Animatable(if (filled) share else 0f) }
    LaunchedEffect(share) {
        filled = true
        sweep.animateTo(share, spring(dampingRatio = 0.75f, stiffness = 120f))
    }

    Row(
        Modifier
            .fillMaxWidth()
            .pane(Qashy.colors.well, rounded(32.dp))
            .heightIn(min = Qashy.room.card)
            .padding(horizontal = Qashy.room.rowSide + 4.dp, vertical = Qashy.room.inside - 2.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Box(Modifier.size(Qashy.room.ring), contentAlignment = Alignment.Center) {
            val track = Qashy.colors.trackOnWell
            val fill = if (standing.left < 0) Qashy.colors.over else Qashy.colors.mark
            val ink = Qashy.colors.ink
            // Under glass the filled part gives off a little light.
            val glows = Qashy.glass != null
            val halo = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND } }
            Canvas(Modifier.fillMaxSize()) {
                // Drawn on a grid of 200.
                val unit = size.width / 200f
                val inset = 14 * unit
                val box = Size(size.width - 2 * inset, size.height - 2 * inset)
                val corner = Offset(inset, inset)
                drawArc(track, 0f, 360f, false, corner, box, style = Stroke(22 * unit))
                if (sweep.value > 0f) {
                    if (glows) {
                        halo.strokeWidth = 22 * unit
                        halo.color = fill.toArgb()
                        halo.setShadowLayer(7.dp.toPx(), 0f, 0f, fill.copy(alpha = 0.7f).toArgb())
                        drawContext.canvas.nativeCanvas.drawArc(inset, inset, size.width - inset, size.height - inset, -90f, sweep.value * 360, false, halo)
                    }
                    drawArc(fill, -90f, sweep.value * 360, false, corner, box, style = Stroke(22 * unit, cap = StrokeCap.Round))
                }
                standing.elapsed?.let { elapsed ->
                    val angle = elapsed * 2 * PI - PI / 2
                    fun at(radius: Float) = Offset(
                        center.x + (radius * unit * cos(angle)).toFloat(),
                        center.y + (radius * unit * sin(angle)).toFloat(),
                    )
                    drawLine(ink, at(71f), at(99f), strokeWidth = 5 * unit, cap = StrokeCap.Round)
                }
            }
            Text(
                "${(standing.share * 100).roundToInt()}%",
                // Clear of the ring, however large the phone's text.
                Modifier.padding(horizontal = 16.dp),
                style = QashyText.number,
                maxLines = 1,
                // Far over budget with large text, a long figure shrinks rather than lose its sign.
                autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 21.sp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(note, color = Qashy.colors.muted, fontSize = 13.sp)
        }
    }
}

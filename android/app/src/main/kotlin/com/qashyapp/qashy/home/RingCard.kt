package com.qashyapp.qashy.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.budget.Standing
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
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
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(share) { sweep.animateTo(share, spring(dampingRatio = 0.75f, stiffness = 120f)) }

    Row(
        Modifier
            .fillMaxWidth()
            .background(Qashy.colors.well, RoundedCornerShape(32.dp))
            .heightIn(min = 196.dp)
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Box(Modifier.size(108.dp), contentAlignment = Alignment.Center) {
            val track = Qashy.colors.line
            val fill = if (standing.left < 0) Qashy.colors.over else Qashy.colors.accent
            val ink = Qashy.colors.ink
            Canvas(Modifier.size(108.dp)) {
                // Drawn on a grid of 200.
                val unit = size.width / 200f
                val inset = 14 * unit
                val box = Size(size.width - 2 * inset, size.height - 2 * inset)
                val corner = Offset(inset, inset)
                drawArc(track, 0f, 360f, false, corner, box, style = Stroke(22 * unit))
                if (sweep.value > 0f) {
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
                style = QashyText.number,
                fontSize = 21.sp,
                maxLines = 1,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(note, color = Qashy.colors.muted, fontSize = 13.sp)
        }
    }
}

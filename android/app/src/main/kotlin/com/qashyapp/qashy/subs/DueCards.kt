package com.qashyapp.qashy.subs

import com.qashyapp.qashy.theme.held
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.db.Category
import com.qashyapp.qashy.db.uncategorized
import com.qashyapp.qashy.logo.LogoTile
import com.qashyapp.qashy.money.formatMoney
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.QashyText
import com.qashyapp.qashy.theme.rounded
import com.qashyapp.qashy.ui.STILL_HERE_MILLIS
import com.qashyapp.qashy.ui.rememberAccepted
import com.qashyapp.qashy.ui.rememberConfirm
import com.qashyapp.qashy.ui.shortDate
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CARD: Shape
    @Composable get() = rounded(22.dp)

/** What a charge comes to: in the home currency once there is a rate, in its own until then. */
fun SubItem.amount(home: String): String =
    this.home?.let { formatMoney(it, home) } ?: formatMoney(sub.priceMinor, sub.currency)

fun SubItem.title(category: Category?): String = sub.name.ifEmpty { category?.name ?: uncategorized.name }

/** A charge waiting on Home, to be marked paid or skipped. A tap elsewhere on it edits. */
@Composable
fun DueCard(
    item: SubItem,
    category: Category?,
    today: LocalDate,
    home: String,
    onPaid: () -> Unit,
    onSkip: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val due = item.sub.due
    val day = when (due) {
        today -> stringResource(R.string.today)
        today.minusDays(1) -> stringResource(R.string.yesterday)
        else -> shortDate(due, today)
    }
    val room = Qashy.room
    SlideAway(modifier.padding(bottom = room.gap)) { leave ->
        // One row, unless large text or a narrow screen would cut the price: then the buttons go below.
        FlowRow(
            Modifier
                .fillMaxWidth()
                .pane(Qashy.colors.card, CARD)
                .border(1.5.dp, Qashy.colors.mark, CARD)
                .heightIn(min = room.row + 4.dp)
                .padding(start = room.rowSide - 2.dp, end = 10.dp, top = room.rowPad, bottom = room.rowPad),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            val title = item.title(category)
            Row(
                Modifier.weight(1f).clickable(onClickLabel = stringResource(R.string.edit), onClick = onEdit),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LogoTile(item.sub.logo ?: category?.logo, title, room.logo, radius = 15.dp)
                Column {
                    Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // It asks for the whole line, as a row that may wrap only makes room for the longest word.
                    Text("$day, ${item.amount(home)}", Modifier.width(IntrinsicSize.Max), color = Qashy.colors.muted, fontSize = 13.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PaidButton(40.dp) { leave(1) { onPaid() } }
                TextAction(stringResource(R.string.skip_charge), Color.Transparent, Qashy.colors.muted, 40.dp, 8.dp) {
                    leave(-1) { onSkip() }
                }
            }
        }
    }
}

@Composable
internal fun PaidButton(height: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val confirm = rememberConfirm()
    TextAction(stringResource(R.string.mark_paid), Qashy.colors.accent, Qashy.colors.onAccent, height, 16.dp, modifier) {
        confirm()
        onClick()
    }
}

@Composable
internal fun TextAction(
    text: String,
    fill: Color,
    ink: Color,
    height: Dp,
    padding: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = rounded(height / 2)
    Box(
        modifier
            .heightIn(min = height)
            .held(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .pane(fill, shape, filled = fill == Qashy.colors.accent)
            .padding(horizontal = padding),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = ink, fontWeight = FontWeight.ExtraBold, style = QashyText.number, fontSize = 14.sp)
    }
}

/** A card that slides off the way it was answered, and only then does what was asked. */
@Composable
internal fun SlideAway(
    modifier: Modifier = Modifier,
    content: @Composable (leave: (direction: Int, then: () -> Unit) -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val accepted = rememberAccepted()
    val gone = remember { Animatable(0f) }
    var leaving by remember { mutableStateOf(false) }
    Box(
        modifier.graphicsLayer {
            translationX = gone.value * size.width
            alpha = 1 - abs(gone.value)
        },
    ) {
        content { direction, then ->
            // One answer only, however fast the taps.
            if (!leaving) {
                leaving = true
                accepted.take(then)
                scope.launch {
                    gone.animateTo(direction.toFloat(), tween(260))
                    accepted.carryOut()
                    // Still here a moment later: it didn't work after all, so it comes back.
                    delay(STILL_HERE_MILLIS)
                    gone.animateTo(0f)
                    leaving = false
                }
            }
        }
    }
}

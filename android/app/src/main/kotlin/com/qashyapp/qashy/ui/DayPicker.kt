package com.qashyapp.qashy.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.held
import com.qashyapp.qashy.theme.pane
import com.qashyapp.qashy.theme.rounded
import java.time.LocalDate

private const val MILLIS_PER_DAY = 86_400_000L

/**
 * A sheet's day, as a button under the amount that opens [DayPicker]. [what] names the day aloud
 * where the sheet around it doesn't say.
 */
@Composable
fun DateChip(day: LocalDate, today: LocalDate, onClick: () -> Unit, modifier: Modifier = Modifier, what: String? = null) {
    val date = when (day) {
        today -> stringResource(R.string.today)
        today.minusDays(1) -> stringResource(R.string.yesterday)
        else -> shortDate(day, today)
    }
    val spoken = what?.let { stringResource(R.string.named_day, it, date) }
    Row(
        modifier
            .heightIn(min = 40.dp)
            .held(rounded(20.dp))
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.pick_date), onClick = onClick)
            .pane(Qashy.colors.well, rounded(20.dp))
            .padding(horizontal = 14.dp)
            .then(spoken?.let { Modifier.semantics { contentDescription = it } } ?: Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.calendar, contentDescription = null, Modifier.size(18.dp))
        Text(date, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

/** Android's date picker in the app's colours. Only days from [first] to [last] can be picked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayPicker(
    day: LocalDate,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    first: LocalDate? = null,
    last: LocalDate? = null,
) {
    // The picker counts in UTC milliseconds, which keeps a calendar day a calendar day.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = day.toEpochDay() * MILLIS_PER_DAY,
        selectableDates = remember(first, last) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val asked = Math.floorDiv(utcTimeMillis, MILLIS_PER_DAY)
                    return (first == null || asked >= first.toEpochDay()) && (last == null || asked <= last.toEpochDay())
                }

                override fun isSelectableYear(year: Int) =
                    (first == null || year >= first.year) && (last == null || year <= last.year)
            }
        },
    )
    val colors = DatePickerDefaults.colors(
        containerColor = Qashy.colors.sheet,
        todayContentColor = Qashy.colors.accentInk,
        todayDateBorderColor = Qashy.colors.accentInk,
        currentYearContentColor = Qashy.colors.accentInk,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            DialogButton(stringResource(R.string.ok), {
                state.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(Math.floorDiv(it, MILLIS_PER_DAY))) }
                    ?: onDismiss()
            })
        },
        dismissButton = { DialogButton(stringResource(R.string.cancel), onDismiss) },
        colors = colors,
    ) {
        DatePicker(state, colors = colors)
    }
}

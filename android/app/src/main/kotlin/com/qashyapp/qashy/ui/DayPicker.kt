package com.qashyapp.qashy.ui

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.qashyapp.qashy.R
import com.qashyapp.qashy.theme.Qashy
import java.time.LocalDate

private const val MILLIS_PER_DAY = 86_400_000L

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
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(Math.floorDiv(it, MILLIS_PER_DAY))) }
                    ?: onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        colors = DatePickerDefaults.colors(containerColor = Qashy.colors.sheet),
    ) {
        DatePicker(state, colors = DatePickerDefaults.colors(containerColor = Qashy.colors.sheet))
    }
}

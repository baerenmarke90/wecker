// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.reiswienudel.wecker.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Einen Tag wählen, von [from] an und höchstens ein Jahr voraus. Direkt aus Material 3. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDialog(title: String, initial: LocalDate, from: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val until = from.plusYears(1)
    // Der Kalender von Material kennt nur Mitternacht in UTC. Darum auch hier UTC, sonst verrutscht ein Tag.
    val state = rememberDatePickerState(
        maxOf(initial, from).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        yearRange = from.year..until.year,
        selectableDates = remember(from) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis.day() in from..until
                override fun isSelectableYear(year: Int) = year in from.year..until.year
            }
        },
    )
    DatePickerDialog(
        onDismiss,
        confirmButton = { TextButton({ state.selectedDateMillis?.let { onPick(it.day()) } }, enabled = state.selectedDateMillis != null) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    ) {
        DatePicker(state, Modifier.verticalScroll(rememberScrollState()), title = { Text(title, Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)) })
    }
}

private fun Long.day(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

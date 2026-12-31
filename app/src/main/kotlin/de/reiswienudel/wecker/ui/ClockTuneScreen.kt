// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import de.reiswienudel.optik.Group
import de.reiswienudel.optik.Note
import de.reiswienudel.optik.Optik
import de.reiswienudel.optik.OptikType
import de.reiswienudel.optik.Page
import de.reiswienudel.optik.SwitchRow
import de.reiswienudel.wecker.Graph
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.settings.Settings
import de.reiswienudel.wecker.widget.ClockWidget
import kotlin.math.roundToInt

/** Jeder Startbildschirm zeichnet seine Symbole anders, und bei Samsung stellt sie jeder selbst ein. Hier lässt sich die Uhr daran angleichen. */
@Composable
fun ClockTuneScreen(graph: Graph, onBack: () -> Unit) {
    val settings by graph.settings.settings.collectAsState()
    val context = LocalContext.current.applicationContext
    ClockTuneContent(settings, { graph.settings.update(it) }, { ClockWidget.refresh(context) }, onBack)
}

/** [onDone] kommt, wenn der Finger loslässt: Erst dann wird die Uhr auf dem Startbildschirm neu gezeichnet. */
@Composable
fun ClockTuneContent(settings: Settings, update: ((Settings) -> Settings) -> Unit, onDone: () -> Unit, onBack: () -> Unit) = Page(stringResource(R.string.widget_tune), onBack) {
    Note(stringResource(R.string.widget_tune_note))
    Group(
        { SliderRow(stringResource(R.string.widget_size), stringResource(R.string.percent, settings.clockSize), settings.clockSize, ClockWidget.SIZES, onDone) { new -> update { it.copy(clockSize = new) } } },
        {
            val text = if (settings.clockShift == 0) stringResource(R.string.widget_shift_none) else stringResource(if (settings.clockShift > 0) R.string.widget_lower else R.string.widget_higher, kotlin.math.abs(settings.clockShift))
            SliderRow(stringResource(R.string.widget_shift), text, settings.clockShift, ClockWidget.SHIFTS, onDone) { new -> update { it.copy(clockShift = new) } }
        },
        { SwitchRow(stringResource(R.string.widget_name), settings.clockName > 0, { on -> update { it.copy(clockName = if (on) 100 else 0) }; onDone() }) },
        if (settings.clockName == 0) null else { { SliderRow(stringResource(R.string.widget_name_size), stringResource(R.string.percent, settings.clockName), settings.clockName, ClockWidget.NAMES, onDone) { new -> update { it.copy(clockName = new) } } } },
    )
    val plain = Settings()
    TextButton(
        { update { it.copy(clockSize = plain.clockSize, clockShift = plain.clockShift, clockName = plain.clockName) }; onDone() }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        enabled = settings.clockSize != plain.clockSize || settings.clockShift != plain.clockShift || settings.clockName != plain.clockName,
    ) { Text(stringResource(R.string.widget_reset)) }
}

@Composable
private fun SliderRow(title: String, text: String, value: Int, range: IntRange, onDone: () -> Unit, onValue: (Int) -> Unit) = Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), Optik.colors.label, style = OptikType.body)
        Text(text, color = Optik.colors.secondaryLabel, style = OptikType.subhead)
    }
    Slider(value.toFloat(), { onValue(it.roundToInt()) }, Modifier.semantics { contentDescription = title; stateDescription = text }, valueRange = range.first.toFloat()..range.last.toFloat(), onValueChangeFinished = onDone)
}

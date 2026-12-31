// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.reiswienudel.optik.GroupSegment
import de.reiswienudel.optik.OptikSize
import de.reiswienudel.optik.OptikType
import de.reiswienudel.wecker.Graph
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.stopwatch.Stopwatch
import java.text.DecimalFormatSymbols

@Composable
fun StopwatchPage(graph: Graph, onSettings: () -> Unit) {
    val watch by graph.stopwatch.stopwatch.collectAsState()
    val now by rememberTicks(watch.running, 37) { graph.time.clocks() }
    StopwatchContent(watch, watch.total(now), onSettings, graph.stopwatch::start, graph.stopwatch::pause, graph.stopwatch::lap, graph.stopwatch::reset)
}

@Composable
fun StopwatchContent(watch: Stopwatch, total: Long, onSettings: () -> Unit, onStart: () -> Unit, onPause: () -> Unit, onLap: () -> Unit, onReset: () -> Unit) {
    val list = rememberLazyListState()
    val tick = rememberTick()
    val comma = DecimalFormatSymbols.getInstance(TimeTexts.locale(LocalContext.current)).decimalSeparator
    TabPage(
        stringResource(R.string.stopwatch), null, list, onSettings, tall = true,
        hero = {
            Text(
                Stopwatch.clock(total, comma), Modifier.padding(top = 56.dp), Color.White, autoSize = TextAutoSize.StepBased(28.sp, 76.sp), maxLines = 1, softWrap = false,
                style = OptikType.largeTitle.copy(fontSize = 76.sp, lineHeight = 84.sp, fontWeight = FontWeight(300), fontFeatureSettings = "tnum"), // große Zeit
            )
        },
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            LazyColumn(Modifier.weight(1f).widthIn(max = ContentWidth).fillMaxWidth(), list, contentPadding = PaddingValues(horizontal = OptikSize.inset, vertical = 20.dp)) {
                val laps = watch.laps()
                itemsIndexed(laps, { _, it -> it.number }) { i, it ->
                    GroupSegment(i, laps.size, Modifier.animateItem().padding(bottom = OptikSize.gap)) {
                        ValueRow(stringResource(R.string.lap_number, it.number), Stopwatch.clock(it.time, comma) + "  ·  " + Stopwatch.clock(it.total, comma))
                    }
                }
            }
            Row(Modifier.widthIn(max = ContentWidth).fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
                // Rechts immer Start und Pause, links Runde oder Zurücksetzen. Ohne Zeit gibt es links nichts zu tun.
                FilledTonalButton({ tick(); if (watch.running) onLap() else onReset() }, ButtonDefaults.shapes(), Modifier.weight(1f).heightIn(min = 56.dp), enabled = !watch.idle) {
                    Fading(stringResource(if (watch.running) R.string.lap else R.string.reset))
                }
                Button({ tick(); if (watch.running) onPause() else onStart() }, ButtonDefaults.shapes(), Modifier.weight(1f).heightIn(min = 56.dp)) {
                    Fading(stringResource(if (watch.running) R.string.pause else if (watch.idle) R.string.start else R.string.resume))
                }
            }
        }
    }
}

@Composable
private fun Fading(text: String) = AnimatedContent(text, transitionSpec = { blend }, label = "Knopf") { Text(it, textAlign = TextAlign.Center) }

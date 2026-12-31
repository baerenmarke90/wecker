// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import android.Manifest
import android.animation.ValueAnimator
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.repeatOnLifecycle
import de.reiswienudel.optik.AskDialog
import de.reiswienudel.optik.EmptyState
import de.reiswienudel.optik.Group
import de.reiswienudel.optik.GroupSegment
import de.reiswienudel.optik.Ico
import de.reiswienudel.optik.IcoButton
import de.reiswienudel.optik.Optik
import de.reiswienudel.optik.OptikSize
import de.reiswienudel.optik.OptikType
import de.reiswienudel.optik.Page
import de.reiswienudel.optik.R as O
import de.reiswienudel.optik.RowItem
import de.reiswienudel.wecker.Graph
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.data.Timer
import de.reiswienudel.wecker.data.TimerState
import de.reiswienudel.wecker.ring.RingKind
import de.reiswienudel.wecker.ring.RingService
import de.reiswienudel.wecker.timer.Clocks
import de.reiswienudel.wecker.timer.DurationInput
import de.reiswienudel.wecker.timer.TimerPlan
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Die Uhren für eine laufende Anzeige, alle [step] Millisekunden neu. Steht still, wenn nichts läuft oder die Seite nicht zu sehen ist. */
@Composable
fun rememberTicks(running: Boolean, step: Long, clocks: () -> Clocks): State<Clocks> {
    val owner = LocalLifecycleOwner.current
    return produceState(clocks(), running, owner) {
        value = clocks()
        if (running) owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = clocks()
                delay(step)
            }
        }
    }
}

@Composable
fun TimersPage(graph: Graph, messages: Messages, onNew: () -> Unit, onSettings: () -> Unit) {
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val timers by remember { graph.timers.timers }.collectAsState(null)
    val recent by graph.settings.recent.collectAsState()
    val context = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    fun quick(length: Long) {
        if (busy) return
        busy = true
        scope.launch {
            if (!graph.timers.add(length, "")) messages.current = Message(resources.getString(R.string.too_many_timers))
            delay(600) // Ein Doppeltipp meint einen Timer, nicht zwei.
            busy = false
        }
    }
    // Wie bei einem neuen Timer: Fehlen die Mitteilungen, fragt Android einmal. Er startet auch nach „Nein“.
    var asked by rememberSaveable { mutableStateOf(0L) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { quick(asked) }
    TimersContent(
        timers, { graph.time.clocks() }, onNew, onSettings,
        onToggle = { scope.launch { if (it.state == TimerState.RUNNING) graph.timers.pause(it.id) else graph.timers.start(it.id) } },
        onReset = { scope.launch { graph.timers.reset(it.id) } },
        recent = recent,
        onQuick = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && Obstacle.NOTIFICATIONS in Obstacle.find(context, graph.scheduler)) { asked = it; ask.launch(Manifest.permission.POST_NOTIFICATIONS) } else quick(it)
        },
        onDelete = {
            RingService.drop(context, RingKind.TIMER, it.id)
            scope.launch {
                graph.timers.delete(it)
                messages.current = Message(resources.getString(R.string.timer_deleted)) { graph.scope.launch { graph.timers.restore(it) } }
            }
        },
    )
}

@Composable
fun TimersContent(
    timers: List<Timer>?,
    clocks: () -> Clocks,
    onNew: () -> Unit,
    onSettings: () -> Unit,
    onToggle: (Timer) -> Unit,
    onReset: (Timer) -> Unit,
    onDelete: (Timer) -> Unit,
    recent: List<Long> = emptyList(),
    onQuick: (Long) -> Unit = {},
) {
    val list = rememberLazyListState()
    val empty = timers?.isEmpty() == true
    val now by rememberTicks(timers?.any { it.state == TimerState.RUNNING } == true, 200, clocks)
    val context = LocalContext.current
    val ends = timers?.filter { it.state == TimerState.RUNNING }?.minOfOrNull { TimerPlan.left(it, now) }?.let { stringResource(R.string.next_timer, TimeTexts.time(context, now.wall + it)) }
    TabPage(
        stringResource(R.string.timer), ends, list, onSettings,
        add = { if (timers != null) AddButton(stringResource(R.string.new_timer), onNew) },
    ) {
        if (empty) {
            EmptyScroll {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (recent.isNotEmpty()) QuickTimers(recent, onQuick, Modifier.widthIn(max = ContentWidth).padding(horizontal = OptikSize.inset).padding(top = 20.dp))
                    EmptyState(R.drawable.ic_hourglass, stringResource(R.string.no_timers), text = stringResource(R.string.no_timers_text), top = 40.dp)
                }
            }
        } else BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = ((maxWidth - ContentWidth) / 2).coerceAtLeast(0.dp) + OptikSize.inset
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(start = side, end = side, top = 20.dp, bottom = 96.dp)) {
                val rows = timers.orEmpty()
                if (recent.isNotEmpty() && timers != null) item(key = "zuletzt") { QuickTimers(recent, onQuick, Modifier.padding(bottom = 16.dp)) }
                itemsIndexed(rows, { _, it -> it.id }) { _, it ->
                    val rank = when (it.state) { TimerState.IDLE -> Rank.OFF; TimerState.PAUSED -> Rank.ON; else -> Rank.NEXT }
                    val area by animateColorAsState(rank.face.area, label = "Karte")
                    GroupSegment(0, 1, Modifier.animateItem().padding(bottom = CardGap), area) { TimerRow(it, rank.face, TimerPlan.left(it, now), { onToggle(it) }, { onReset(it) }, { onDelete(it) }) }
                }
            }
        }
    }
}

/** Die zuletzt benutzten Dauern. Ein Tipp, und der Timer läuft. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickTimers(recent: List<Long>, onQuick: (Long) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val tick = rememberTick()
    FlowRow(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        for (length in recent) {
            val text = TimeTexts.length(context, length)
            val spoken = stringResource(R.string.start_named, text)
            FilledTonalButton({ tick(); onQuick(length) }, ButtonDefaults.shapes(), Modifier.weight(1f).heightIn(min = 56.dp).semantics { contentDescription = spoken }) { Text(text, maxLines = 1) }
        }
    }
}

@Composable
private fun TimerRow(timer: Timer, face: Face, left: Long, onToggle: () -> Unit, onReset: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val tick = rememberTick()
    val length = TimeTexts.length(context, timer.length)
    val name = timer.label.ifEmpty { length }
    TrailingRow(
        Modifier.padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val running = timer.state == TimerState.RUNNING
                AnimatedContent(running, transitionSpec = { blend }, label = "Start oder Pause") {
                    IcoButton(
                        if (it) O.drawable.lucide_pause else O.drawable.lucide_play,
                        stringResource(if (it) R.string.pause_named else R.string.start_named, name), tint = face.action, enabled = timer.state != TimerState.RINGING,
                    ) { tick(); onToggle() }
                }
                IcoButton(O.drawable.lucide_rotate_ccw, stringResource(R.string.reset_named, name), tint = face.title, enabled = timer.state == TimerState.RUNNING || timer.state == TimerState.PAUSED, onClick = onReset)
                IcoButton(O.drawable.lucide_trash_2, stringResource(R.string.delete_named, name), tint = face.title, onClick = onDelete)
            }
        },
    ) {
        Text(TimerPlan.clock(left), style = OptikType.largeTitle.copy(fontSize = 36.sp, lineHeight = 44.sp, fontFeatureSettings = "tnum"), color = face.title)
        Text(
            listOfNotNull(timer.label.ifEmpty { null }, length, if (timer.state == TimerState.PAUSED) stringResource(R.string.paused) else null).joinToString(" · "),
            style = OptikType.subhead, color = face.sub,
        )
        if (timer.state != TimerState.IDLE) {
            // Die Welle läuft, solange der Timer läuft und die Seite zu sehen ist. Angehalten oder ohne Animationen am Handy ist es ein gerader Balken.
            val shown by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
            val wave = timer.state == TimerState.RUNNING && shown == Lifecycle.State.RESUMED && ValueAnimator.areAnimatorsEnabled()
            val part = (left.toFloat() / timer.length).coerceIn(0f, 1f)
            LinearWavyProgressIndicator(
                { part }, Modifier.fillMaxWidth().padding(top = 8.dp).clearAndSetSemantics {}, // Vorgelesen wird die Restzeit.
                color = face.action, trackColor = face.sub.copy(alpha = 0.3f), amplitude = { if (wave) 1f else 0f },
                waveSpeed = if (wave) WavyProgressIndicatorDefaults.LinearDeterminateWavelength else 0.dp, // Flach allein reicht nicht: Sie liefe unsichtbar weiter.
            )
        }
    }
}

/** Neuer Timer: Ziffern tippen wie an der Küchenuhr, „Starten“ legt ihn an und lässt ihn laufen. */
@Composable
fun TimerNewScreen(graph: Graph, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var digits by rememberSaveable { mutableStateOf("") }
    var label by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var full by rememberSaveable { mutableStateOf(false) }
    if (full) AskDialog(stringResource(R.string.too_many_timers), null, stringResource(R.string.ok), { full = false }, { full = false }, dismiss = null)
    fun start() {
        if (busy) return
        busy = true
        scope.launch {
            if (graph.timers.add(DurationInput.millis(digits), label)) onBack() else { busy = false; full = true }
        }
    }
    // Wie beim Wecker: Ohne Mitteilungen klingelt der Timer, aber „Aus“ fehlt. Er startet auch nach „Nein“.
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }
    TimerForm(digits, label, busy, { digits = it }, { label = it }, onBack) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && Obstacle.NOTIFICATIONS in Obstacle.find(context, graph.scheduler)) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else start()
    }
}

@Composable
fun TimerForm(digits: String, label: String, busy: Boolean, onDigits: (String) -> Unit, onLabel: (String) -> Unit, onBack: () -> Unit, onStart: () -> Unit) {
    var pickName by rememberSaveable { mutableStateOf(false) }
    val tick = rememberTick()
    val millis = DurationInput.millis(digits)
    val context = LocalContext.current
    Page(
        stringResource(R.string.new_timer), onBack,
        bottom = { BottomButton(stringResource(R.string.start), enabled = millis > 0, busy = busy, onClick = onStart) },
    ) {
        val (h, m, s) = DurationInput.parts(digits)
        val spoken = if (millis > 0) TimeTexts.length(context, h * 3_600_000L + m * 60_000L + s * 1000L) else stringResource(R.string.no_time_yet)
        Text(
            stringResource(R.string.duration_display, "%02d".format(h), "%02d".format(m), "%02d".format(s)),
            Modifier.fillMaxWidth().padding(vertical = 16.dp).clearAndSetSemantics { contentDescription = spoken; liveRegion = LiveRegionMode.Polite },
            style = OptikType.largeTitle.copy(fontFeatureSettings = "tnum"), color = if (millis > 0) Optik.colors.accent else Optik.colors.secondaryLabel, textAlign = TextAlign.Center,
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = OptikSize.inset), Arrangement.spacedBy(8.dp)) {
            for (row in listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("00", "0", DELETE))) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    for (key in row) {
                        val remove = stringResource(R.string.delete_digit)
                        FilledTonalButton(
                            { tick(); onDigits(if (key == DELETE) digits.dropLast(1) else DurationInput.type(digits, key)) },
                            ButtonDefaults.shapes(),
                            Modifier.weight(1f).heightIn(min = 56.dp).then(if (key == DELETE) Modifier.semantics { contentDescription = remove } else Modifier),
                        ) { if (key == DELETE) Ico(O.drawable.lucide_delete, tint = Optik.colors.onTonal) else Text(key, style = OptikType.navTitle) }
                    }
                }
            }
        }
        Group(
            { RowItem(stringResource(R.string.name), label.ifEmpty { stringResource(R.string.none) }, O.drawable.lucide_tag, onClick = { pickName = true }) },
            modifier = Modifier.padding(vertical = 16.dp),
        )
    }
    if (pickName) NameDialog(label, { onLabel(it); pickName = false }) { pickName = false }
}

private const val DELETE = "x"

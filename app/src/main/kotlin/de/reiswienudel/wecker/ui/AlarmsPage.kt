// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.reiswienudel.optik.EmptyState
import de.reiswienudel.optik.GroupSegment
import de.reiswienudel.optik.IcoButton
import de.reiswienudel.optik.Optik
import de.reiswienudel.optik.OptikSize
import de.reiswienudel.optik.OptikType
import de.reiswienudel.optik.RowItem
import de.reiswienudel.optik.TopBar
import de.reiswienudel.wecker.Graph
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.alarm.AlarmPlan
import de.reiswienudel.wecker.calendar.FirstEvent
import de.reiswienudel.wecker.data.Alarm
import de.reiswienudel.wecker.ring.RingKind
import de.reiswienudel.wecker.ring.RingService
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import de.reiswienudel.optik.R as O

/** Breiter wird der Inhalt nicht, auch nicht aufgeklappt oder im Querformat. */
val ContentWidth = 640.dp

/** Der Rahmen für Wecker, Timer und Stoppuhr. Wer in [content] scrollt, schiebt die Kopfzeile weg. [add] liegt unten rechts darüber. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabPage(title: String, sub: String?, scroll: ScrollableState, onSettings: () -> Unit, add: @Composable () -> Unit = {}, actions: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    val bar = rememberTopAppBarState()
    // Ist nichts zu scrollen, bleibt die Kopfzeile stehen. Ist sie schon weg, lässt sie sich immer zurückholen.
    val header = TopAppBarDefaults.enterAlwaysScrollBehavior(bar, canScroll = { bar.collapsedFraction > 0f || scroll.canScrollForward || scroll.canScrollBackward })
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)).nestedScroll(header.nestedScrollConnection)) {
        Column(Modifier.fillMaxSize()) {
            TopBar(title, sub = sub, scroll = header) { actions(); IcoButton(O.drawable.lucide_settings, stringResource(R.string.settings), onClick = onSettings) }
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(16.dp)) { add() }
    }
}

/** Die Uhr für die Anzeige, neu zu jeder vollen Minute, solange die Seite zu sehen ist. */
@Composable
fun rememberMinute(): State<Long> = rememberNow(60_000)

/** Die Uhr, neu zu jedem vollen [step] in Millisekunden. */
@Composable
fun rememberNow(step: Long): State<Long> {
    val owner = LocalLifecycleOwner.current
    return produceState(System.currentTimeMillis(), owner, step) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = System.currentTimeMillis()
                delay(step - value % step + 20)
            }
        }
    }
}

fun Context.openSettings(intent: Intent) {
    runCatching { startActivity(intent) }.onFailure { runCatching { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) } }
}

@Composable
fun AlarmsPage(graph: Graph, messages: Messages, onAlarm: (Int) -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    val settings by graph.settings.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val alarms by remember { graph.alarms.alarms }.collectAsState(null)
    val now by rememberMinute()
    val list = rememberLazyListState()
    var obstacles by remember { mutableStateOf(emptyList<Obstacle>()) }
    var event by remember { mutableStateOf<FirstEvent?>(null) }
    var visits by remember { mutableIntStateOf(0) }
    // Bei jedem Öffnen und danach alle fünf Minuten, solange die Liste zu sehen ist.
    LaunchedEffect(visits, now / 300_000) { event = graph.calendar.firstEvent(Instant.now(), ZoneId.systemDefault()) }
    // Nach dem Weg in die Einstellungen ist der Hinweis gleich weg.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        obstacles = Obstacle.find(context, graph.scheduler)
        visits++
    }
    LaunchedEffect(alarms) { obstacles = Obstacle.find(context, graph.scheduler) }
    val next = alarms?.mapNotNull { it.triggerAt }?.minOrNull()?.takeIf { it > now }

    AlarmsContent(
        alarms, if (alarms?.any { it.active } == true) obstacles else emptyList(),
        sub = next?.let { stringResource(R.string.next_alarm, TimeTexts.span(context, it - now)) },
        list, onAlarm, onSettings,
        onObstacle = { context.openSettings(it.settings(context)) },
        now = now,
        event = event,
        pausedUntil = settings.pause()?.toEpochDay(),
        onPause = { until -> scope.launch { graph.pause(until) } },
        onSkip = { alarm, skip -> scope.launch { graph.alarms.setSkipped(alarm.id, skip, alarm.nextAt) } },
        onToggle = { alarm, on ->
            if (!on) RingService.drop(context, RingKind.ALARM, alarm.id)
            scope.launch {
                val changed = graph.alarms.setEnabled(alarm.id, on)
                changed?.let { TimeTexts.rings(context, it, settings.pausedUntil) }?.let { messages.current = Message(it) }
                if (on) messages.warning = Obstacle.find(context, graph.scheduler)
            }
        },
    )
}

@Composable
fun AlarmsContent(
    alarms: List<Alarm>?,
    obstacles: List<Obstacle>,
    sub: String?,
    list: LazyListState,
    onAlarm: (Int) -> Unit,
    onSettings: () -> Unit,
    onObstacle: (Obstacle) -> Unit,
    onToggle: (Alarm, Boolean) -> Unit,
    now: Long = System.currentTimeMillis(),
    onSkip: (Alarm, Boolean) -> Unit = { _, _ -> },
    pausedUntil: Long? = null,
    onPause: (LocalDate?) -> Unit = {},
    event: FirstEvent? = null,
) {
    val empty = alarms?.isEmpty() == true
    val context = LocalContext.current
    var pickPause by rememberSaveable { mutableStateOf(false) }
    if (pickPause) LocalDate.now().let { today ->
        DayDialog(stringResource(R.string.pause_until), pausedUntil?.let(LocalDate::ofEpochDay) ?: today.plusDays(7), today, { onPause(it); pickPause = false }) { pickPause = false }
    }
    // Kommt oben eine Zeile dazu, hält die Liste sonst an ihrer alten ersten fest, und die neue steht unsichtbar darüber.
    val above = obstacles.size + (if (pausedUntil != null) 1 else 0) + (if (event != null) 1 else 0)
    LaunchedEffect(above) { if (above > 0 && list.firstVisibleItemIndex <= above + 1) list.animateScrollToItem(0) } // eins mehr: ganz oben steht die Uhr
    TabPage(
        stringResource(R.string.alarms), sub, list, onSettings,
        actions = { if (pausedUntil != null || alarms?.any { it.repeats } == true) IcoButton(R.drawable.lucide_tree_palm, stringResource(R.string.pause_start), onClick = { pickPause = true }) },
        add = { if (alarms != null) AddButton(stringResource(R.string.new_alarm)) { onAlarm(0) } },
    ) {
        if (empty) {
            EmptyScroll {
                Column {
                    NowClock(Modifier.padding(horizontal = OptikSize.inset).padding(top = 8.dp))
                    EmptyState(O.drawable.lucide_alarm_clock, stringResource(R.string.no_alarms), text = stringResource(R.string.no_alarms_text), top = 32.dp)
                }
            }
        } else BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = ((maxWidth - ContentWidth) / 2).coerceAtLeast(0.dp) + OptikSize.inset
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(start = side, end = side, top = 8.dp, bottom = 96.dp)) {
                item(key = "uhr") { NowClock() }
                if (pausedUntil != null) item(key = "pause") {
                    val next = alarms.orEmpty().filter { it.enabled && it.repeats }.mapNotNull { it.nextAt }.minOrNull()
                    val after = if (next != null) stringResource(R.string.pause_next, TimeTexts.dayAndTime(context, next)) else stringResource(R.string.pause_none)
                    GroupSegment(0, 1, Modifier.animateItem().padding(bottom = 16.dp), color = Optik.colors.tonal) {
                        RowItem(
                            stringResource(R.string.pause_active, TimeTexts.date(context, LocalDate.ofEpochDay(pausedUntil))), after + " " + stringResource(R.string.pause_once),
                            R.drawable.lucide_tree_palm, iconTint = Optik.colors.onTonal, titleColor = Optik.colors.onTonal, subColor = Optik.colors.onTonal, subLines = Int.MAX_VALUE,
                            trail = { TextButton({ onPause(null) }) { Text(stringResource(R.string.pause_end)) } }, onClick = { pickPause = true },
                        )
                    }
                }
                itemsIndexed(obstacles, { _, it -> it.name }) { i, it ->
                    GroupSegment(i, obstacles.size, Modifier.animateItem().padding(bottom = if (i == obstacles.lastIndex) 16.dp else OptikSize.gap)) {
                        RowItem(stringResource(it.title), stringResource(it.text) + " " + stringResource(R.string.tap_to_change), O.drawable.lucide_triangle_alert, iconTint = Optik.colors.warning, subLines = Int.MAX_VALUE, onClick = { onObstacle(it) })
                    }
                }
                if (event != null) item(key = "termin") {
                    GroupSegment(0, 1, Modifier.animateItem().padding(bottom = 16.dp)) {
                        RowItem(
                            listOf(TimeTexts.dayAndTime(context, event.begin).replaceFirstChar(Char::uppercase), event.title).filter { it.isNotEmpty() }.joinToString(": "), stringResource(R.string.first_event), R.drawable.lucide_calendar_clock,
                            onClick = if (event.open == null) null else { { runCatching { context.startActivity(event.open) } } },
                        )
                    }
                }
                val rows = alarms.orEmpty()
                itemsIndexed(rows, { _, it -> it.id }) { i, it ->
                    GroupSegment(i, rows.size, Modifier.animateItem().padding(bottom = OptikSize.gap)) { AlarmRow(it, now, pausedUntil, { onAlarm(it.id) }, { skip -> onSkip(it, skip) }) { on -> onToggle(it, on) } }
                }
            }
        }
    }
}

/** Leere Seiten müssen scrollen können: Im Querformat oder bei großer Schrift passt der Text sonst nicht. */
@Composable
fun EmptyScroll(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Alignment.TopCenter) { content() }

@Composable
private fun AlarmRow(alarm: Alarm, now: Long, pausedUntil: Long?, onOpen: () -> Unit, onSkip: (Boolean) -> Unit, onToggle: (Boolean) -> Unit) {
    val context = LocalContext.current
    val tick = rememberTick()
    val time = TimeTexts.time(context, alarm.minutes)
    val below = TimeTexts.below(context, alarm, pausedUntil = pausedUntil)
    val color by animateColorAsState(if (alarm.active) Optik.colors.label else Optik.colors.secondaryLabel, label = "Wecker an")
    TrailingRow(
        Modifier.clickable(onClickLabel = stringResource(R.string.edit), role = Role.Button, onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp),
        trailing = {
            val spoken = listOf(time, alarm.label).filter { it.isNotEmpty() }.joinToString(" ")
            Switch(alarm.active, { tick(); onToggle(it) }, Modifier.semantics { contentDescription = spoken }) // Zeile öffnet den Wecker, nur der Schalter schaltet
        },
    ) {
        Text(time, style = OptikType.largeTitle, color = color)
        Text(below, style = OptikType.subhead, color = Optik.colors.secondaryLabel)
        val silent = AlarmPlan.skipping(alarm, Instant.ofEpochMilli(now), ZoneId.systemDefault()) != null || AlarmPlan.holiday(alarm, Instant.ofEpochMilli(now), ZoneId.systemDefault(), pausedUntil) != null
        // In der Urlaubspause gibt es nichts auszulassen.
        val held = AlarmPlan.heldBack(alarm, Instant.ofEpochMilli(now), ZoneId.systemDefault(), pausedUntil)
        val offer = if (held) null else if (silent) stringResource(R.string.unskip) else TimeTexts.skipOffer(context, alarm, now)
        // Ausgelassen und zurückgenommen wechselt der Knopf nur den Text, beim Ausschalten klappt er weich weg.
        AnimatedVisibility(offer != null) {
            TextButton({ tick(); onSkip(!silent) }, contentPadding = PaddingValues(vertical = 8.dp)) { Text(offer.orEmpty()) }
        }
    }
}

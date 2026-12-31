// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import de.reiswienudel.optik.AskDialog
import de.reiswienudel.optik.Group
import de.reiswienudel.optik.Ico
import de.reiswienudel.optik.IcoButton
import de.reiswienudel.optik.Note
import de.reiswienudel.optik.Optik
import de.reiswienudel.optik.OptikSize
import de.reiswienudel.optik.OptikType
import de.reiswienudel.optik.Page
import de.reiswienudel.optik.RowItem
import de.reiswienudel.optik.SectionHeader
import de.reiswienudel.optik.SelectRow
import de.reiswienudel.optik.SwitchRow
import de.reiswienudel.wecker.Graph
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.alarm.AlarmPlan
import de.reiswienudel.wecker.alarm.Region
import de.reiswienudel.wecker.data.Alarm
import de.reiswienudel.wecker.data.SILENT
import de.reiswienudel.wecker.ring.RingKind
import de.reiswienudel.wecker.ring.RingService
import de.reiswienudel.wecker.ring.phoneVibrator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import de.reiswienudel.optik.R as O

private const val DEFAULT_TIME = 7 * 60

/** Wecker anlegen ([id] = 0) oder ändern. Gespeichert wird erst mit „Speichern“, dann ist er an. */
@Composable
fun AlarmEditScreen(graph: Graph, id: Int, messages: Messages, onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val settings by graph.settings.settings.collectAsState()
    var old by remember { mutableStateOf<Alarm?>(null) }
    var loaded by rememberSaveable { mutableStateOf(false) }
    var minutes by rememberSaveable { mutableIntStateOf(DEFAULT_TIME) }
    var days by rememberSaveable { mutableIntStateOf(0) }
    var date by rememberSaveable { mutableStateOf<Long?>(null) }
    var holidays by rememberSaveable { mutableStateOf<String?>(null) }
    var weeks by rememberSaveable { mutableIntStateOf(0) }
    var weekMask by rememberSaveable { mutableIntStateOf(0) }
    var label by rememberSaveable { mutableStateOf("") }
    var vibrate by rememberSaveable { mutableStateOf(true) }
    var soundUri by rememberSaveable { mutableStateOf<String?>(null) }
    var soundTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var discard by rememberSaveable { mutableStateOf(false) }
    var asksMute by rememberSaveable { mutableStateOf(false) }
    var isPast by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(id) {
        val alarm = if (id == 0) Alarm(minutes = DEFAULT_TIME) else graph.alarms.byId(id) ?: return@LaunchedEffect onBack()
        old = alarm
        // Nach dem Drehen gelten die Eingaben, nicht noch einmal der gespeicherte Stand.
        if (!loaded) {
            minutes = alarm.minutes; days = alarm.days; date = alarm.date; label = alarm.label; vibrate = alarm.vibrate
            soundUri = alarm.soundUri; soundTitle = alarm.soundTitle; holidays = alarm.holidays; weeks = alarm.weeks; weekMask = alarm.weekMask
            loaded = true
        }
        // Klingelt er, während die Seite offen ist, stimmen „Nächstes Klingeln“ und „Morgen nicht“ sonst nicht mehr. Die Eingaben bleiben.
        if (id != 0) graph.alarms.alarms.collect { all -> all.firstOrNull { it.id == id }?.let { old = it } }
    }
    val before = old ?: return Loading()
    val edited = before.copy(minutes = minutes, days = days, date = date.takeIf { days == 0 }, label = label.trim(), vibrate = vibrate, soundUri = soundUri, soundTitle = soundTitle, holidays = holidays.takeIf { days != 0 }, weeks = if (days != 0) weeks else 0, weekMask = if (days != 0) weekMask else 0)
    val leave: () -> Unit = { if (edited != before) discard = true else onBack() }

    fun save() {
        if (busy) return
        busy = true
        scope.launch {
            val saved = graph.alarms.save(edited)
            Region.entries.firstOrNull { it.name == edited.holidays }?.let { region -> graph.settings.update { it.copy(region = region) } }
            TimeTexts.rings(context, saved, graph.settings.settings.value.pausedUntil)?.let { messages.current = Message(it) }
            messages.warning = Obstacle.find(context, graph.scheduler)
            onBack()
        }
    }
    // Gefragt wird beim ersten Speichern, wenn klar ist, wofür. Der Wecker wird auch nach „Nein“ gespeichert, die Liste zeigt dann einen Hinweis.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { save() }
    val saveOrAsk: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && Obstacle.NOTIFICATIONS in Obstacle.find(context, graph.scheduler)) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else save()
    }

    val vibrates = remember { phoneVibrator(context).hasVibrator() }
    // Ein Tag in der Vergangenheit ließe sich speichern und klingelte dann an einem anderen. Lieber gleich sagen.
    fun past() = AlarmPlan.dated(edited, Instant.now(), ZoneId.systemDefault())?.let { it.toInstant() <= Instant.now() } == true
    val mute = edited.soundUri == SILENT && !(edited.vibrate && vibrates)

    BackHandler(edited != before) { discard = true }
    AlarmForm(
        edited, isNew = id == 0, busy = busy, label = label, onBack = leave, onSave = { if (past()) isPast = true else if (mute) asksMute = true else saveOrAsk() },
        onMinutes = { minutes = it }, onDays = { days = it; if (it != 0) date = null }, onDate = { date = it; if (it != null) days = 0 }, onLabel = { label = it }, onVibrate = { vibrate = it },
        onSound = { uri, title -> soundUri = uri; soundTitle = title },
        saved = before.takeIf { id != 0 },
        pausedUntil = settings.pausedUntil, region = settings.region, onHolidays = { holidays = it }, onWeeks = { count, mask -> weeks = count; weekMask = mask },
        onEndSnooze = { scope.launch { graph.alarms.endSnooze(id)?.let { old = it } } },
        onSkip = { skip -> scope.launch { graph.alarms.setSkipped(id, skip, before.nextAt)?.let { old = it } } },
        onDelete = {
            RingService.drop(context, RingKind.ALARM, id)
            scope.launch {
                val last = graph.alarms.delete(before)
                messages.current = Message(resources.getString(R.string.alarm_deleted)) { graph.scope.launch { graph.alarms.restore(last) } }
                onBack()
            }
        },
    )
    if (isPast) AskDialog(stringResource(R.string.time_past), null, stringResource(R.string.ok), { isPast = false }, { isPast = false }, dismiss = null)
    if (asksMute) AskDialog(
        stringResource(R.string.mute_title), stringResource(R.string.mute_text), stringResource(R.string.mute_save),
        onConfirm = { asksMute = false; saveOrAsk() }, onDismiss = { asksMute = false },
    )
    if (discard) AskDialog(
        stringResource(R.string.discard_title), null, stringResource(R.string.discard),
        onConfirm = { discard = false; onBack() }, onDismiss = { discard = false }, destructive = true,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlarmForm(
    alarm: Alarm,
    isNew: Boolean,
    busy: Boolean,
    label: String,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onMinutes: (Int) -> Unit,
    onDays: (Int) -> Unit,
    onLabel: (String) -> Unit,
    onVibrate: (Boolean) -> Unit,
    onSound: (String?, String?) -> Unit,
    onDelete: () -> Unit,
    saved: Alarm? = null,
    onDate: (Long?) -> Unit = {},
    onSkip: (Boolean) -> Unit = {},
    onEndSnooze: () -> Unit = {},
    pausedUntil: Long? = null,
    region: Region = Region.ALL,
    onHolidays: (String?) -> Unit = {},
    onWeeks: (Int, Int) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var pickName by rememberSaveable { mutableStateOf(false) }
    var pickDay by rememberSaveable { mutableStateOf(false) }
    var asksDelete by rememberSaveable { mutableStateOf(false) }
    var badSound by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val soundPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION") val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        scope.launch {
            when {
                uri == null -> onSound(SILENT, null)
                uri == Settings.System.DEFAULT_ALARM_ALERT_URI -> onSound(null, null)
                else -> {
                    // Jetzt merken, ob die App ihn lesen darf, nicht erst morgens um sieben.
                    val title = withContext(Dispatchers.IO) { if (readable(context, uri)) RingtoneManager.getRingtone(context, uri)?.getTitle(context) else null }
                    if (title == null) badSound = true else onSound(uri.toString(), title)
                }
            }
        }
    }

    Page(
        stringResource(if (isNew) R.string.new_alarm else R.string.edit_alarm), onBack,
        bottom = { BottomButton(stringResource(R.string.save), busy = busy, onClick = onSave) },
    ) {
        Group(
            {
                RowItem(
                    stringResource(R.string.time), icon = O.drawable.lucide_clock, onClick = { pickTime = true },
                    trail = {
                        AnimatedContent(alarm.minutes, transitionSpec = { blend }, label = "Uhrzeit") {
                            Text(TimeTexts.time(context, it), style = OptikType.largeTitle, color = Optik.colors.accent)
                        }
                    },
                )
            },
        )
        // Gilt sofort und für den gespeicherten Wecker, nicht für halb geänderte Eingaben.
        val snooze = saved?.snoozeAt
        if (snooze != null) Group(
            { RowItem(stringResource(R.string.snoozing_until, TimeTexts.time(context, snooze)), stringResource(R.string.end_snooze), O.drawable.lucide_moon, onClick = onEndSnooze) },
            modifier = Modifier.padding(top = 16.dp),
        )
        val next = saved?.nextAt
        if (saved != null && next != null && saved.repeats && saved.enabled) {
            val skipping = AlarmPlan.skipping(saved, Instant.now(), ZoneId.systemDefault()) != null || AlarmPlan.holiday(saved, Instant.now(), ZoneId.systemDefault(), pausedUntil) != null
            // Wie in der Liste: In der Urlaubspause gibt es nichts auszulassen.
            val held = AlarmPlan.heldBack(saved, Instant.now(), ZoneId.systemDefault(), pausedUntil)
            SectionHeader(stringResource(R.string.next_ring))
            Group(
                { RowItem(TimeTexts.dayAndTime(context, next).replaceFirstChar(Char::uppercase), if (skipping || held) TimeTexts.below(context, saved.copy(label = "", snoozeAt = null), pausedUntil = pausedUntil) else null, O.drawable.lucide_alarm_clock) },
                if (held) null else { { RowItem(if (skipping) stringResource(R.string.unskip) else TimeTexts.skip(context, next), icon = O.drawable.lucide_bell_off, onClick = { onSkip(!skipping) }) } },
            )
        }
        SectionHeader(stringResource(R.string.repeat))
        Group(
            {
                RowItem(if (alarm.date != null) stringResource(R.string.once) else TimeTexts.days(context, alarm.days), icon = O.drawable.lucide_repeat)
            },
            {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val locale = TimeTexts.locale(context)
                    for (day in TimeTexts.week(context)) {
                        val bit = AlarmPlan.bit(day)
                        val name = day.getDisplayName(TextStyle.FULL, locale)
                        FilterChip(alarm.days and bit != 0, { onDays(alarm.days xor bit) }, { Text(day.getDisplayName(TextStyle.SHORT, locale)) }, Modifier.semantics { contentDescription = name }, leadingIcon = checked(alarm.days and bit != 0))
                    }
                }
            },
            {
                RowItem(
                    stringResource(R.string.on_date), alarm.date?.let { TimeTexts.date(context, LocalDate.ofEpochDay(it)) } ?: stringResource(R.string.none), R.drawable.lucide_calendar_clock,
                    trail = if (alarm.date == null) null else { { IcoButton(O.drawable.lucide_x, stringResource(R.string.remove_date)) { onDate(null) } } },
                    onClick = { pickDay = true },
                )
            },
        )
        if (alarm.repeats) {
            val today = LocalDate.now()
            SectionHeader(stringResource(R.string.exceptions))
            Group(
                { SwitchRow(stringResource(R.string.holidays_off), alarm.holidays != null, { on -> onHolidays(if (on) region.name else null) }, icon = R.drawable.lucide_party_popper) },
                if (alarm.holidays == null) null else { {
                    SelectRow(stringResource(R.string.region), Region.entries, Region.entries.firstOrNull { it.name == alarm.holidays } ?: Region.ALL, { stringResource(TimeTexts.region(it)) }, { onHolidays(it.name) }, icon = R.drawable.lucide_map_pin)
                } },
                {
                    SelectRow(
                        stringResource(R.string.shift), listOf(0) + (2..AlarmPlan.MOST_WEEKS), alarm.weeks, { if (it == 0) stringResource(R.string.shift_none) else stringResource(R.string.shift_weeks, it) },
                        { count ->
                            // Was für die nächsten Wochen schon gewählt war, bleibt. Am Anfang klingelt er in dieser Woche.
                            val kept = AlarmPlan.weeksFrom(today, alarm.weeks, alarm.weekMask)
                            val rings = List(count) { kept.getOrElse(it) { false } }
                            onWeeks(count, AlarmPlan.weekMask(today, if (rings.any { it }) rings else rings.mapIndexed { i, _ -> i == 0 }))
                        },
                        icon = R.drawable.lucide_calendar_range,
                    )
                },
                if (alarm.weeks < 2) null else { {
                    val rings = AlarmPlan.weeksFrom(today, alarm.weeks, alarm.weekMask)
                    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rings.forEachIndexed { i, on ->
                            // Eine Woche bleibt immer gewählt, sonst klingelte er nie.
                            FilterChip(on, { if (!on || rings.count { it } > 1) onWeeks(alarm.weeks, AlarmPlan.weekMask(today, rings.mapIndexed { j, old -> if (i == j) !old else old })) }, { Text(TimeTexts.weekAhead(context, i, today)) }, leadingIcon = checked(on))
                        }
                    }
                } },
            )
            if (alarm.weeks > 1) Note(stringResource(R.string.shift_note))
        }
        SectionHeader(stringResource(R.string.details))
        Group(
            { RowItem(stringResource(R.string.name), alarm.label.ifEmpty { stringResource(R.string.none) }, O.drawable.lucide_tag, onClick = { pickName = true }) },
            {
                RowItem(
                    stringResource(R.string.sound), soundName(alarm), if (alarm.soundUri == SILENT) O.drawable.lucide_volume_off else O.drawable.lucide_music,
                    onClick = {
                        runCatching { soundPicker.launch(pickSound(context, alarm.soundUri)) }.onFailure { badSound = true }
                    },
                )
            },
            { SwitchRow(stringResource(R.string.vibrate), alarm.vibrate, onVibrate, icon = R.drawable.ic_vibrate) },
        )
        if (!isNew) Group(
            { RowItem(stringResource(R.string.delete), icon = O.drawable.lucide_trash_2, iconTint = Optik.colors.destructive, titleColor = Optik.colors.destructive, onClick = { asksDelete = true }) },
            modifier = Modifier.padding(top = 16.dp),
        )
    }

    if (pickTime) ClockDialog(alarm.minutes, { onMinutes(it); pickTime = false }, { pickTime = false })
    if (pickDay) LocalDate.now().let { today ->
        DayDialog(stringResource(R.string.on_date), alarm.date?.let(LocalDate::ofEpochDay) ?: today.plusDays(1), today, { onDate(it.toEpochDay()); pickDay = false }) { pickDay = false }
    }
    if (pickName) NameDialog(label, { onLabel(it); pickName = false }) { pickName = false }
    if (asksDelete) AskDialog(
        stringResource(R.string.delete_title, alarm.label.ifEmpty { TimeTexts.time(context, alarm.minutes) }), null, stringResource(R.string.delete),
        onConfirm = { asksDelete = false; onDelete() }, onDismiss = { asksDelete = false }, destructive = true,
    )
    if (badSound) AskDialog(stringResource(R.string.sound_unreadable), null, stringResource(R.string.ok), { badSound = false }, { badSound = false }, dismiss = null)
}

/** Ein kurzer Name für Wecker oder Timer. */
@Composable
fun NameDialog(initial: String, onName: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismiss,
        confirmButton = { TextButton({ onName(text.trim()) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(android.R.string.cancel)) } },
        title = { Text(stringResource(R.string.name)) },
        text = {
            OutlinedTextField(
                text, { text = it.take(60) }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true, shape = RoundedCornerShape(OptikSize.fieldCorner),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions { onName(text.trim()) },
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
    )
}

/** Das Häkchen am gewählten Tag. Farbe allein sieht nicht jeder. */
private fun checked(on: Boolean): (@Composable () -> Unit)? = if (on) ({ Ico(O.drawable.lucide_check, tint = LocalContentColor.current, size = 18.dp) }) else null

@Composable
private fun soundName(alarm: Alarm): String = when (alarm.soundUri) {
    null -> stringResource(R.string.sound_default)
    SILENT -> stringResource(R.string.sound_none)
    else -> alarm.soundTitle ?: stringResource(R.string.sound_own)
}

/** Die Tonauswahl des Handys. Sie kennt alle Töne, ohne dass die App auf Dateien zugreifen darf. */
private fun pickSound(context: Context, current: String?): Intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
    .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, context.getString(R.string.sound))
    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
    .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, if (current == SILENT) null else current?.let(Uri::parse) ?: Settings.System.DEFAULT_ALARM_ALERT_URI)

private fun readable(context: Context, uri: Uri): Boolean = runCatching { context.contentResolver.openAssetFileDescriptor(uri, "r").use { it != null } }.getOrDefault(false)

// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.reiswienudel.optik.Group
import de.reiswienudel.optik.Note
import de.reiswienudel.optik.Page
import de.reiswienudel.optik.RowItem
import de.reiswienudel.optik.SectionHeader
import de.reiswienudel.optik.SelectRow
import de.reiswienudel.optik.SwitchRow
import de.reiswienudel.optik.ThemeMode
import de.reiswienudel.wecker.BuildConfig
import de.reiswienudel.wecker.Graph
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.settings.Settings
import de.reiswienudel.wecker.widget.ClockWidget
import kotlinx.coroutines.launch
import de.reiswienudel.optik.R as O

@Composable
fun SettingsScreen(graph: Graph, onBack: () -> Unit, onClock: () -> Unit, onReport: () -> Unit, onAbout: () -> Unit) {
    val settings by graph.settings.settings.collectAsState()
    val context = LocalContext.current.applicationContext
    var placed by remember { mutableStateOf(false) }
    // Auch gleich nach dem Hinlegen.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { placed = ClockWidget.canResize && ClockWidget.placed(context) }
    SettingsContent(settings, { change ->
        graph.settings.update(change)
        graph.scope.launch { graph.alarms.planDawn(); graph.planNight() }
    }, onBack, onAbout, placed, onClock, onReport)
}

@Composable
fun SettingsContent(settings: Settings, update: ((Settings) -> Settings) -> Unit, onBack: () -> Unit, onAbout: () -> Unit, clockPlaced: Boolean = false, onClock: () -> Unit = {}, onReport: () -> Unit = {}, open: (String) -> Unit = openWeb()) = Page(stringResource(R.string.settings), onBack) {
    val minutes: @Composable (Int) -> String = { stringResource(R.string.span_minutes, it) }
    SectionHeader(stringResource(R.string.ringing))
    Group(
        { SelectRow(stringResource(R.string.snooze), listOf(5, 10, 15, 20, 30), settings.snoozeMinutes, minutes, { new -> update { it.copy(snoozeMinutes = new) } }, icon = O.drawable.lucide_moon) },
        { SelectRow(stringResource(R.string.limit), listOf(1, 5, 10, 20, 30), settings.limitMinutes, minutes, { new -> update { it.copy(limitMinutes = new) } }, icon = O.drawable.lucide_bell_off) },
        { SwitchRow(stringResource(R.string.gentle), settings.gentle, { new -> update { it.copy(gentle = new) } }, icon = O.drawable.lucide_volume_2) },
        {
            SelectRow(
                stringResource(R.string.dawn), listOf(0, 5, 10, 15, 20, 30), settings.dawnMinutes, { if (it == 0) stringResource(R.string.off) else stringResource(R.string.dawn_before, it) },
                { new -> update { it.copy(dawnMinutes = new) } }, icon = R.drawable.lucide_sun,
            )
        },
    )
    Note(stringResource(R.string.try_again) + if (settings.dawnMinutes > 0) " " + stringResource(R.string.dawn_note) else "")
    var pickNight by rememberSaveable { mutableStateOf(false) }
    SectionHeader(stringResource(R.string.evening))
    Group(
        { SwitchRow(stringResource(R.string.night), settings.night, { new -> update { it.copy(night = new) } }, sub = stringResource(R.string.night_text), icon = R.drawable.lucide_bell) },
        if (!settings.night) null else { { RowItem(stringResource(R.string.time), TimeTexts.time(LocalContext.current, settings.nightAt), O.drawable.lucide_clock, onClick = { pickNight = true }) } },
    )
    if (pickNight) ClockDialog(settings.nightAt, { new -> update { it.copy(nightAt = new) }; pickNight = false }, { pickNight = false })
    val context = LocalContext.current
    SectionHeader(stringResource(R.string.general))
    Group(
        {
            SelectRow(
                stringResource(R.string.theme), ThemeMode.entries, settings.theme,
                { stringResource(when (it) { ThemeMode.SYSTEM -> R.string.theme_system; ThemeMode.LIGHT -> R.string.theme_light; ThemeMode.DARK -> R.string.theme_dark }) },
                { new -> update { it.copy(theme = new) } }, icon = O.drawable.lucide_sun_moon,
            )
        },
        if (!remember { ClockWidget.canPin(context) }) null else { { RowItem(stringResource(R.string.widget_pin), stringResource(R.string.widget_text), O.drawable.lucide_alarm_clock, onClick = { ClockWidget.pin(context) }) } },
        if (!clockPlaced) null else { { RowItem(stringResource(R.string.widget_tune), stringResource(R.string.widget_tune_text), O.drawable.lucide_sliders_horizontal, onClick = onClock) } },
        { RowItem(stringResource(R.string.rate), stringResource(R.string.rate_text), O.drawable.lucide_star, onClick = { open(STORE_PAGE) }) },
        { RowItem(stringResource(R.string.report), stringResource(R.string.report_text), O.drawable.lucide_message_circle, onClick = onReport) },
        { RowItem(stringResource(R.string.about), icon = O.drawable.lucide_info, onClick = onAbout) },
    )
    Note(stringResource(R.string.move_note))
}

/** Herkunft, Lizenz und Quellcode. Die GPL verlangt diese Angaben gut sichtbar in der App. */
@Composable
fun AboutScreen(onBack: () -> Unit, onLicenses: () -> Unit, onOurApps: () -> Unit) {
    val web = openWeb()
    val privacy = stringResource(R.string.privacy_url)
    Page(stringResource(R.string.about), onBack) {
        Group(
            { ValueRow(stringResource(R.string.version), BuildConfig.VERSION_NAME, O.drawable.lucide_smartphone) },
            { RowItem(stringResource(R.string.origin), stringResource(R.string.origin_text), O.drawable.lucide_code, subLines = Int.MAX_VALUE, onClick = { web(ORIGIN) }) },
            { RowItem(stringResource(R.string.source), SOURCE, O.drawable.lucide_external_link, onClick = { web(SOURCE) }) },
            { RowItem(stringResource(R.string.privacy_policy), privacy, O.drawable.lucide_lock, onClick = { web(privacy) }) },
            { RowItem(stringResource(R.string.licenses), stringResource(R.string.license_text), O.drawable.lucide_scale, subLines = Int.MAX_VALUE, onClick = onLicenses) },
        )
        Note(stringResource(R.string.no_warranty))
        Note(stringResource(R.string.privacy))
        Group({ RowItem(stringResource(R.string.our_apps), stringResource(R.string.our_apps_sub), O.drawable.lucide_smartphone, onClick = onOurApps) })
    }
}

/** Unsere Seite im Play Store. Auch die Testfassung öffnet die der echten App, darum fest und ohne deren Endung. */
internal const val STORE_PAGE = "https://play.google.com/store/apps/details?id=de.reiswienudel.wecker"

private const val ORIGIN = "https://github.com/FossifyOrg/Clock"

/** Hier liegt der Quellcode jeder verteilten Fassung. Die Adresse muss erreichbar bleiben, solange jemand die App hat. */
private const val SOURCE = "https://github.com/baerenmarke90/wecker"

@Composable
internal fun openWeb(): (String) -> Unit {
    val context = LocalContext.current
    return { url -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
}

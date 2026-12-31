// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import de.reiswienudel.optik.OptikTheme
import de.reiswienudel.wecker.TestTime
import de.reiswienudel.wecker.alarm.AlarmPlan
import de.reiswienudel.wecker.data.Alarm
import de.reiswienudel.wecker.data.SILENT
import de.reiswienudel.wecker.ring.RingItem
import de.reiswienudel.wecker.ring.RingKind
import de.reiswienudel.wecker.testGraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "de-w411dp-h891dp")
class ScreensTest {
    @get:Rule val rule = createComposeRule()

    @Test fun wochentageWaehlen() {
        var days = 0
        rule.setContent {
            OptikTheme(dynamic = false) {
                var alarm by remember { mutableStateOf(Alarm(minutes = 420)) }
                AlarmForm(alarm, true, false, "", {}, {}, {}, { alarm = alarm.copy(days = it); days = it }, {}, {}, { _, _ -> }, {})
            }
        }
        rule.onNodeWithText("Einmalig").assertIsDisplayed()
        for (day in listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag")) rule.onNodeWithContentDescription(day).performScrollTo().performClick()
        assertEquals(AlarmPlan.WORKDAYS, days)
        rule.onNodeWithText("Montag bis Freitag").assertExists()
    }

    @Test fun feiertageUndSchichtplanWaehlen() {
        var last = Alarm(minutes = 420)
        rule.setContent {
            OptikTheme(dynamic = false) {
                var alarm by remember { mutableStateOf(Alarm(minutes = 420, days = AlarmPlan.WORKDAYS)) }
                AlarmForm(
                    alarm, true, false, "", {}, {}, {}, { alarm = alarm.copy(days = it) }, {}, {}, { _, _ -> }, {},
                    onHolidays = { alarm = alarm.copy(holidays = it); last = alarm }, onWeeks = { weeks, mask -> alarm = alarm.copy(weeks = weeks, weekMask = mask); last = alarm },
                )
            }
        }
        rule.onNodeWithText("An Feiertagen still").performScrollTo().performClick()
        assertEquals("ohne Wahl nur die bundesweiten", "ALL", last.holidays)
        rule.onNodeWithText("Bundesland").performScrollTo().performClick()
        rule.onNodeWithText("Berlin").performScrollTo().performClick()
        assertEquals("BE", last.holidays)
        rule.onNodeWithText("Schichtplan").performScrollTo().performClick()
        rule.onNodeWithText("3 Wochen im Wechsel").performClick()
        val today = java.time.LocalDate.now()
        assertEquals(listOf(true, false, false), AlarmPlan.weeksFrom(today, last.weeks, last.weekMask))
        rule.onNodeWithText("Diese Woche").performScrollTo().performClick()
        assertEquals("die letzte lässt sich nicht abwählen", listOf(true, false, false), AlarmPlan.weeksFrom(today, last.weeks, last.weekMask))
        rule.onNodeWithText("Nächste Woche").performScrollTo().performClick()
        assertEquals(listOf(true, true, false), AlarmPlan.weeksFrom(today, last.weeks, last.weekMask))
    }

    @Test fun zuletztBenutzteDauerStartetMitEinemTipp() {
        var started = 0L
        rule.setContent {
            OptikTheme(dynamic = false) { TimersContent(emptyList(), { de.reiswienudel.wecker.timer.Clocks(0, 0, 1) }, {}, {}, {}, {}, {}, listOf(300_000, 90_000), { started = it }) }
        }
        rule.onNodeWithContentDescription("5 Min. starten").assertIsDisplayed()
        rule.onNodeWithContentDescription("1 Min. 30 Sek. starten").performClick()
        assertEquals(90_000, started)
    }

    @Test fun einstellungenFuerAbendsUndMorgens() {
        var settings by mutableStateOf(de.reiswienudel.wecker.settings.Settings())
        rule.setContent { OptikTheme(dynamic = false) { SettingsContent(settings, { settings = it(settings) }, {}, {}) } }
        rule.onNodeWithText("Vorher heller werden").performScrollTo().performClick()
        rule.onNodeWithText("15 Min. vorher").performClick()
        assertEquals(15, settings.dawnMinutes)
        rule.onNodeWithText("21:00").assertExists()
        rule.onNodeWithText("Gute-Nacht-Blick").performScrollTo().performClick()
        assertFalse(settings.night)
        rule.onNodeWithText("21:00").assertDoesNotExist()
    }

    @Test fun uhrMitSekundenUndOhneBeimVorlesen() {
        var now by mutableStateOf(java.time.LocalDateTime.of(2026, 12, 31, 14, 5, 9).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())
        rule.setContent { OptikTheme(dynamic = false) { NowClockContent(now) } }
        val context = ApplicationProvider.getApplicationContext<Context>()
        android.provider.Settings.System.putString(context.contentResolver, android.provider.Settings.System.TIME_12_24, "24")
        assertEquals("14:05" to "09", TimeTexts.clock(context, now))
        android.provider.Settings.System.putString(context.contentResolver, android.provider.Settings.System.TIME_12_24, "12")
        assertEquals("2:05", TimeTexts.clock(context, now).first)
        android.provider.Settings.System.putString(context.contentResolver, android.provider.Settings.System.TIME_12_24, "24")
        now += 51_000
        rule.onNodeWithContentDescription("14:06, Donnerstag, 31. Dezember").assertIsDisplayed()
    }

    @Test fun uhrAnpassenNurWennSieLiegt() {
        var placed by mutableStateOf(false)
        var opened = false
        rule.setContent { OptikTheme(dynamic = false) { SettingsContent(de.reiswienudel.wecker.settings.Settings(), {}, {}, {}, placed, { opened = true }) } }
        rule.onNodeWithText("Uhr anpassen").assertDoesNotExist()
        placed = true
        rule.onNodeWithText("Uhr anpassen").performScrollTo().performClick()
        assertTrue(opened)
    }

    @Test fun uhrVerstellenUndZuruecksetzen() {
        var settings by mutableStateOf(de.reiswienudel.wecker.settings.Settings())
        var drawn = 0
        rule.setContent { OptikTheme(dynamic = false) { ClockTuneContent(settings, { settings = it(settings) }, { drawn++ }, {}) } }
        rule.onNodeWithText("Zurücksetzen").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Größe").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(112f) }
        rule.onNodeWithContentDescription("Höhe").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(-3f) }
        assertEquals(112, settings.clockSize); assertEquals(-3, settings.clockShift)
        rule.onNodeWithText("3 höher").assertExists()
        rule.onNodeWithText("Name darunter").performClick()
        assertEquals(0, settings.clockName)
        rule.onNodeWithText("Schrift").assertDoesNotExist()
        rule.onNodeWithText("Zurücksetzen").performScrollTo().performClick()
        assertEquals(de.reiswienudel.wecker.settings.Settings(), settings)
        assertTrue(drawn >= 2)
    }

    @Test fun problemMeldenZeigtErstAllesUndHilftOhneMailApp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = Report("1.3.0 (1030)", "16 (36)", "Google Pixel", exact = true, notices = false, fullScreen = true, battery = false)
        var works = false
        val sent = mutableListOf<Pair<String, String>>()
        rule.setContent { OptikTheme(dynamic = false) { ReportContent(report, { subject, text -> sent += subject to text; works }, {}) } }
        rule.onNodeWithText("Wecker 1.3.0 (1030): Problem").assertExists()
        rule.onNodeWithText(report.text(context)).assertExists()
        for (line in listOf("Android: 16 (36)", "Gerät: Google Pixel", "Genaue Wecker erlaubt: Ja", "Mitteilungen erlaubt: Nein", "Vom Akkusparen ausgenommen: Nein")) assertTrue(line, line in report.text(context).lines())
        rule.onNodeWithText("In der Mail-App öffnen").performScrollTo().performClick()
        assertEquals("genau das, was zu sehen war", listOf("Wecker 1.3.0 (1030): Problem" to report.text(context)), sent)
        rule.onNodeWithText("Auf diesem Gerät ist keine Mail-App eingerichtet. Kopier den Text und schick ihn an kontakt@reiswienudel.de.").assertExists()
        rule.onNodeWithText("Adresse und Text kopieren").performScrollTo().performClick()
        val copied = context.getSystemService(android.content.ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertTrue(copied.startsWith("kontakt@reiswienudel.de\n") && copied.endsWith(report.text(context)))
        works = true
        rule.onNodeWithText("In der Mail-App öffnen").performScrollTo().performClick()
        rule.onNodeWithText("Auf diesem Gerät ist keine Mail-App eingerichtet. Kopier den Text und schick ihn an kontakt@reiswienudel.de.").assertDoesNotExist()
    }

    /** Pflicht in jeder App im Play Store. Auch aus der Testfassung geht es zur echten App. */
    @Test fun bewertenOeffnetUnsereSeiteImPlayStore() {
        var opened = ""
        rule.setContent { OptikTheme(dynamic = false) { SettingsContent(de.reiswienudel.wecker.settings.Settings(), {}, {}, {}, open = { opened = it }) } }
        rule.onNodeWithText("Wecker bewerten").performScrollTo().performClick()
        assertEquals("https://play.google.com/store/apps/details?id=de.reiswienudel.wecker", opened)
    }

    @Test fun weitereAppsOeffnenDenPlayStore() {
        val opened = mutableListOf<String>()
        rule.setContent { OptikTheme(dynamic = false) { OurAppsScreen({}, { opened += it }) } }
        for (name in listOf("Dashi", "Calyni", "Notoli", "Senpli", "Kontakte", "Rechner", "Tastatur", "Alle Apps im Play Store ansehen")) rule.onNodeWithText(name).performScrollTo().performClick()
        assertEquals(listOf("dashi", "kalender", "notizen", "mail", "kontakte", "rechner", "tastatur").map { "https://play.google.com/store/apps/details?id=de.reiswienudel.$it" }, opened.dropLast(1))
        assertEquals("https://play.google.com/store/apps/developer?id=Reis+wie+Nudel+%7C+Philipp+Reis", opened.last())
    }

    /** Die Schrift muss auf jeder Stufe des Hellwerdens lesbar sein. */
    @Test fun hellWerdenBleibtLesbar() {
        for (i in 0..100) {
            val part = i / 100f
            val (dark, light) = listOf(sky(part).luminance(), ink(part).luminance()).sorted()
            val ratio = (light + 0.05f) / (dark + 0.05f)
            assertTrue("$i: $ratio", ratio >= 4.5f)
        }
    }

    @Test fun listeZeigtSchalterUndSchlummern() {
        var toggled: Pair<Int, Boolean>? = null
        rule.setContent {
            OptikTheme(dynamic = false) {
                AlarmsContent(
                    listOf(Alarm(1, 420, days = AlarmPlan.EVERY_DAY, label = "Arbeit"), Alarm(2, 540, enabled = false), Alarm(3, 600, enabled = false, snoozeAt = 0)),
                    emptyList(), null, rememberLazyListState(), {}, {}, {}, { alarm, on -> toggled = alarm.id to on },
                )
            }
        }
        rule.onNodeWithContentDescription("09:00").assertIsOff()
        rule.onNodeWithContentDescription("10:00").assertIsOn()
        rule.onNodeWithContentDescription("07:00 Arbeit").assertIsOn().performClick()
        assertEquals(1 to false, toggled)
    }

    @Test fun nichtSichtbareSeitenRuhen() {
        var rest by mutableStateOf(true)
        var ticks = 0
        val time = TestTime("2026-12-31T22:00")
        rule.setContent { Resting(rest) { rememberTicks(true, 100) { ticks++; time.clocks() } } }
        fun later(): Int { val before = ticks; rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle(); return ticks - before }
        rule.waitForIdle()
        assertEquals("nicht zu sehen", 0, later())
        rest = false; rule.waitForIdle()
        assertTrue("zu sehen", later() >= 10)
        rest = true; rule.waitForIdle()
        assertEquals("wieder weg", 0, later())
    }

    @Test fun nichtStoerenMitUndOhneWecker() {
        assertTrue("völlige Stille", Obstacle.silences(NotificationManager.INTERRUPTION_FILTER_NONE, true))
        assertTrue("an, Wecker stumm", Obstacle.silences(NotificationManager.INTERRUPTION_FILTER_PRIORITY, false))
        assertFalse("an, Wecker erlaubt", Obstacle.silences(NotificationManager.INTERRUPTION_FILTER_PRIORITY, true))
        assertFalse("nur Wecker", Obstacle.silences(NotificationManager.INTERRUPTION_FILTER_ALARMS, false))
        assertTrue("noch aus, würde aber stumm schalten", Obstacle.silences(NotificationManager.INTERRUPTION_FILTER_ALL, false))
    }

    @Test fun beimStellenWarntLautstaerkeNull() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, 0, 0)
        val graph = testGraph(TestTime("2026-12-29T22:00"))
        val messages = Messages()
        rule.setContent { OptikTheme(dynamic = false) { AlarmEditScreen(graph, 0, messages) {} } }
        rule.onNodeWithText("Speichern").performClick()
        rule.waitUntil(5_000) { messages.warning.isNotEmpty() }
        assertTrue(Obstacle.VOLUME in messages.warning)
        assertEquals("gestellt ist er trotzdem", 1, runBlocking { graph.alarms.alarms.first() }.size)
    }

    @Test fun warnungNenntDenGrundUndFuehrtHin() {
        var opened: Obstacle? = null
        rule.setContent { OptikTheme(dynamic = false) { ObstacleDialog(listOf(Obstacle.VOLUME, Obstacle.SILENCE), { opened = it }, {}) } }
        rule.onNodeWithText("Weckerlautstärke ist auf null", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Einstellungen").performClick()
        assertEquals(Obstacle.VOLUME, opened)
    }

    @Test fun ohneTonUndVibrationFragtNach() {
        val graph = testGraph(TestTime("2026-12-29T22:00"))
        val id = runBlocking { graph.alarms.save(Alarm(minutes = 420, soundUri = SILENT, vibrate = false)) }.id
        var closed = false
        rule.setContent { OptikTheme(dynamic = false) { AlarmEditScreen(graph, id, Messages()) { closed = true } } }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Speichern").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Speichern").performClick()
        rule.onNodeWithText("Ohne Ton und Vibration?").assertIsDisplayed()
        assertFalse(closed)
        rule.onNodeWithText("Trotzdem speichern").performClick()
        rule.waitUntil(5_000) { closed }
    }

    @Test fun timerBrauchtEineZeit() {
        rule.setContent {
            OptikTheme(dynamic = false) {
                var digits by remember { mutableStateOf("") }
                TimerForm(digits, "", false, { digits = it }, {}, {}, {})
            }
        }
        rule.onNodeWithText("Starten").assertIsNotEnabled()
        rule.onNodeWithText("5").performClick()
        rule.onNodeWithText("Starten").assertIsEnabled()
        rule.onNodeWithContentDescription("5 Sek.").assertExists()
    }

    @Test fun klingelnMitZweiKnoepfen() {
        var pressed = ""
        rule.mainClock.autoAdvance = false // Das Symbol pulsiert ohne Ende.
        rule.setContent { OptikTheme(dynamic = false) { RingScreen(listOf(RingItem(RingKind.ALARM, 1, "Arbeit", 420)), 10, { pressed += "s" }, { pressed += "a" }) } }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Arbeit").assertIsDisplayed()
        rule.onNodeWithText("Schlummern, 10 Min.").assertIsDisplayed().performClick()
        rule.onNodeWithText("Aus").assertIsDisplayed().performClick()
        assertEquals("sa", pressed)
    }

    @Test fun timerKlingeltOhneSchlummern() {
        rule.mainClock.autoAdvance = false
        rule.setContent { OptikTheme(dynamic = false) { RingScreen(listOf(RingItem(RingKind.TIMER, 1, "", length = 300_000)), 10, {}, {}) } }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("5 Min. vorbei").assertIsDisplayed()
        rule.onNodeWithText("Schlummern, 10 Min.").assertDoesNotExist()
    }
}

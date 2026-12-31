// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.voice

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.provider.AlarmClock
import androidx.test.core.app.ApplicationProvider
import de.reiswienudel.wecker.TestTime
import de.reiswienudel.wecker.alarm.AlarmPlan
import de.reiswienudel.wecker.data.Alarm
import de.reiswienudel.wecker.forgetAlarms
import de.reiswienudel.wecker.stands
import de.reiswienudel.wecker.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceRequestTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun alarm(hour: Int) = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, hour)

    @Test fun liestWeckerUndTimer() {
        val set = VoiceRequest.read(
            alarm(6).putExtra(AlarmClock.EXTRA_MINUTES, 45).putExtra(AlarmClock.EXTRA_MESSAGE, " Sport ").putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, arrayListOf(Calendar.MONDAY, Calendar.SUNDAY)),
        ) as VoiceRequest.SetAlarm
        assertEquals(Alarm(minutes = 405, days = 0b1000001, label = "Sport"), set.alarm)
        assertTrue(set.quiet)
        assertEquals(VoiceRequest.SetTimer(300_000, "", false), VoiceRequest.read(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, 300)))
    }

    @Test fun unsinnFragtNachStattZuRaten() {
        assertEquals(VoiceRequest.AskAlarm, VoiceRequest.read(Intent(AlarmClock.ACTION_SET_ALARM)))
        assertEquals(VoiceRequest.AskAlarm, VoiceRequest.read(alarm(25)))
        assertEquals(VoiceRequest.AskAlarm, VoiceRequest.read(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, "sieben")))
        assertEquals(VoiceRequest.AskTimer, VoiceRequest.read(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, -5)))
        val silent = VoiceRequest.read(alarm(7).putExtra(AlarmClock.EXTRA_RINGTONE, AlarmClock.VALUE_RINGTONE_SILENT).putExtra(AlarmClock.EXTRA_VIBRATE, false)) as VoiceRequest.SetAlarm
        assertTrue("stumm ohne Vibration kann niemand von außen stellen", silent.alarm.vibrate)
    }

    @Test fun loeschenUndAusschaltenGibtEsNicht() {
        for (action in listOf(AlarmClock.ACTION_DISMISS_ALARM, AlarmClock.ACTION_SNOOZE_ALARM, AlarmClock.ACTION_DISMISS_TIMER)) {
            assertNull(VoiceRequest.read(Intent(action)))
            assertTrue(action, context.packageManager.queryIntentActivities(Intent(action).setPackage(context.packageName), 0).isEmpty())
        }
    }

    @Test fun stoertKeinSchlummernUndStelltAuchBestehende() = runBlocking {
        val time = TestTime("2026-12-29T22:00")
        val alarms = testGraph(time).alarms
        val once = alarms.add(Alarm(minutes = 420))!!
        context.forgetAlarms() // „Beenden erzwingen“
        alarms.add(Alarm(minutes = 420))
        assertEquals("steht wieder beim System", 1, context.stands().size)
        time.pass("2026-12-30T07:00")
        alarms.ring(once.id)
        alarms.snooze(once.id, 10)
        val second = alarms.add(Alarm(minutes = 420))!!
        assertTrue("ein zweiter", second.id != once.id)
        assertEquals("das Schlummern bleibt", time.at("2026-12-30T07:10"), alarms.byId(once.id)!!.snoozeAt)
        val timers = testGraph(time).timers
        repeat(100) { assertTrue(timers.add(60_000, "")) }
        assertTrue("Timer verdrängen keine Wecker", !timers.add(60_000, ""))
    }

    @Test fun zweiAuftraegeKurzHintereinanderStehenBeide() {
        val alarms = testGraph(TestTime("2026-12-29T22:00")).alarms
        val activity = Robolectric.buildActivity(VoiceActivity::class.java, alarm(6).putExtra(AlarmClock.EXTRA_SKIP_UI, true)).create()
        activity.newIntent(alarm(7).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
        for (i in 1..300) if (!activity.get().isFinishing) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        assertTrue("schließt sich, wenn beide stehen", activity.get().isFinishing)
        assertEquals(listOf(360, 420), runBlocking { alarms.alarms.first() }.map { it.minutes })
        assertEquals(2, context.stands().size)
    }

    @Test fun kommtNurDazu() = runBlocking {
        val time = TestTime("2026-12-29T22:00")
        val alarms = testGraph(time).alarms
        val own = alarms.save(Alarm(minutes = 420, label = "Arbeit", days = AlarmPlan.WORKDAYS))
        val first = alarms.add(Alarm(minutes = 420))!!
        assertEquals("zweimal gesagt ist ein Wecker", first, alarms.add(Alarm(minutes = 420)))
        assertEquals("der eigene bleibt", own, alarms.byId(own.id))
        alarms.setEnabled(first.id, false)
        assertEquals("ausgeschaltet und neu gewünscht: er klingelt", time.at("2026-12-30T07:00"), alarms.add(Alarm(minutes = 420))!!.nextAt)
        assertEquals(2, context.stands().size)
        for (minute in 0 until 98) alarms.add(Alarm(minutes = minute))
        assertNull("nicht mehr als 100", alarms.add(Alarm(minutes = 1000)))
        assertEquals(100, alarms.alarms.first().size)
    }
}

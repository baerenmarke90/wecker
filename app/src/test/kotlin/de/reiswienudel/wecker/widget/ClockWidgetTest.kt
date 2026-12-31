// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.Shortcuts
import de.reiswienudel.wecker.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36], qualifiers = "de-w411dp-h891dp-420dpi")
class ClockWidgetTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun show(width: Int, height: Int): View {
        val options = Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width); putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height) }
        return ClockWidget.views(context, options).apply(context, FrameLayout(context))
    }

    /** Wie viel Platz ein Feld gibt, ist je Startbildschirm verschieden. Die Uhr bleibt so breit wie die Symbole dort, und der Name passt hin. */
    private fun check(view: View, width: Int, height: Int, icon: Float) {
        val density = context.resources.displayMetrics.density
        view.measure(View.MeasureSpec.makeMeasureSpec((width * density).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((height * density).toInt(), View.MeasureSpec.EXACTLY))
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val clock = view.findViewById<View>(R.id.clock)
        assertEquals(icon * density, clock.width.toFloat(), 1f)
        assertEquals(clock.width, clock.height)
        assertTrue("oben nicht abgeschnitten", clock.top >= 0)
        val name = (view as android.widget.LinearLayout).getChildAt(1) as TextView
        assertEquals(context.getString(R.string.app_name), name.text.toString())
        assertEquals("nicht abgeschnitten", name.text.length, name.layout.getLineEnd(0))
        assertTrue(name.bottom <= view.height)
    }

    @Test fun imEngenRasterSoGrossWieEinSymbol() = check(show(58, 97), 58, 97, 54.5f)

    @Test @Config(sdk = [29]) fun imWeitenRasterGroesser() = check(show(88, 97), 88, 97, 60.3f)

    @Test @Config(sdk = [29]) fun grossGezogenOhneNamen() {
        assertNull(show(200, 200).findViewById<View>(R.id.clock))
        assertNotNull(show(200, 90).findViewById<View>(R.id.clock))
    }

    @Test fun menueAmSymbol() {
        val entries = Shortcuts.list(context)
        assertEquals(listOf("Neuer Wecker", "Neuer Timer", "Stoppuhr"), entries.map { it.shortLabel.toString() })
        assertEquals(listOf(Tab.ALARMS, Tab.TIMERS, Tab.STOPWATCH).map { it.name }, entries.map { it.intent!!.getStringExtra("tab") })
        assertEquals(listOf(true, true, false), entries.map { it.intent!!.getBooleanExtra("new", false) })
    }
}

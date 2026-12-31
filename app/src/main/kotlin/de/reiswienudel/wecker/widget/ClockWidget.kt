// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import de.reiswienudel.wecker.HauptActivity
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.graph
import kotlin.math.roundToInt

/** Das App-Symbol als laufende Uhr für den Startbildschirm. Die Zeiger bewegt Android, hier kommt nur der Tipp dazu. Der Name der Klasse darf sich nicht ändern, sonst verschwindet die Uhr nach einem Update. */
class ClockWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = ids.forEach { manager.updateAppWidget(it, views(context, manager.getAppWidgetOptions(it))) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = manager.updateAppWidget(id, views(context, options))

    companion object {
        /** Was sich verstellen lässt: Größe und Schrift in Prozent, die Höhe in Punkten nach unten. Kein Name heißt 0. */
        val SIZES = 70..130
        val SHIFTS = -12..12
        val NAMES = 70..140

        /** Verstellen lässt sich die Uhr erst ab Android 12. */
        val canResize = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

        /**
         * Maße wie bei den App-Symbolen, in dp, gemessen auf einem Pixel. Stehen auch in den Layouts.
         * [text] ist die Schrift in sp, [gap] der Abstand darüber, [top] und [bottom] schieben das Ganze auf die Höhe der Nachbarn.
         */
        private class Measure(val icon: Float, val text: Float, val gap: Float, val top: Float, val bottom: Float)

        private val NARROW = Measure(54.5f, 11.5f, 7f, 0f, 13f)
        private val BROAD = Measure(60.3f, 14f, 9f, 2.5f, 0f)

        /** So hoch ist eine Zeile im Verhältnis zur Schrift. */
        private const val LINE = 1.345f

        /** Ab dieser Breite in dp ist es ein weites Raster. Enge geben einem Feld rund 58 bis 66 dp. */
        private const val WIDE = 75f

        /** Ab hier in dp ist genug Platz für die große Uhr ohne Namen. */
        private const val LARGE = 130f

        internal fun views(context: Context, options: Bundle): RemoteViews {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return RemoteViews(mapOf(SizeF(1f, 1f) to small(context, false), SizeF(WIDE, 1f) to small(context, true), SizeF(LARGE, LARGE) to large(context)))
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            return if (minOf(width, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)) >= LARGE) large(context) else small(context, width >= WIDE)
        }

        private fun large(context: Context) = RemoteViews(context.packageName, R.layout.clock_widget_large).opens(context)

        private fun small(context: Context, wide: Boolean) = RemoteViews(context.packageName, if (wide) R.layout.clock_widget_wide else R.layout.clock_widget).opens(context).apply {
            setLightBackgroundLayoutId(if (wide) R.layout.clock_widget_wide_light else R.layout.clock_widget_light)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@apply
            val settings = context.graph.settings.settings.value
            val m = if (wide) BROAD else NARROW
            val size = m.icon * settings.clockSize / 100
            setViewLayoutWidth(R.id.clock, size, TypedValue.COMPLEX_UNIT_DIP)
            setViewLayoutHeight(R.id.clock, size, TypedValue.COMPLEX_UNIT_DIP)
            // Die Namen im Startbildschirm wachsen mit Androids Schriftgröße, also auch dieser.
            val plain = m.text * LINE
            val name = plain * context.resources.configuration.fontScale * settings.clockName / 100
            setViewVisibility(R.id.name, if (settings.clockName == 0) View.GONE else View.VISIBLE)
            if (settings.clockName > 0) setViewLayoutHeight(R.id.name, name, TypedValue.COMPLEX_UNIT_DIP)
            // Die Uhr bleibt auf ihrer Höhe, auch wenn der Name größer wird oder fehlt.
            val down = settings.clockShift + if (settings.clockName > 0) (name - plain) / 2 else -(plain + m.gap) / 2
            fun px(dp: Float) = (dp * context.resources.displayMetrics.density).roundToInt()
            setViewPadding(android.R.id.background, 0, px(m.top + (2 * down).coerceAtLeast(0f)), 0, px(m.bottom + (-2 * down).coerceAtLeast(0f)))
        }

        private fun RemoteViews.opens(context: Context) = apply {
            val open = Intent(context, HauptActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }

        private fun ids(context: Context) = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, ClockWidget::class.java))

        /** Beendet jemand die App zwangsweise, nimmt Android der Uhr den Tipp. Beim nächsten Öffnen bekommt sie ihn hier zurück. */
        fun refresh(context: Context) {
            runCatching { ClockWidget().onUpdate(context, AppWidgetManager.getInstance(context), ids(context)) }
        }

        /** Liegt die Uhr schon auf dem Startbildschirm? */
        fun placed(context: Context): Boolean = runCatching { ids(context).isNotEmpty() }.getOrDefault(false)

        /** Nicht jeder Startbildschirm nimmt eine Uhr aus der App heraus an. */
        fun canPin(context: Context): Boolean = AppWidgetManager.getInstance(context)?.isRequestPinAppWidgetSupported == true

        /** Fragt den Startbildschirm, ob er die Uhr hinlegt. Das bestätigt der Nutzer dort. */
        fun pin(context: Context) {
            runCatching { AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, ClockWidget::class.java), null, null) }
        }
    }
}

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
import android.widget.RemoteViews
import de.reiswienudel.wecker.HauptActivity
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.graph

/** Das App-Symbol als laufende Uhr für den Startbildschirm. Die Zeiger bewegt Android, hier kommt nur der Tipp dazu. Der Name der Klasse darf sich nicht ändern, sonst verschwindet die Uhr nach einem Update. */
class ClockWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = ids.forEach { manager.updateAppWidget(it, views(context, manager.getAppWidgetOptions(it))) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = manager.updateAppWidget(id, views(context, options))

    companion object {
        /** Zur Wahl stehende Größen in Prozent. Ein Schritt sind gut anderthalb Punkte am Bildschirm. */
        val SIZES = (82..118 step 3).toList()

        /** Die Größe lässt sich erst ab Android 12 von hier aus ändern. */
        val canResize = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

        /** So breit sind App-Symbole in dp, gemessen auf einem Pixel: in engen Rastern mit fünf Spalten und in weiten mit vier. Steht auch in clock_widget.xml und clock_widget_wide.xml. */
        private const val ICON = 54.5f
        private const val ICON_WIDE = 60.3f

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
            val size = (if (wide) ICON_WIDE else ICON) * context.graph.settings.settings.value.clockSize / 100
            setViewLayoutWidth(R.id.clock, size, TypedValue.COMPLEX_UNIT_DIP)
            setViewLayoutHeight(R.id.clock, size, TypedValue.COMPLEX_UNIT_DIP)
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

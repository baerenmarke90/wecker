// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import de.reiswienudel.wecker.HauptActivity
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.graph
import kotlin.math.roundToInt

/** Das App-Symbol als laufende Uhr für den Startbildschirm. Die Zeiger bewegt Android, hier kommt nur der Tipp dazu. Der Name der Klasse darf sich nicht ändern, sonst verschwindet die Uhr nach einem Update. */
class ClockWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = manager.updateAppWidget(ids, views(context))

    companion object {
        /** Zur Wahl stehende Größen in Prozent. Ein Schritt sind rund zwei Punkte am Bildschirm, feiner sieht man es nicht. */
        val SIZES = (72..120 step 4).toList()

        /** Schiebt die Uhr so weit nach oben, wie dort die App-Symbole über ihrem Namen sitzen. */
        private const val BELOW = 6f

        /** Der Rand links und rechts in dp. Bei 100 ist die Uhr am Emulator so breit wie ein App-Symbol, 52 dp. */
        internal fun side(percent: Int): Float = 7.5f - (percent - 100) * 0.26f

        fun views(context: Context): RemoteViews {
            val open = Intent(context, HauptActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return RemoteViews(context.packageName, R.layout.clock_widget).apply {
                val density = context.resources.displayMetrics.density
                val side = (side(context.graph.settings.settings.value.clockSize) * density).roundToInt()
                setViewPadding(android.R.id.background, side, 0, side, (BELOW * density).roundToInt())
                setLightBackgroundLayoutId(R.layout.clock_widget_light)
                setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
        }

        /** Beendet jemand die App zwangsweise, nimmt Android der Uhr den Tipp. Beim nächsten Öffnen bekommt sie ihn hier zurück. */
        fun refresh(context: Context) {
            runCatching { AppWidgetManager.getInstance(context)?.updateAppWidget(ComponentName(context, ClockWidget::class.java), views(context)) }
        }

        /** Liegt die Uhr schon auf dem Startbildschirm? */
        fun placed(context: Context): Boolean = runCatching { AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, ClockWidget::class.java)).isNotEmpty() }.getOrDefault(false)

        /** Nicht jeder Startbildschirm nimmt eine Uhr aus der App heraus an. */
        fun canPin(context: Context): Boolean = AppWidgetManager.getInstance(context)?.isRequestPinAppWidgetSupported == true

        /** Fragt den Startbildschirm, ob er die Uhr hinlegt. Das bestätigt der Nutzer dort. */
        fun pin(context: Context) {
            runCatching { AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, ClockWidget::class.java), null, null) }
        }
    }
}

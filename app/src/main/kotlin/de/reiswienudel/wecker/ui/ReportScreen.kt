// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.reiswienudel.optik.Group
import de.reiswienudel.optik.Note
import de.reiswienudel.optik.Optik
import de.reiswienudel.optik.OptikType
import de.reiswienudel.optik.Page
import de.reiswienudel.wecker.BuildConfig
import de.reiswienudel.wecker.R

const val MAIL = "kontakt@reiswienudel.de"

/** Was in einer Meldung steht: Fassung, Gerät und die Rechte, ohne die ein Wecker still bleiben kann. Keine Weckzeiten, keine Namen. */
data class Report(val app: String, val android: String, val device: String, val exact: Boolean, val notices: Boolean, val fullScreen: Boolean, val battery: Boolean) {
    fun subject(context: Context) = context.getString(R.string.report_subject, app)

    fun text(context: Context): String {
        fun yes(value: Boolean) = context.getString(if (value) R.string.yes else R.string.no)
        return listOf(
            context.getString(R.string.report_ask), "", "", "---",
            context.getString(R.string.report_app, app), context.getString(R.string.report_android, android), context.getString(R.string.report_device, device),
            context.getString(R.string.report_exact, yes(exact)), context.getString(R.string.report_notices, yes(notices)), context.getString(R.string.report_full, yes(fullScreen)), context.getString(R.string.report_battery, yes(battery)),
        ).joinToString("\n")
    }

    companion object {
        fun of(context: Context): Report {
            val notices = context.getSystemService(NotificationManager::class.java)
            return Report(
                "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", "${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT})", "${Build.MANUFACTURER} ${Build.MODEL}",
                exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms(),
                notices = notices.areNotificationsEnabled(),
                fullScreen = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || notices.canUseFullScreenIntent(),
                battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
            )
        }
    }
}

/** Öffnet die Mail-App mit fertigem Text. Abschicken tut der Mensch selbst. Falsch, wenn es keine gibt. */
fun Context.writeMail(subject: String, text: String): Boolean {
    val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$MAIL")).putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, text)
    return runCatching { startActivity(mail) }.isSuccess
}

@Composable
fun ReportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val report = remember { Report.of(context) }
    ReportContent(report, { subject, text -> context.writeMail(subject, text) }, onBack)
}

/** Zeigt erst alles, was in der Mail stehen wird. [send] sagt, ob sich eine Mail-App geöffnet hat. */
@Composable
fun ReportContent(report: Report, send: (String, String) -> Boolean, onBack: () -> Unit) = Page(stringResource(R.string.report), onBack) {
    val context = LocalContext.current
    val subject = report.subject(context)
    val text = report.text(context)
    var missing by rememberSaveable { mutableStateOf(false) }
    Note(stringResource(R.string.report_note))
    Group({
        SelectionContainer {
            Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.report_to, MAIL), color = Optik.colors.secondaryLabel, style = OptikType.subhead)
                Text(subject, color = Optik.colors.label, style = OptikType.sender)
                Text(text, color = Optik.colors.label, style = OptikType.subhead)
            }
        }
    })
    if (missing) Note(stringResource(R.string.report_no_mail, MAIL), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
        Button({ missing = !send(subject, text) }, ButtonDefaults.shapes(), Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.report_open)) }
        FilledTonalButton(
            { context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(subject, "$MAIL\n$subject\n\n$text")) },
            ButtonDefaults.shapes(), Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) { Text(stringResource(R.string.report_copy)) }
    }
}

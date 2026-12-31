// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.reiswienudel.optik.Group
import de.reiswienudel.optik.Ico
import de.reiswienudel.optik.Note
import de.reiswienudel.optik.Optik
import de.reiswienudel.optik.Page
import de.reiswienudel.optik.RowItem
import de.reiswienudel.wecker.R
import de.reiswienudel.optik.R as O

private class OurApp(@param:StringRes val name: Int, @param:StringRes val use: Int, @param:DrawableRes val logo: Int, val id: String)

/** Nur, was im Play Store öffentlich ist. Neue Apps hier eintragen, sobald sie es sind. */
private val ourApps = listOf(
    OurApp(R.string.dashi, R.string.dashi_use, R.drawable.app_dashi, "de.reiswienudel.dashi"),
    OurApp(R.string.calyni, R.string.calyni_use, R.drawable.app_calyni, "de.reiswienudel.kalender"),
    OurApp(R.string.notoli, R.string.notoli_use, R.drawable.app_notoli, "de.reiswienudel.notizen"),
    OurApp(R.string.senpli, R.string.senpli_use, R.drawable.app_senpli, "de.reiswienudel.mail"),
    OurApp(R.string.contacts, R.string.contacts_use, R.drawable.app_kontakte, "de.reiswienudel.kontakte"),
    OurApp(R.string.calculator, R.string.calculator_use, R.drawable.app_rechner, "de.reiswienudel.rechner"),
    OurApp(R.string.keyboard, R.string.keyboard_use, R.drawable.app_tastatur, "de.reiswienudel.tastatur"),
)

private const val STORE = "https://play.google.com/store/apps/"

/**
 * Weitere Apps von Reis wie Nudel, nur Links in den Play Store. Ob eine davon installiert ist, fragt der Wecker nicht.
 * Diese Seite bleibt der einzige Ort dafür: Als Banner oder Einblendung wäre es Werbung, und die gibt es hier nicht.
 */
@Composable
fun OurAppsScreen(onBack: () -> Unit, open: (String) -> Unit = openWeb()) = Page(stringResource(R.string.our_apps), onBack) {
    val away: @Composable () -> Unit = { Ico(O.drawable.lucide_external_link, tint = Optik.colors.secondaryLabel, size = 20.dp) }
    Note(stringResource(R.string.our_apps_text))
    Group(*ourApps.map<OurApp, @Composable () -> Unit> { app ->
        {
            RowItem(
                stringResource(app.name), stringResource(app.use),
                lead = { Image(painterResource(app.logo), null, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))) }, trail = away,
                onClick = { open("${STORE}details?id=${app.id}") },
            )
        }
    }.toTypedArray())
    Spacer(Modifier.height(16.dp))
    Group({ RowItem(stringResource(R.string.our_apps_all), trail = away, onClick = { open(STORE + "developer?id=Reis+wie+Nudel+%7C+Philipp+Reis") }) })
}

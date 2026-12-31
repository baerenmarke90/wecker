// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.reiswienudel.optik.OptikType
import de.reiswienudel.wecker.R

/** Von der Nacht zum Morgen. Eigene Farben, denn hier ist die Farbe das Licht. */
private val SKY = listOf(Color(0xFF120503), Color(0xFF7A2A0C), Color(0xFFFFB35C), Color(0xFFFFF3E0)) // Farben eines Sonnenaufgangs

/** Die Farbe zu [part], von 0 bis 1. */
internal fun sky(part: Float): Color {
    val at = part.coerceIn(0f, 1f) * (SKY.size - 1)
    val i = at.toInt().coerceAtMost(SKY.size - 2)
    return lerp(SKY[i], SKY[i + 1], at - i)
}

/** Die Schrift dazu: weiß, solange sie sich besser abhebt als schwarz. */
internal fun ink(part: Float): Color = if (sky(part).luminance() < 0.179f) Color.White else Color.Black // lesbar auf jeder Stufe

/** Der Bildschirm vor dem Wecken: Uhrzeit, wann es klingelt, und ein Knopf für alle, die es doch dunkel wollen. Geweckt wird auch danach. */
@Composable
fun DawnScreen(at: Long, part: Float, onClose: () -> Unit) {
    val context = LocalContext.current
    val now by rememberMinute()
    val ink = ink(part)
    Column(
        Modifier.fillMaxSize().background(sky(part)).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Text(TimeTexts.time(context, now), style = OptikType.largeTitle.copy(fontSize = 64.sp, lineHeight = 72.sp), color = ink, textAlign = TextAlign.Center) // große Uhrzeit wie beim Klingeln
        Text(stringResource(R.string.dawn_rings, TimeTexts.time(context, at)), Modifier.padding(top = 8.dp), style = OptikType.body, color = ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(48.dp))
        TextButton(onClose, colors = ButtonDefaults.textButtonColors(contentColor = ink)) { Text(stringResource(R.string.dawn_close)) }
    }
}

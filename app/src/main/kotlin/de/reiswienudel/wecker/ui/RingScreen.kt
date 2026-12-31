// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.reiswienudel.optik.OptikType
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.ring.RingItem
import de.reiswienudel.wecker.ring.RingKind
import de.reiswienudel.optik.R as O

private val StopText = Color(0xFF22305A) // Nachtblau auf Weiß

/** Beim Klingeln: Uhrzeit, Name und zwei große Knöpfe, die man auch verschlafen trifft. „Schlummern“ ist der größere, „Aus“ liegt mit Abstand darunter. */
@Composable
fun RingScreen(items: List<RingItem>, snoozeMinutes: Int, onSnooze: () -> Unit, onStop: () -> Unit) {
    val context = LocalContext.current
    val now by rememberMinute()
    val alarms = items.any { it.kind == RingKind.ALARM }

    val head = @Composable { modifier: Modifier ->
        Column(modifier.verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            val pulse by rememberInfiniteTransition(label = "Klingeln").animateFloat(1f, 1.08f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "Klingeln")
            BigIcon(if (alarms) O.drawable.lucide_alarm_clock else R.drawable.ic_hourglass, Modifier.graphicsLayer { scaleX = pulse; scaleY = pulse }, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
            Spacer(Modifier.height(24.dp))
            Text(TimeTexts.time(context, now), style = OptikType.largeTitle.copy(fontSize = 72.sp, lineHeight = 80.sp, fontWeight = FontWeight(300)), color = Color.White, textAlign = TextAlign.Center) // große Uhrzeit
            Text(TimeTexts.names(context, items), Modifier.padding(top = 8.dp).semantics { heading() }, style = OptikType.heroTitle, color = Color.White, textAlign = TextAlign.Center)
            if (items.isNotEmpty()) Text(TimeTexts.times(context, items), Modifier.padding(top = 4.dp), style = OptikType.body, color = Color.White, textAlign = TextAlign.Center)
        }
    }
    val buttons = @Composable { modifier: Modifier ->
        Column(modifier.widthIn(max = 480.dp).padding(24.dp), Arrangement.spacedBy(24.dp, Alignment.CenterVertically)) {
            // Die größten Knöpfe von Material 3 Expressive, über die ganze Breite. Beim Drücken werden die Ecken kantiger, der Platz bleibt gleich.
            val big = ButtonDefaults.ExtraLargeContainerHeight
            val large = ButtonDefaults.LargeContainerHeight
            val text = ButtonDefaults.textStyleFor(large)
            val space = PaddingValues(horizontal = 24.dp, vertical = 16.dp)
            if (alarms) Button(onSnooze, ButtonDefaults.shapesFor(big), Modifier.fillMaxWidth().heightIn(min = big), colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer), contentPadding = space) {
                Text(stringResource(R.string.snooze_for, snoozeMinutes), style = text, textAlign = TextAlign.Center)
            }
            FilledTonalButton(onStop, ButtonDefaults.shapesFor(large), Modifier.fillMaxWidth().heightIn(min = large), colors = ButtonDefaults.filledTonalButtonColors(Color.White, StopText), contentPadding = space) {
                Text(stringResource(R.string.stop), style = text, textAlign = TextAlign.Center)
            }
        }
    }
    SkyBackdrop(now, Modifier.fillMaxSize())
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (maxHeight < 480.dp) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                head(Modifier.weight(1f).fillMaxHeight())
                buttons(Modifier.weight(1f).verticalScroll(rememberScrollState()))
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                head(Modifier.weight(1f).fillMaxWidth())
                buttons(Modifier)
            }
        }
    }
}

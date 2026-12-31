// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.reiswienudel.optik.Optik
import de.reiswienudel.optik.OptikType

/** Wie spät es ist, mit laufenden Sekunden, darunter der Tag. Läuft nur, solange die App zu sehen ist. */
@Composable
fun NowClock(modifier: Modifier = Modifier) {
    val now by rememberNow(1_000)
    NowClockContent(now, modifier)
}

@Composable
internal fun NowClockContent(now: Long, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val day = TimeTexts.fullDay(context, now)
    // Vorgelesen wird ohne Sekunden, sonst käme TalkBack nicht zur Ruhe.
    val spoken = TimeTexts.time(context, now) + ", " + day
    Column(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp).clearAndSetSemantics { contentDescription = spoken }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            TimeTexts.timeWithSeconds(context, now), Modifier.fillMaxWidth(), Optik.colors.label,
            autoSize = TextAutoSize.StepBased(24.sp, 52.sp), maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
            style = OptikType.largeTitle.copy(fontSize = 52.sp, lineHeight = 60.sp, fontFeatureSettings = "tnum"), // groß wie bei der Stoppuhr, bei großer Schrift und AM/PM kleiner
        )
        Text(day, color = Optik.colors.secondaryLabel, style = OptikType.subhead, textAlign = TextAlign.Center)
    }
}

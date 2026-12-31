// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.reiswienudel.optik.OptikType

/** Wie spät es ist, mit laufenden Sekunden, darunter der Tag. Steht auf dem Himmel und läuft nur, solange die App zu sehen ist. */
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
    val (big, small) = TimeTexts.clock(context, now)
    Column(modifier.clearAndSetSemantics { contentDescription = spoken }) {
        Text(
            buildAnnotatedString { append(big); withStyle(SpanStyle(fontSize = 0.42.em, color = Color.White.copy(alpha = 0.85f))) { append(" $small") } },
            color = Color.White, autoSize = TextAutoSize.StepBased(28.sp, 64.sp), maxLines = 1, softWrap = false,
            style = OptikType.largeTitle.copy(fontSize = 64.sp, lineHeight = 72.sp, fontWeight = FontWeight(300), fontFeatureSettings = "tnum"), // die große Uhr, bei großer Schrift und AM/PM kleiner
        )
        Text(day, color = Color.White, style = OptikType.body, maxLines = 1)
    }
}

// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.reiswienudel.optik.Ico
import de.reiswienudel.optik.Optik
import de.reiswienudel.optik.OptikMotion
import de.reiswienudel.optik.OptikType
import de.reiswienudel.optik.RowItem
import de.reiswienudel.wecker.R
import de.reiswienudel.optik.R as O

// Kleine Bausteine der App, direkt aus Material 3.

/** Der eine Knopf am unteren Rand einer Seite. Solange [busy] läuft, zählt kein zweiter Tipp. */
@Composable
fun BottomButton(text: String, enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit) {
    val page = Optik.colors.groupedBackground
    val below = WindowInsets.navigationBars.getBottom(LocalDensity.current)
    // Der Hintergrund reicht bis unter Androids Leiste, sonst scheinen dort die Zeilen durch.
    Box(Modifier.fillMaxWidth().drawBehind { drawRect(page, size = Size(size.width, size.height + below)) }, Alignment.Center) {
        Button({ if (!busy) onClick() }, ButtonDefaults.shapes(), Modifier.padding(16.dp).widthIn(max = ContentWidth).fillMaxWidth().heightIn(min = 56.dp), enabled = enabled) { Text(text) }
    }
}

/** „+“ unten rechts. */
@Composable
fun AddButton(label: String, onClick: () -> Unit) = FloatingActionButton(onClick, containerColor = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) { Ico(O.drawable.lucide_plus, tint = LocalContentColor.current, label = label) }

/** Eine Zeile mit eigenem Inhalt, rechts [trailing]. Bei sehr großer Schrift steht es darunter, sonst bliebe für den Text kaum Platz. */
@Composable
fun TrailingRow(modifier: Modifier, trailing: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (LocalDensity.current.fontScale > 1.5f) Column(modifier.fillMaxWidth()) {
        Column(Modifier.padding(end = 8.dp), content = content)
        Box(Modifier.align(Alignment.End)) { trailing() }
    } else Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp), content = content)
        trailing()
    }
}

/** Eine Angabe mit ihrem Wert am rechten Rand. */
@Composable
fun ValueRow(title: String, value: String, @DrawableRes icon: Int? = null) =
    RowItem(title, icon = icon, trail = { Text(value, style = OptikType.body.copy(fontFeatureSettings = "tnum"), color = Optik.colors.secondaryLabel) })

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BigIcon(@DrawableRes icon: Int, modifier: Modifier = Modifier, area: Color = Optik.colors.tonal, tint: Color = Optik.colors.onTonal) =
    Box(modifier.size(96.dp).background(area, MaterialShapes.Cookie9Sided.toShape()), Alignment.Center) { Ico(icon, tint = tint, size = 42.dp) }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Loading() = Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator() }

/** Ein Text oder Symbol geht weich in das nächste über. */
internal val blend: ContentTransform get() = fadeIn(tween(OptikMotion.swap)) togetherWith fadeOut(tween(OptikMotion.swap))

/** Kurz zu spüren, wenn etwas umschaltet. */
@Composable
fun rememberTick(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return { haptics.performHapticFeedback(HapticFeedbackType.ContextClick) }
}

/** Fragt nach der Weckzeit. Im Querformat passt kein Zifferblatt auf den Bildschirm, dann sind es zwei Felder zum Tippen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClockDialog(minutes: Int, onMinutes: (Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(minutes / 60, minutes % 60, DateFormat.is24HourFormat(LocalContext.current))
    val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    TimePickerDialog(
        onDismiss,
        confirmButton = { TextButton({ onMinutes(state.hour * 60 + state.minute) }) { Text(stringResource(R.string.ok)) } },
        title = { Text(stringResource(R.string.time), Modifier.padding(bottom = 16.dp), style = OptikType.sectionHeader) },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    ) { if (height < 480.dp) TimeInput(state) else TimePicker(state) }
}

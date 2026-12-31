// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import de.reiswienudel.optik.IcoButton
import de.reiswienudel.optik.Optik
import de.reiswienudel.optik.OptikType
import de.reiswienudel.wecker.R
import java.time.ZoneId
import kotlin.math.roundToInt
import de.reiswienudel.optik.R as O

/** Abstand zwischen den Karten einer Liste. */
val CardGap = 8.dp

/** So weit liegt das Blatt mit dem Inhalt über dem Himmel. */
private val Overlap = 26.dp
private val Bar = 60.dp

/**
 * Der Rahmen für Wecker, Timer und Stoppuhr: oben der Himmel zur Uhrzeit [now], darauf [hero], darunter ein Blatt mit [content]. Beim Scrollen bleibt vom Himmel eine Zeile mit [title].
 * [tall] gibt ihm mehr Platz, mit [marks] zieht darauf die Bahn mit den Weckzeiten. [add] liegt unten rechts darüber.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabPage(
    title: String,
    sub: String?,
    scroll: ScrollableState,
    onSettings: () -> Unit,
    tall: Boolean = false,
    now: Long = rememberMinute().value,
    marks: List<Long>? = null,
    hero: @Composable () -> Unit = { SkyTitle(title, sub) },
    add: @Composable () -> Unit = {},
    actions: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val density = LocalDensity.current
    val status = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    // Im Querformat und bei großer Schrift: erst der Inhalt, dann der Schmuck.
    val high = tall && maxHeight >= 560.dp
    val path = high && marks != null
    val grown = 1 + (density.fontScale - 1).coerceIn(0f, 1f) * 0.45f
    val full = status + if (high) 176.dp + 112.dp * grown else 40.dp + 100.dp * grown
    val small = status + Bar + Overlap
    val bar = rememberTopAppBarState()
    val header = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(bar, canScroll = { bar.collapsedFraction > 0f || scroll.canScrollForward || scroll.canScrollBackward })
    val room = with(density) { (full - small).toPx() }
    SideEffect { if (bar.heightOffsetLimit != -room) bar.heightOffsetLimit = -room }

    /** Die Höhe des Himmels gerade. Gelesen erst beim Anordnen, so baut das Scrollen nichts neu. */
    fun Modifier.sky(less: Int) = layout { measurable, constraints ->
        val height = (full.toPx() + bar.heightOffset - less).roundToInt().coerceAtLeast(0)
        val placed = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
        layout(placed.width, height) { placed.place(0, 0) }
    }
    Box(Modifier.fillMaxSize().nestedScroll(header.nestedScrollConnection)) {
        Box(Modifier.fillMaxWidth().sky(0).clipToBounds()) {
            SkyBackdrop(now, Modifier.fillMaxWidth().height(full), path, still = !path, marks = Sky.marks(marks.orEmpty(), now, ZoneId.systemDefault()))
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))) {
                Box(Modifier.padding(start = 24.dp, end = 96.dp, top = 12.dp).graphicsLayer { alpha = (1 - bar.collapsedFraction * 2).coerceIn(0f, 1f); translationY = bar.heightOffset * 0.3f }) { hero() }
                Column(Modifier.padding(start = 24.dp, end = 104.dp, top = 8.dp).graphicsLayer { alpha = (bar.collapsedFraction * 2 - 1).coerceIn(0f, 1f) }) {
                    Text(title, Modifier.semantics { heading() }, Color.White, style = OptikType.navTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (sub != null) Text(sub, color = Color.White, style = OptikType.footnote, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp)) { actions(); IcoButton(O.drawable.lucide_settings, stringResource(R.string.settings), tint = Color.White, onClick = onSettings) }
            }
        }
        Column(Modifier.fillMaxSize()) {
            val over = with(density) { Overlap.roundToPx() }
            Box(Modifier.fillMaxWidth().sky(over))
            Surface(Modifier.weight(1f).fillMaxWidth(), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), Optik.colors.groupedBackground) {
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) { content() }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).padding(16.dp)) { add() }
    }
}

/** Groß auf dem Himmel, wo keine Uhr steht. */
@Composable
fun SkyTitle(title: String, sub: String?) = Column(Modifier.padding(top = 16.dp)) {
    Text(title, color = Color.White, style = OptikType.largeTitle.copy(fontSize = 40.sp, lineHeight = 48.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (sub != null) Text(sub, color = Color.White, style = OptikType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Steht oben auf dem Blatt. */
@Composable
fun SheetTitle(text: String) = Text(text, Modifier.padding(start = 6.dp, end = 6.dp, bottom = 14.dp), Optik.colors.label, style = OptikType.sender)

/** Vor dem Himmel sind Androids Symbole oben immer hell, danach wieder wie vorher. */
@Composable
fun LightStatusIcons() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val before = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = before }
    }
}

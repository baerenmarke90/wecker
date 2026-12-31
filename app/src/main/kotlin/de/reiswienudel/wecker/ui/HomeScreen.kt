// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import de.reiswienudel.optik.AskDialog
import de.reiswienudel.optik.Ico
import de.reiswienudel.optik.MessageHost
import de.reiswienudel.optik.Optik
import de.reiswienudel.optik.R as O
import de.reiswienudel.wecker.Graph
import de.reiswienudel.wecker.R
import de.reiswienudel.wecker.Tab
import de.reiswienudel.wecker.settings.Moved
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Eine Meldung unten, mit [undo] auch „Rückgängig“. */
class Message(val text: String, val undo: (() -> Unit)? = null)

/** Die eine Meldung der App. Liegt über den Seiten, damit „Klingelt in …“ nach dem Zurückgleiten zu sehen ist. */
@Stable
class Messages {
    var current by mutableStateOf<Message?>(null)

    /** Nach dem Stellen oder Einschalten eines Weckers: was ihn am Klingeln hindert. Steht als Rückfrage da, eine Zeile in der Liste übersieht man abends. */
    var warning by mutableStateOf<List<Obstacle>>(emptyList())
}

/** Nach dem Umzug: was gestellt ist. */
@Composable
fun MovedDialog(moved: Moved, onDismiss: () -> Unit) {
    val count = if (moved.alarms == 0) stringResource(R.string.moved_none) else pluralStringResource(R.plurals.moved_alarms, moved.alarms, moved.alarms)
    AskDialog(
        stringResource(R.string.moved), if (moved.sounds) count + " " + stringResource(R.string.moved_sounds) else count, stringResource(R.string.ok),
        onConfirm = onDismiss, onDismiss = onDismiss, dismiss = null,
    )
}

@Composable
fun ObstacleDialog(obstacles: List<Obstacle>, onSettings: (Obstacle) -> Unit, onDismiss: () -> Unit) {
    val lines = obstacles.map { "${stringResource(it.title)}. ${stringResource(it.text)}" }
    AskDialog(
        stringResource(R.string.obstacle_dialog), lines.joinToString("\n\n"), stringResource(R.string.settings),
        onConfirm = { onSettings(obstacles.first()) }, onDismiss = onDismiss, dismiss = stringResource(R.string.later),
    )
}

@Composable
fun rememberMessages(): Messages = remember { Messages() }

private class Page(val tab: Tab, val icon: Int, val label: Int)

private val PAGES = listOf(
    Page(Tab.ALARMS, O.drawable.lucide_alarm_clock, R.string.alarms),
    Page(Tab.TIMERS, R.drawable.ic_hourglass, R.string.timer),
    Page(Tab.STOPWATCH, R.drawable.ic_stopwatch, R.string.stopwatch),
)

/** Mit [rest] stehen Uhren, Sterne und Wellen im Inhalt still. Das spart Akku. */
@Composable
fun Resting(rest: Boolean, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLifecycleOwner provides rememberLifecycleOwner(if (rest) Lifecycle.State.CREATED else Lifecycle.State.RESUMED), content = content)

/** Die drei Seiten mit der unteren Leiste. */
@Composable
fun HomeScreen(graph: Graph, messages: Messages, requested: Tab?, onHandled: () -> Unit, onAlarm: (Int) -> Unit, onTimer: () -> Unit, onSettings: () -> Unit) {
    LightStatusIcons()
    val pager = rememberPagerState { PAGES.size }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val undo = stringResource(R.string.undo)
    LaunchedEffect(messages.current) {
        val message = messages.current ?: return@LaunchedEffect
        try {
            val duration = if (message.undo == null) SnackbarDuration.Short else SnackbarDuration.Long
            if (snackbar.showSnackbar(message.text, if (message.undo == null) null else undo, duration = duration) == SnackbarResult.ActionPerformed) message.undo?.invoke()
        } finally {
            // Auch wenn jemand vorher eine andere Seite öffnet: Später stimmt die Meldung nicht mehr.
            if (messages.current === message) messages.current = null
        }
    }
    LaunchedEffect(requested) {
        if (requested != null) {
            pager.scrollToPage(requested.ordinal)
            onHandled()
        }
    }
    Scaffold(
        containerColor = Optik.colors.groupedBackground,
        bottomBar = {
            NavigationBar {
                PAGES.forEachIndexed { i, page ->
                    NavigationBarItem(
                        pager.targetPage == i, { scope.launch { pager.animateScrollToPage(i) } },
                        icon = { Ico(page.icon, tint = LocalContentColor.current) }, label = { Text(stringResource(page.label)) },
                    )
                }
            }
        },
        // Über dem Plus: Wer „Rückgängig“ einen Augenblick zu spät tippt, soll keinen neuen Wecker anlegen.
        snackbarHost = { MessageHost(snackbar, Modifier.padding(bottom = 80.dp)) },
    ) { padding ->
        // Der Himmel reicht bis unter Androids Leiste oben, unten endet die Seite über unserer.
        val below = PaddingValues(bottom = padding.calculateBottomPadding())
        Box(Modifier.padding(below).consumeWindowInsets(below).fillMaxSize()) {
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { i ->
                // Die Nachbarseiten stehen fürs Wischen bereit, ruhen aber, bis etwas von ihnen zu sehen ist.
                val seen by remember(pager, i) { derivedStateOf { abs(pager.currentPage + pager.currentPageOffsetFraction - i) < 1f } }
                Resting(!seen) {
                    when (PAGES[i].tab) {
                        Tab.ALARMS -> AlarmsPage(graph, messages, onAlarm, onSettings)
                        Tab.TIMERS -> TimersPage(graph, messages, onTimer, onSettings)
                        Tab.STOPWATCH -> StopwatchPage(graph, onSettings)
                    }
                }
            }
            val moved by graph.settings.moved.collectAsState()
            moved?.let {
                val context = LocalContext.current
                MovedDialog(it) {
                    graph.settings.setMoved(null)
                    // Auf einem neuen Handy fehlen oft noch Erlaubnisse. Das gehört gleich gesagt, nicht erst beim nächsten Stellen.
                    if (it.alarms > 0) messages.warning = Obstacle.find(context, graph.scheduler)
                }
            }
            if (messages.warning.isNotEmpty()) {
                val context = LocalContext.current
                ObstacleDialog(messages.warning, { messages.warning = emptyList(); context.openSettings(it.settings(context)) }) { messages.warning = emptyList() }
            }
        }
    }
}

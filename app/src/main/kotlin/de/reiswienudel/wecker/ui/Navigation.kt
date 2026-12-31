// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import de.reiswienudel.optik.Optik
import de.reiswienudel.optik.PageMotion
import de.reiswienudel.wecker.Graph
import de.reiswienudel.wecker.Tab
import de.reiswienudel.wecker.Target

private const val HOME = "home"
private const val ALARM = "alarm/{id}"
private const val TIMER = "timer"
private const val SETTINGS = "settings"
private const val ABOUT = "about"
private const val CLOCK = "clock"
private const val REPORT = "report"
private const val OUR_APPS = "our_apps"
private const val LICENSES = "licenses"
private const val LICENSE = "license/{id}"

/** Alle Seiten der App. [requested] kommt aus einer Mitteilung. */
@Composable
fun WeckerNavigation(graph: Graph, requested: Target?, onHandled: () -> Unit) {
    val nav = rememberNavController()
    val messages = rememberMessages()
    // Ein zweiter Tipp während des Zurückgleitens soll nicht auch die Seite darunter schließen.
    val back: () -> Unit = { if (nav.previousBackStackEntry != null) nav.popBackStack() }
    val context = LocalContext.current
    LaunchedEffect(requested) {
        if (requested == null) return@LaunchedEffect
        nav.popBackStack(HOME, false)
        if (requested.warn) messages.warning = Obstacle.find(context, graph.scheduler)
        if (requested.new) nav.navigate(if (requested.tab == Tab.TIMERS) TIMER else "alarm/0")
    }
    Box(Modifier.fillMaxSize().background(Optik.colors.groupedBackground)) {
        NavHost(
            nav, HOME,
            enterTransition = { PageMotion.enter }, exitTransition = { PageMotion.exit },
            popEnterTransition = { PageMotion.popEnter }, popExitTransition = { PageMotion.popExit },
            predictivePopEnterTransition = { PageMotion.popEnter }, predictivePopExitTransition = { PageMotion.gestureExit },
        ) {
            composable(HOME) {
                HomeScreen(
                    graph, messages, requested?.tab, onHandled,
                    onAlarm = { nav.navigate("alarm/$it") }, onTimer = { nav.navigate(TIMER) }, onSettings = { nav.navigate(SETTINGS) },
                )
            }
            composable(ALARM, listOf(navArgument("id") { type = NavType.IntType })) { AlarmEditScreen(graph, it.arguments?.getInt("id") ?: 0, messages, back) }
            composable(TIMER) { TimerNewScreen(graph, back) }
            composable(SETTINGS) { SettingsScreen(graph, back, { nav.navigate(CLOCK) }, { nav.navigate(REPORT) }) { nav.navigate(ABOUT) } }
            composable(REPORT) { ReportScreen(back) }
            composable(CLOCK) { ClockTuneScreen(graph, back) }
            composable(ABOUT) { AboutScreen(back, { nav.navigate(LICENSES) }) { nav.navigate(OUR_APPS) } }
            composable(OUR_APPS) { OurAppsScreen(back) }
            composable(LICENSES) { LicensesScreen(back) { nav.navigate("license/$it") } }
            composable(LICENSE) { LicenseScreen(it.arguments?.getString("id").orEmpty(), back) }
        }
    }
}

// SPDX-License-Identifier: GPL-3.0-only
package de.reiswienudel.wecker.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.reiswienudel.optik.Group
import de.reiswienudel.optik.Note
import de.reiswienudel.optik.Optik
import de.reiswienudel.optik.Page
import de.reiswienudel.optik.RowItem
import de.reiswienudel.optik.TopBar
import de.reiswienudel.wecker.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import de.reiswienudel.optik.R as O

/** Alle Bestandteile der App. Ein Tipp öffnet den Lizenztext. */
@Composable
fun LicensesScreen(onBack: () -> Unit, onOpen: (String) -> Unit) = Page(stringResource(R.string.licenses), onBack) {
    Note(stringResource(R.string.licenses_intro))
    val rows = Components.map<Component, @Composable () -> Unit> { part -> { RowItem(part.name, "${stringResource(part.purpose)}\n${part.version}\n${part.license}") { onOpen(part.id) } } }
    Group(*rows.toTypedArray())
}

/** Ein Bestandteil mit Urhebern, Adresse und vollem Lizenztext. In Absätzen, denn die GPL am Stück wäre zu groß für einen einzigen Text. */
@Composable
fun LicenseScreen(id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val web = openWeb()
    val part = Components.firstOrNull { it.id == id } ?: return
    var text by remember(id) { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(id) { text = withContext(Dispatchers.IO) { unwrapped(context.assets.open("licenses/${part.file}").use { it.readBytes().decodeToString() }) } }
    Scaffold(topBar = { TopBar(part.name, onBack = onBack) }, containerColor = Optik.colors.groupedBackground) { edges ->
        Box(Modifier.padding(edges).fillMaxSize(), Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = ContentWidth).fillMaxWidth()) {
                item { Note("${part.copyright}\n${part.license}") }
                item { Group({ RowItem(stringResource(R.string.website), part.url, O.drawable.lucide_external_link) { web(part.url) } }) }
                items(text) { Note(it) }
            }
        }
    }
}

/** Lizenztexte sind auf rund 70 Zeichen umbrochen. Am Handy bräche jede Zeile sonst zweimal. Kurze Zeilen wie Überschriften bleiben für sich. */
internal fun unwrapped(text: String): List<String> = text.trim().split(Regex("\\n[ \\t]*\\n")).map { block ->
    buildString {
        for (line in block.lines()) {
            append(line.trim())
            append(if (line.length > 55) ' ' else '\n')
        }
    }.trim()
}.filter { it.isNotEmpty() }

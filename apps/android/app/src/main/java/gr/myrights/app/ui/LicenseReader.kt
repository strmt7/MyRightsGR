package gr.myrights.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Document(val label: String, val path: String, val group: String? = null)

@Composable
internal fun LicenseReader(greek: Boolean, close: () -> Unit) {
    val assets = LocalContext.current.assets
    val inventory = if (greek) "Βιβλιοθήκες της εφαρμογής" else tr("Libraries in this app")
    val documents = remember(assets, inventory) {
        val notices = assets.open("notices/index.tsv").bufferedReader().useLines { lines ->
            lines.map { line ->
                val (coordinate, file) = line.split('\t')
                val (group, library, version) = coordinate.split(':')
                Document("$library · $version", "notices/$file", group)
            }.toList()
        }
        listOf(Document(inventory, "open_source_licenses.txt")) + notices
    }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val current = documents.firstOrNull { it.label == selected }
    val list = rememberLazyListState()
    fun back() {
        if (current == null) close() else selected = null
    }
    PageDialog(current?.label ?: if (greek) "Άδειες λογισμικού" else tr("Software licenses"), greek, ::back) {
        if (current == null) {
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = pageInsets,
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Text(if (greek) "Τα κείμενα των αδειών παρατίθενται στην αρχική τους γλώσσα."
                        else tr("You can read each license in its original language."), style = fonts.bodyMedium)
                }
                items(documents, key = { it.label }) { document ->
                    Surface(onClick = { selected = document.label }, shape = MaterialTheme.shapes.large,
                        color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(document.label, style = fonts.titleMedium)
                                document.group?.let { Text(it, style = fonts.bodyMedium, color = colors.onSurfaceVariant) }
                            }
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = colors.primary)
                        }
                    }
                }
            }
        } else key(current.path) {
            // Read only the chosen file. Never put the publisher text in saved instance state.
            val inventoryView = current.group == null
            val content by produceState<List<LicenseBlock>?>(null) {
                value = withContext(Dispatchers.IO) {
                    assets.open(current.path).bufferedReader().useLines { lines ->
                        licenseBlocks(lines, inventoryView)
                    }
                }
            }
            val blocks = content
            if (blocks == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LazyColumn(Modifier.fillMaxSize().testTag("license-content"), contentPadding = pageInsets,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(blocks) { block ->
                    val entry = block.library
                    when {
                        entry != null -> LibraryRow(entry, greek)
                        block.heading -> Text(block.text, Modifier.fillMaxWidth().padding(top = 6.dp)
                            .semantics { heading() }, style = fonts.titleMedium, color = colors.primary)
                        else -> Text(block.text, Modifier.fillMaxWidth(), textAlign = TextAlign.Start,
                            style = fonts.bodyLarge.copy(lineBreak = LineBreak.Paragraph))
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(entry: LicenseComponent, greek: Boolean) {
    Surface(Modifier.fillMaxWidth(), color = colors.surface, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(entry.name, Modifier.semantics { heading() }, style = fonts.titleMedium)
            Text(entry.group, style = fonts.bodyMedium, color = colors.onSurfaceVariant)
            Text(if (greek) "Έκδοση " + entry.version else tr("Version {0}", entry.version), style = fonts.bodyMedium)
            Text(entry.license, style = fonts.labelLarge, color = colors.primary)
        }
    }
}

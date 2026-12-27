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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Document(val label: String, val path: String)

@Composable
internal fun LicenseReader(greek: Boolean, close: () -> Unit) {
    val assets = LocalContext.current.assets
    val inventory = if (greek) "Βιβλιοθήκες της εφαρμογής" else tr("Libraries in this app")
    val documents = remember(assets, inventory) {
        val notices = assets.open("notices/index.tsv").bufferedReader().useLines { lines ->
            lines.map { line ->
                val (coordinate, file) = line.split('\t')
                val (_, library, version) = coordinate.split(':')
                Document("$library · $version", "notices/$file")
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
                        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(document.label, Modifier.weight(1f), style = fonts.titleMedium)
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = colors.primary)
                        }
                    }
                }
            }
        } else key(current.path) {
            // Read only the chosen file. Never put the publisher text in saved instance state.
            val paragraphs by produceState<List<String>?>(null) {
                value = withContext(Dispatchers.IO) {
                    assets.open(current.path).bufferedReader().useLines { lines ->
                        val body = if (current.path == "open_source_licenses.txt") lines.drop(5) else lines
                        body.flatMap { line -> if (line.isEmpty()) listOf("") else line.chunked(1500) }.toList()
                    }
                }
            }
            val content = paragraphs
            if (content == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LazyColumn(Modifier.fillMaxSize(), contentPadding = pageInsets) {
                items(content) { Text(it, style = fonts.bodySmall) }
            }
        }
    }
}

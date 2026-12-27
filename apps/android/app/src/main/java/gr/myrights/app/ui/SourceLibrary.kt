package gr.myrights.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import gr.myrights.app.R
import gr.myrights.domain.CatalogPackage
import gr.myrights.domain.ProcedureRecord
import gr.myrights.retrieval.GreekTextNormalizer

private enum class LibraryView { Sources, Guides, TimeLimits }

/** A reading index, separate from the eligibility engine and handoff flow. */
@Composable
internal fun SourceLibrary(catalog: CatalogPackage, greek: Boolean) {
    var visible by remember { mutableStateOf(false) }
    val title = if (greek) "Πηγές" else tr("Sources")
    FilledTonalButton({ visible = true }, Modifier.testTag("source-library").heightIn(min = 48.dp)) {
        Icon(Icons.AutoMirrored.Outlined.MenuBook, null)
        Spacer(Modifier.width(8.dp))
        Text("$title · " + catalog.sources.size)
    }
    if (!visible) return
    val lang = LocalLanguage.current
    val related = remember(catalog) {
        catalog.procedures.flatMap { p -> p.sourceIds.map { it to p } }.groupBy({ it.first }, { it.second })
    }
    val index = remember(catalog, lang) {
        catalog.sources.associateWith { s ->
            val titles = related[s.id].orEmpty().joinToString(" ") { p ->
                listOf(p.titleEl, p.titleEn, tr(p.titleEn)).joinToString(" ")
            }
            GreekTextNormalizer.normalize(listOfNotNull(s.titleEl, s.titleEn, tr(s.titleEn), s.legalReference,
                s.legalReferenceEn, s.legalReferenceEn?.let { tr(it) }, titles, s.id).joinToString(" "))
        }
    }
    var view by remember { mutableStateOf(LibraryView.Sources) }
    val guideIndex = remember(catalog, lang) {
        catalog.procedures.associateWith { p ->
            val names = p.sourceIds.mapNotNull { catalog.sourceById(it) }
                .joinToString(" ") { it.titleEl + " " + it.titleEn + " " + tr(it.titleEn) }
            val rule = p.deadlineRule
            GreekTextNormalizer.normalize(listOfNotNull(
                p.titleEl, p.titleEn, tr(p.titleEn), p.summaryEl, p.summaryEn, tr(p.summaryEn),
                p.nextStepEl, p.nextStepEn?.let { tr(it) }, rule?.noteEl, rule?.noteEn?.let { tr(it) },
                p.keywords.joinToString(" "), names, p.id
            ).joinToString(" "))
        }
    }
    var query by remember { mutableStateOf("") }
    val results = remember(query, index) {
        val words = GreekTextNormalizer.normalize(query).split(' ')
        index.filterValues { GreekTextNormalizer.matchesDirectory(it, words) }.keys.toList()
    }
    val guides = remember(query, guideIndex, view) {
        val words = GreekTextNormalizer.normalize(query).split(' ')
        guideIndex.filter { (p, text) ->
            (view != LibraryView.TimeLimits || p.deadlineRule != null) &&
                GreekTextNormalizer.matchesDirectory(text, words)
        }.keys.toList()
    }
    PageDialog(title, greek, { visible = false }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pageInsets, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                OutlinedTextField(query, { query = it.take(160) }, Modifier.fillMaxWidth(), singleLine = true,
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    label = { Text(if (greek) "Θέμα, νόμος ή πηγή" else tr("Search by topic, law or source")) })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LibraryView.entries.forEach { option ->
                        val label = when (option) {
                            LibraryView.Sources -> if (greek) "Όλες οι πηγές" else tr("All sources")
                            LibraryView.Guides -> if (greek) "Οδηγοί" else tr("Guides")
                            LibraryView.TimeLimits -> if (greek) "Προθεσμίες" else tr("Time limits")
                        }
                        FilterChip(selected = view == option, onClick = { view = option },
                            label = { Text(label) }, modifier = Modifier.testTag("library-" + option.name))
                    }
                }
                Text(stringResource(R.string.unreviewed), Modifier.padding(top = 12.dp), style = fonts.bodySmall)
                if (lang !in listOf("el", "en")) Text(stringResource(R.string.partial), style = fonts.bodySmall)
            }
            if (view != LibraryView.Sources) {
                if (guides.isEmpty()) item { Text(if (greek) "Δεν βρέθηκε οδηγός" else tr("No matches")) }
                items(guides, key = { it.id }) { p -> Panel { GuideExcerpt(p, catalog, greek) } }
                return@LazyColumn
            }
            if (results.isEmpty()) item { Text(if (greek) "Δεν βρέθηκε πηγή" else tr("No matches")) }
            items(results, key = { it.id }) { source ->
                Panel {
                    Text(if (greek) source.titleEl else tr(source.titleEn), style = fonts.titleMedium)
                    Text(if (greek) source.legalReference else source.legalReferenceEn?.let { tr(it) } ?: source.legalReference,
                        style = fonts.bodyMedium)
                    Text((if (greek) "Τελευταία πρόσβαση στις " else tr("Accessed on ")) +
                        displayDate(source.retrievedAt, greek), style = fonts.bodySmall)
                    ReferenceLink(source.id, catalog, greek)
                    val guides = related[source.id].orEmpty()
                    if (guides.isNotEmpty()) {
                        Text(if (greek) "Σχετικοί οδηγοί" else tr("Related guides"), style = fonts.titleSmall)
                        guides.forEach { GuideExcerpt(it, catalog, greek) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideExcerpt(p: ProcedureRecord, catalog: CatalogPackage, greek: Boolean) {
    var expanded by remember(p.id) { mutableStateOf(false) }
    val state = if (expanded) (if (greek) "Οι λεπτομέρειες εμφανίζονται" else tr("Expanded"))
        else (if (greek) "Οι λεπτομέρειες είναι κρυμμένες" else tr("Collapsed"))
    TextButton({ expanded = !expanded }, Modifier.semantics { stateDescription = state }.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(if (greek) p.titleEl else tr(p.titleEn), Modifier.weight(1f))
        Text(if (expanded) "−" else "+")
    }
    AnimatedVisibility(expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (greek) p.summaryEl else tr(p.summaryEn))
            val warnings = if (greek) p.warningsEl + p.exclusionsEl else (p.warningsEn + p.exclusionsEn).map { tr(it) }
            warnings.distinct().forEach { Notice(it) }
            val evidence = if (greek) p.evidenceChecklistEl else p.evidenceChecklistEn.map { tr(it) }
            if (evidence.isNotEmpty()) {
                Text(if (greek) "Τι θα σας χρειαστεί" else tr("What to gather"), style = fonts.titleSmall)
                evidence.forEach { Text("• $it", style = fonts.bodyMedium) }
            }
            GuideAdvice(p, catalog, greek)
            References(p, catalog, greek)
        }
    }
}

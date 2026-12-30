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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import gr.myrights.app.R
import gr.myrights.domain.CatalogPackage
import gr.myrights.domain.ProcedureRecord
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.animation.*
import androidx.compose.animation.core.tween

private enum class LibraryView { Sources, Guides, TimeLimits, Gazette }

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
    val index = remember(catalog, lang) { LibraryIndex(catalog) }
    var view by remember { mutableStateOf(LibraryView.Sources) }
    val field = remember { TextFieldState() }
    val state = rememberGazette()
    val gazette = (state as? GazetteState.Ready)?.index
    val laws = remember(gazette, field.text) { gazette?.search(field.text.toString()).orEmpty() }
    val query = remember(field.text) { LibraryQuery(field.text.toString()) }
    val results = remember(query, index) {
        index.sources.filterValues { it.matches(query) }.keys.toList()
    }
    val guides = remember(query, index) {
        index.guides.filterValues { it.matches(query) }.keys.toList()
    }
    val timed = remember(guides) { guides.filter { it.deadlineRule != null } }
    val options = buildMap {
        fun add(option: LibraryView, label: String, count: Int) = put(option, "$label · $count")
        add(LibraryView.Sources, title, results.size)
        add(LibraryView.Guides, if (greek) "Οδηγοί" else tr("Guides"), guides.size)
        add(LibraryView.TimeLimits, if (greek) "Προθεσμίες" else tr("Time limits"), timed.size)
        if (gazette != null) add(LibraryView.Gazette, if (greek) "Νόμοι" else tr("Laws"), laws.size)
    }
    PageDialog(title, greek, { visible = false }) {
        val focus = LocalFocusManager.current
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        LazyColumn(Modifier.fillMaxSize().testTag("library-list"), state = list, contentPadding = pageInsets, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                OutlinedTextField(state = field, modifier = Modifier.fillMaxWidth().testTag("library-search"),
                    labelPosition = TextFieldLabelPosition.Above(),
                    inputTransformation = InputTransformation.maxLengthReject(160),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, showKeyboardOnFocus = false),
                    shape = MaterialTheme.shapes.medium,
                    onKeyboardAction = {
                        focus.clearFocus()
                        if (field.text.isNotBlank()) list.requestScrollToItem(1)
                    },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = if (field.text.isEmpty()) null else {
                        { IconButton({ field.clearText() }) {
                            Icon(Icons.Outlined.Close, if (greek) "Εκκαθάριση αναζήτησης" else tr("Clear"))
                        } }
                    },
                    label = {
                        if (view == LibraryView.Gazette) Text(if (greek) "Αριθμός νόμου, έτος ή ημερομηνία δημοσίευσης"
                            else tr("Law number, year or publication date"))
                        else Text(if (greek) "Αναζήτηση θέματος, νόμου ή πηγής" else tr("Search by topic, law or source"))
                    })
                val compact = needsTextSpace
                var choose by remember { mutableStateOf(false) }
                if (compact) {
                    TextButton({ choose = !choose }, Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("library-choose").semantics {
                            stateDescription = if (choose) (if (greek) "Αναπτυγμένο" else tr("Expanded"))
                                else (if (greek) "Συμπτυγμένο" else tr("Collapsed"))
                        }) {
                        Text(options.getValue(view), Modifier.weight(1f), style = fonts.labelLarge)
                        DisclosureArrow(choose)
                    }
                }
                if (!compact || choose) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        options.forEach { (option, label) ->
                            FilterChip(selected = view == option, onClick = {
                                focus.clearFocus()
                                view = option
                                choose = false
                            }, label = { Text(label, Modifier.padding(vertical = 4.dp)) },
                                modifier = Modifier.testTag("library-" + option.name))
                        }
                    }
                }
                GazetteStatus(state, greek)
                if (view == LibraryView.Gazette && gazette != null) {
                    if (laws.size > 1) GazetteScope(gazette, greek)
                } else {
                    if (catalog.status == gr.myrights.domain.CatalogStatus.draft)
                        Text(stringResource(R.string.unreviewed), Modifier.padding(top = 12.dp), style = fonts.bodySmall)
                    if (lang !in listOf("el", "en")) Text(stringResource(R.string.partial), style = fonts.bodySmall)
                }
            }
            if (view == LibraryView.Gazette) {
                if (laws.isEmpty()) item {
                    Text(if (greek) "Δεν βρέθηκε νόμος στο ευρετήριο." else tr("No matching law in this index."))
                }
                items(laws, key = { "law-" + it.number }) {
                    Panel { GazetteEntry(it, greek, showDetails = laws.size == 1) }
                }
                if (gazette != null && laws.size <= 1) item { GazetteScope(gazette, greek) }
                return@LazyColumn
            }
            if (view != LibraryView.Sources) {
                val visibleGuides = if (view == LibraryView.TimeLimits) timed else guides
                if (visibleGuides.isEmpty()) item { Text(if (greek) "Δεν βρέθηκε οδηγός" else tr("No matches")) }
                items(visibleGuides, key = { it.id }) { p -> Panel { GuideExcerpt(p, catalog, greek) } }
                return@LazyColumn
            }
            if (results.isEmpty()) item { Text(if (greek) "Δεν βρέθηκε πηγή" else tr("No matches")) }
            items(results, key = { it.id }) { source ->
                Panel {
                    Publication(source, index.related[source.id].orEmpty(), catalog, greek)
                }
            }
        }
    }
}

@Composable
internal fun Publication(
    source: gr.myrights.domain.SourceRecord, guides: List<ProcedureRecord>, catalog: CatalogPackage, greek: Boolean
) {
    Text(if (greek) source.titleEl else tr(source.titleEn), style = fonts.titleMedium)
    Text(if (greek) source.legalReference else source.legalReferenceEn?.let { tr(it) } ?: source.legalReference,
        style = fonts.bodyMedium)
    source.decisionDate?.let { day ->
        Text((if (greek) "Ημερομηνία απόφασης" else tr("Judgment date")) + " · " + displayDate(day, greek),
            style = fonts.bodySmall)
    }
    source.celex?.let { code -> Text("CELEX $code", style = fonts.bodySmall) }
    Text((if (greek) "Τελευταία πρόσβαση στις " else tr("Accessed on ")) +
        displayDate(source.retrievedAt, greek), style = fonts.bodySmall)
    ArticleList(source, greek, catalog)
    ReferenceLink(source.id, catalog, greek)
    RelatedGuides(guides, catalog, greek)
}

@Composable
internal fun RelatedGuides(guides: List<ProcedureRecord>, catalog: CatalogPackage, greek: Boolean) {
    if (guides.isNotEmpty()) {
        val title = if (guides.size == 1) {
            if (greek) "Σχετικός οδηγός" else tr("Related guide")
        } else if (greek) "Σχετικοί οδηγοί" else tr("Related guides")
        Text(title, style = fonts.titleSmall)
        guides.forEach { GuideExcerpt(it, catalog, greek) }
    }
}

@Composable
private fun GuideExcerpt(p: ProcedureRecord, catalog: CatalogPackage, greek: Boolean) {
    var expanded by remember(p.id) { mutableStateOf(false) }
    val state = if (expanded) (if (greek) "Αναπτυγμένο" else tr("Expanded"))
        else (if (greek) "Συμπτυγμένο" else tr("Collapsed"))
    TextButton({ expanded = !expanded }, Modifier.semantics { stateDescription = state }.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(if (greek) p.titleEl else tr(p.titleEn), Modifier.weight(1f), style = fonts.titleMedium)
        DisclosureArrow(expanded)
    }
    Disclosure(expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (greek) p.summaryEl else tr(p.summaryEn))
            val warnings = if (greek) p.warningsEl + p.exclusionsEl else (p.warningsEn + p.exclusionsEn).map { tr(it) }
            warnings.distinct().forEach { Notice(it) }
            val evidence = if (greek) p.evidenceChecklistEl else p.evidenceChecklistEn.map { tr(it) }
            if (evidence.isNotEmpty()) {
                Text(if (greek) "Έγγραφα και αποδεικτικά στοιχεία" else tr("What to gather"), style = fonts.titleSmall)
                evidence.forEach { Text("• $it", style = fonts.bodyMedium) }
            }
            val walk = currentWalkthrough(p, catalog)
            GuideAdvice(p, catalog, greek, walk)
            References(p, catalog, greek, walk)
        }
    }
}

// Read-only access is deliberately separate from a positive routing decision.
// No case, confirmed facts, calculated date or recipient can be created from this list.
@Composable
internal fun BrowseCategory(
    sector: Sector, catalog: CatalogPackage, engine: gr.myrights.rules.RightsGraphEngine, greek: Boolean
) {
    val guides = remember(catalog, sector, engine) { topicGuides(sector.key, catalog, engine) }
    if (guides.isEmpty()) return
    var show by remember(sector, catalog) { mutableStateOf(false) }
    FilledTonalButton({ show = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("category-guides"),
        shape = MaterialTheme.shapes.medium) {
        Icon(Icons.AutoMirrored.Outlined.MenuBook, null, Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(if (greek) "Δείτε τους οδηγούς" else tr("Category guides"), Modifier.weight(1f))
        Text(guides.size.toString())
    }
    if (!show) return
    PageDialog(sector.localized(), greek, { show = false }) {
        LazyColumn(Modifier.fillMaxSize().testTag("category-guide-list"), contentPadding = pageInsets, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(if (greek) "Ανοίξτε έναν οδηγό για να δείτε σε ποιες περιπτώσεις ισχύει η διαδικασία, τι θα χρειαστείτε και πού να απευθυνθείτε."
                    else tr("These guides cover different situations. Check the conditions before deciding how to proceed."))
                Spacer(Modifier.height(8.dp))
                if (catalog.status == gr.myrights.domain.CatalogStatus.draft) Text(stringResource(R.string.unreviewed), style = fonts.bodySmall, color = colors.onSurfaceVariant)
                if (LocalLanguage.current !in listOf("el", "en")) Text(stringResource(R.string.partial), style = fonts.bodySmall)
            }
            items(guides, key = { it.id }) { p ->
                Panel(Modifier.testTag("read-" + p.id)) { GuideExcerpt(p, catalog, greek) }
            }
        }
    }
}

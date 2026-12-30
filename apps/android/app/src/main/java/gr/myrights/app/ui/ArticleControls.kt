package gr.myrights.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.heading
import gr.myrights.app.MyRightsApplication
import gr.myrights.domain.CatalogPackage
import gr.myrights.domain.ProvisionNote
import gr.myrights.domain.SourceRecord

internal fun articleLabel(article: String, greek: Boolean) =
    (if (greek) "Άρθρο" else tr("Article")) + " " + article

internal fun CitationResult.reply(greek: Boolean): String = when (val target = focus) {
    is ArticleFocus.Found -> (if (greek) "Το άρθρο με λίγα λόγια" else tr("Article summary"))
    is ArticleFocus.NeedDocument -> articleLabel(target.article, greek) + "\n" +
        if (greek) "Ποιο κείμενο εννοείτε; Γράψτε τον αριθμό και το έτος του, για παράδειγμα «Ν. 4967/2022»."
        else tr("Which document do you mean? Enter its number and year, for example “Law 4967/2022”.")
    is ArticleFocus.NeedEdition -> articleLabel(target.article, greek) + "\n" +
        if (greek) "Ποια έκδοση θέλετε να διαβάσετε;"
        else tr("Which version would you like to read?")
    is ArticleFocus.NotCovered -> if (target.introducedBy != null) {
        articleLabel(target.article.displayEuNumber(greek), greek) + "\n" +
            if (greek) "Το άρθρο αυτό προστέθηκε αργότερα. Θα το βρείτε στο ενοποιημένο κείμενο."
            else tr("This article was added later. You can read it in the consolidated text.")
    } else articleLabel(target.article, greek) + "\n" +
        if (greek) "Δεν έχω σύνοψη γι’ αυτό το άρθρο. Ελέγξτε τον αριθμό του και την έκδοση του κειμένου."
        else tr("I don’t have a summary for this article. Check the article number and the version of the document.")
    ArticleFocus.Separate ->
        if (greek) "Γράψτε ένα άρθρο κάθε φορά μαζί με τον αριθμό και το έτος του κειμένου, για παράδειγμα «άρθρο 45 του Ν. 4967/2022»."
        else tr("Please ask about one article at a time and include the document number and year, for example “Article 45 of Law 4967/2022”.")
    null -> if (greek) "Πηγές" else tr("Sources")
}

@Composable
private fun ArticleReading(
    source: SourceRecord, note: ProvisionNote, greek: Boolean, catalog: CatalogPackage, inChat: Boolean = false
) {
    val context = LocalContext.current
    val repository = (context.applicationContext as MyRightsApplication).catalogRepository
    val link = remember(source, note, repository) { repository.provisionLink(source, note) }
    val label = articleLabel(note.displayNumber(source, greek), greek)
    val title = if (greek) source.titleEl else tr(source.titleEn)
    val name = title.substringBefore(" · ").substringBefore(" — ")
    val version = when {
        source.celex?.startsWith('0') == true -> title.substringAfter(" · ", "")
        source.celex != null && catalog.sources.any {
            it.celex?.startsWith('0') == true && it.celex?.drop(1)?.take(9) == source.celex?.drop(1)
        } -> if (greek) "Αρχικό κείμενο" else tr("Original publication")
        else -> ""
    }
    val caption = if (inChat) "$name · $label" else label
    Text(caption, Modifier.semantics { heading() }, style = fonts.titleMedium, color = colors.primary)
    if (inChat && version.isNotBlank()) Text(version, style = fonts.labelMedium, color = colors.onSurfaceVariant)
    Text(if (greek) note.textEl else tr(note.textEn), style = fonts.bodyMedium)
    if (link != null) {
        val page = if (source.celex?.startsWith('0') == true) {
            if (greek) "Ενοποιημένο κείμενο · Σελίδα " + note.page else tr("Consolidated text · Page {0}", note.page)
        } else if (greek) "Πρωτότυπο · Σελίδα " + note.page else tr("Original text · Page {0}", note.page)
        ReadingButton(link, source.id + "-" + note.article, greek, page, "article")
    } else {
        Text(if (greek) "Ο σύνδεσμος δεν είναι διαθέσιμος ακόμη." else tr("This link isn’t available yet."),
            style = fonts.bodySmall)
    }
    for (id in note.readWith) {
        val other = catalog.sourceById(id) ?: continue
        ReferenceLink(id, catalog, greek, if (greek) other.titleEl else tr(other.titleEn),
            "related-" + source.id + "-" + note.article)
    }
}

@Composable
internal fun ArticleList(source: SourceRecord, greek: Boolean, catalog: CatalogPackage) {
    if (source.provisions.isEmpty()) return
    var expanded by remember(source) { mutableStateOf(false) }
    val state = if (expanded) (if (greek) "Αναπτυγμένο" else tr("Expanded"))
        else (if (greek) "Συμπτυγμένο" else tr("Collapsed"))
    TextButton({ expanded = !expanded }, Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .testTag("articles-" + source.id).semantics { stateDescription = state }) {
        Text(if (greek) "Σύνοψη των άρθρων" else tr("Article summaries"), Modifier.weight(1f))
        DisclosureArrow(expanded)
    }
    Disclosure(expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (note in source.provisions) {
                HorizontalDivider()
                ArticleReading(source, note, greek, catalog)
            }
        }
    }
}

@Composable
private fun EditionChoices(result: CitationResult, catalog: CatalogPackage, greek: Boolean, choose: ((String) -> Unit)?) {
    val editions = result.editionIds.mapNotNull(catalog::sourceById).distinctBy { it.celex }
    val choosing = result.focus is ArticleFocus.NeedEdition
    if (!choosing && choose == null) return
    for (edition in editions) {
        val code = edition.celex ?: continue
        if (!choosing && edition.id in result.ids) continue
        val title = if (greek) edition.titleEl else tr(edition.titleEn)
        val label = if (code.startsWith('0')) title.substringAfter(" · ") else {
            if (greek) "Αρχικό κείμενο" else tr("Original publication")
        }
        // Previous turns stay readable without changing a later exchange.
        if (choose == null) {
            Text(label, style = fonts.labelLarge)
        } else {
            val modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("edition-" + edition.id)
            if (choosing) {
                FilledTonalButton({ choose(code) }, modifier, shape = MaterialTheme.shapes.medium) {
                    Text(label, Modifier.weight(1f), style = fonts.titleSmall)
                }
            } else {
                TextButton({ choose(code) }, modifier) {
                    Text(if (greek) "Αλλαγή έκδοσης · $label" else tr("Switch to · {0}", label),
                        Modifier.weight(1f), style = fonts.labelLarge)
                }
            }
        }
    }
}

@Composable
internal fun CitationDetails(
    result: CitationResult, catalog: CatalogPackage, greek: Boolean, chooseEdition: ((String) -> Unit)?
) {
    when (val requested = result.focus) {
        is ArticleFocus.Found -> {
            val source = catalog.sourceById(requested.sourceId) ?: return
            val note = source.articleNote(requested.article) ?: return
            ArticleReading(source, note, greek, catalog, inChat = true)
            Text((if (greek) "Τελευταία πρόσβαση στις " else tr("Accessed on ")) +
                displayDate(source.retrievedAt, greek), style = fonts.bodySmall, color = colors.onSurfaceVariant)
            EditionChoices(result, catalog, greek, chooseEdition)
            val guides = remember(catalog, note) { note.guideIds.mapNotNull(catalog::procedureById) }
            RelatedGuides(guides, catalog, greek)
        }
        is ArticleFocus.NotCovered -> {
            val amendment = requested.introducedBy?.let(catalog::sourceById)
            if (amendment != null) {
                val title = if (greek) amendment.titleEl else tr(amendment.titleEn)
                ReferenceLink(amendment.id, catalog, greek, title, "amendment")
                EditionChoices(result, catalog, greek, chooseEdition)
                return
            }
            val candidates = result.ids.mapNotNull(catalog::sourceById)
            val source = candidates.firstOrNull { it.reuseStatus == "public_domain_statute_reference" }
                ?: candidates.firstOrNull() ?: return
            val context = LocalContext.current
            val repository = (context.applicationContext as MyRightsApplication).catalogRepository
            val link = remember(source, repository) { repository.readingLink(source) }
            if (link != null) {
                val full = if (greek) "Πλήρες κείμενο" else tr("Full text")
                val title = if (greek) source.titleEl else tr(source.titleEn)
                ReadingButton(java.net.URI(link.toASCIIString().substringBefore('#')), source.id, greek,
                    full + " · " + if (result.editionIds.isEmpty()) title.substringBefore(" · ") else title, "document")
            } else {
                Text(if (greek) "Ο σύνδεσμος δεν είναι διαθέσιμος ακόμη." else tr("This link isn’t available yet."),
                    style = fonts.bodySmall)
            }
            EditionChoices(result, catalog, greek, chooseEdition)
        }
        is ArticleFocus.NeedEdition -> EditionChoices(result, catalog, greek, chooseEdition)
        is ArticleFocus.NeedDocument -> Unit
        ArticleFocus.Separate -> GazetteCitations(result.copy(laws = emptyList()), greek)
        null -> {
            GazetteCitations(result, greek)
            result.ids.forEach { id ->
                catalog.sourceById(id)?.let { source ->
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    val guides = remember(catalog, id) { catalog.procedures.filter { id in it.sourceIds } }
                    Publication(source, guides, catalog, greek)
                }
            }
        }
    }
}

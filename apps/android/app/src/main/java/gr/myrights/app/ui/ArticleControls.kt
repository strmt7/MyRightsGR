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

private fun articleLabel(article: String, greek: Boolean) =
    (if (greek) "Άρθρο" else tr("Article")) + " " + article

internal fun CitationResult.reply(greek: Boolean): String = when (val target = focus) {
    is ArticleFocus.Found -> (if (greek) "Το άρθρο με λίγα λόγια" else tr("Article summary"))
    is ArticleFocus.NeedDocument -> articleLabel(target.article, greek) + "\n" +
        if (greek) "Ποιο κείμενο εννοείτε; Γράψτε τον αριθμό και το έτος του, για παράδειγμα «Ν. 4967/2022»."
        else tr("Which document do you mean? Enter its number and year, for example “Law 4967/2022”.")
    is ArticleFocus.NeedEdition -> articleLabel(target.article, greek) + "\n" +
        if (greek) "Υπάρχουν διαφορετικές εκδόσεις. Επιλέξτε το κείμενο που θέλετε να διαβάσετε ή γράψτε τον κωδικό CELEX της έκδοσης."
        else tr("There are several versions. Choose a text to read or enter its CELEX code.")
    is ArticleFocus.NotCovered -> articleLabel(target.article, greek) + "\n" +
        if (greek) "Δεν έχω σύνοψη γι’ αυτό το άρθρο. Στο πλήρες κείμενο μπορείτε να το αναζητήσετε με τον αριθμό του."
        else tr("I don’t have a summary for this article. You can search the full text by article number.")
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
    val label = articleLabel(note.article, greek)
    val title = if (greek) source.titleEl else tr(source.titleEn)
    val caption = if (inChat) title.substringBefore(" · ").substringBefore(" — ") + " · " + label else label
    Text(caption, Modifier.semantics { heading() }, style = fonts.titleMedium, color = colors.primary)
    Text(if (greek) note.textEl else tr(note.textEn), style = fonts.bodyMedium)
    if (link != null) {
        val page = if (greek) "Πρωτότυπο · Σελίδα " + note.page else tr("Original text · Page {0}", note.page)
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
internal fun CitationDetails(result: CitationResult, catalog: CatalogPackage, greek: Boolean) {
    when (val requested = result.focus) {
        is ArticleFocus.Found -> {
            val source = catalog.sourceById(requested.sourceId) ?: return
            val note = source.articleNote(requested.article) ?: return
            ArticleReading(source, note, greek, catalog, inChat = true)
            Text((if (greek) "Τελευταία πρόσβαση στις " else tr("Accessed on ")) +
                displayDate(source.retrievedAt, greek), style = fonts.bodySmall, color = colors.onSurfaceVariant)
            val guides = remember(catalog, source.id) { catalog.procedures.filter { source.id in it.sourceIds } }
            RelatedGuides(guides, catalog, greek)
        }
        is ArticleFocus.NotCovered -> {
            val source = result.ids.firstOrNull()?.let { catalog.sourceById(it) } ?: return
            val context = LocalContext.current
            val repository = (context.applicationContext as MyRightsApplication).catalogRepository
            val link = remember(source, repository) { repository.readingLink(source) }
            if (link != null) {
                val full = if (greek) "Πλήρες κείμενο" else tr("Full text")
                val title = if (greek) source.titleEl else tr(source.titleEn)
                ReadingButton(java.net.URI(link.toASCIIString().substringBefore('#')), source.id, greek,
                    full + " · " + title.substringBefore(" · "), "document")
            } else {
                Text(if (greek) "Ο σύνδεσμος δεν είναι διαθέσιμος ακόμη." else tr("This link isn’t available yet."),
                    style = fonts.bodySmall)
            }
        }
        is ArticleFocus.NeedEdition -> {
            // Do not open the first version or jump to its default article.
            val candidates = result.ids.mapNotNull { catalog.sourceById(it) }.groupBy { it.celex }
            val repository = (LocalContext.current.applicationContext as MyRightsApplication).catalogRepository
            for ((code, group) in candidates) {
                val source = group.firstOrNull { it.articleNote(requested.article) != null } ?: group.first()
                val passage = source.articleNote(requested.article)
                val page = passage?.let { repository.provisionLink(source, it) }
                val url = page ?: repository.readingLink(source)?.let {
                    java.net.URI(it.toASCIIString().substringBefore('#'))
                } ?: continue
                val label = when {
                    code == null -> continue
                    code.startsWith('0') -> if (greek) source.titleEl else tr(source.titleEn)
                    greek -> "Αρχικό κείμενο"
                    else -> tr("Original publication")
                }
                ReadingButton(url, source.id, greek, label + "\nCELEX " + code, "edition")
            }
        }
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

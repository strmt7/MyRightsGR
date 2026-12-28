package gr.myrights.app.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import gr.myrights.app.MyRightsApplication
import gr.myrights.domain.CatalogPackage
import gr.myrights.rules.ReviewPolicy
import androidx.compose.ui.res.stringResource
import gr.myrights.app.R
import gr.myrights.domain.ProcedureRecord

internal fun readingAdvice(p: ProcedureRecord, catalog: CatalogPackage, greek: Boolean, timing: Boolean): String? {
    if (!ReviewPolicy.currentGuidance(catalog, p)) return null
    if (!timing) return if (greek) p.nextStepEl else p.nextStepEn?.let { tr(it) }
    val rule = p.deadlineRule ?: return null
    if (rule.sourceIds.isEmpty() || !p.sourceIds.containsAll(rule.sourceIds)) return null
    return if (greek) rule.noteEl else tr(rule.noteEn)
}

@Composable
internal fun GuideAdvice(p: ProcedureRecord, catalog: CatalogPackage, greek: Boolean) {
    if (!ReviewPolicy.currentGuidance(catalog, p)) {
        Notice(if (greek) "Οι πληροφορίες χρειάζονται επανέλεγχο. Συμβουλευτείτε την επίσημη πηγή πριν προχωρήσετε."
            else tr("This guidance is due for review. Check the official source before acting."))
        return
    }
    readingAdvice(p, catalog, greek, timing = false)?.let {
        Text(if (greek) "Επόμενο βήμα" else tr("What to do next"), style = fonts.titleSmall, color = colors.primary)
        Text(it, style = fonts.bodyMedium)
    }
    readingAdvice(p, catalog, greek, timing = true)?.let {
        Surface(color = colors.surfaceContainer, shape = MaterialTheme.shapes.medium) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (greek) "Προθεσμίες και προϋποθέσεις" else tr("Which time limit to check"),
                    style = fonts.titleSmall, color = colors.primary)
                Text(it, style = fonts.bodyMedium)
                Text(if (greek) "Ρωτήστε την αρμόδια υπηρεσία ποια προθεσμία ισχύει στη δική σας περίπτωση."
                    else tr("These are general rules. Confirm the deadline for your case with the relevant office."),
                    style = fonts.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun References(procedure: ProcedureRecord, catalog: CatalogPackage, greek: Boolean) {
    Text(if (greek) "Πηγές" else tr("Sources"), style = fonts.titleSmall)
    var showIds by remember(procedure.id) { mutableStateOf(false) }
    for (id in procedure.sourceIds) catalog.sourceById(id)?.let { source ->
        HorizontalDivider()
        Text(if (greek) source.titleEl else tr(source.titleEn), style = fonts.titleSmall)
        val description = if (greek) source.legalReference else source.legalReferenceEn?.let { tr(it) } ?: source.legalReference
        Text(description, style = fonts.bodySmall, color = colors.onSurfaceVariant)
        Text((if (greek) "Τελευταία πρόσβαση στις " else tr("Accessed on ")) + displayDate(source.retrievedAt, greek),
            style = fonts.labelSmall, color = colors.onSurfaceVariant)
        ReferenceLink(id, catalog, greek)
    }
    TextButton(onClick = { showIds = !showIds }) {
        Text(if (showIds) (if (greek) "Απόκρυψη κωδικών" else tr("Hide reference IDs"))
            else if (greek) "Κωδικοί διαδικασίας και πηγών" else tr("Procedure and source IDs"))
    }
    if (showIds) {
        Text(procedure.id + " · v" + catalog.catalogVersion, style = fonts.labelSmall)
        procedure.sourceIds.forEach { Text(it, style = fonts.labelSmall, color = colors.onSurfaceVariant) }
    }
}

@Composable
internal fun ReferenceLink(id: String, catalog: CatalogPackage, greek: Boolean, label: String? = null) {
    val context = LocalContext.current
    val repository = (context.applicationContext as MyRightsApplication).catalogRepository
    catalog.sourceById(id)?.let { source ->
        val url = remember(repository, source) { repository.readingLink(source) }
        if (url != null) {
            ReadingButton(url, id, greek, label)
        } else {
            Text(if (greek) "Ο σύνδεσμος δεν είναι διαθέσιμος ακόμη."
                else tr("This link isn’t available yet."), style = fonts.bodySmall)
        }
    }
}

@Composable
internal fun ReadingLinks(p: ProcedureRecord, catalog: CatalogPackage, greek: Boolean) {
    val links = listOfNotNull(p.readingSourceId?.takeIf { it in p.sourceIds }) +
        p.sourceIds.filter { catalog.sourceById(it)?.reuseStatus == "public_domain_statute_reference" }
    if (links.isNotEmpty()) Text(if (greek) "Επίσημες πηγές και νομοθεσία" else tr("Official sources and legislation"),
        style = fonts.titleSmall, color = colors.primary)
    Text(if (greek) "Ελέγξτε τι ίσχυε την ημέρα του περιστατικού. Το αρχικό κείμενο ενός νόμου δεν περιλαμβάνει τις μεταγενέστερες τροποποιήσεις του."
        else tr("Check the version in force when the event occurred. Original texts do not include later amendments."),
        style = fonts.bodySmall, color = colors.onSurfaceVariant)
    for (id in links.distinct()) {
        val source = catalog.sourceById(id) ?: continue
        ReferenceLink(id, catalog, greek, if (greek) source.titleEl else tr(source.titleEn))
    }
}

@Composable
internal fun GazetteLink(law: GazetteLaw, greek: Boolean) {
    ReadingButton(java.net.URI(law.link), "gazette-" + law.number, greek,
        if (greek) "Άνοιγμα ΦΕΚ" else tr("Open the Government Gazette"))
}

@Composable
private fun ReadingButton(url: java.net.URI, id: String, greek: Boolean, label: String?) {
    val context = LocalContext.current
    FilledTonalButton(onClick = {
        // A fixed reference link only. No case, query, attachment or recipient.
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toASCIIString().toUri())) }
            .onFailure {
                Toast.makeText(context, if (greek) "Δεν άνοιξε η σελίδα της πηγής." else tr("Couldn’t open this page."),
                    Toast.LENGTH_SHORT).show()
            }
    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("source-" + id)) {
        Column(Modifier.weight(1f)) {
            if (label != null) Text(label, style = fonts.labelLarge)
            Text(url.host, style = if (label == null) fonts.labelLarge else fonts.bodySmall)
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Outlined.OpenInNew,
            if (greek) "Άνοιγμα πηγής στο πρόγραμμα περιήγησης" else tr("Open source in browser"), Modifier.size(18.dp))
    }
}

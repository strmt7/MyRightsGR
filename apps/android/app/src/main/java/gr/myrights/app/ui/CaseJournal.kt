package gr.myrights.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import gr.myrights.domain.*
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

// Translate the app's own events when the language changes. Never rewrite a
// person's title, their evidence filename, or the reference they entered.
internal fun TimelineEntry.displayEntry(greek: Boolean): Pair<String, String> = when (provenance) {
    "case_created" -> (if (greek) "Αποθηκεύσατε την υπόθεση" else tr("Case saved")) to ""
    "redacted_copy" -> (if (greek) "Καλύψατε στοιχεία σε αντίγραφο" else tr("Saved a redacted copy")) to note
    "evidence_added" -> (if (greek) "Προσθέσατε αρχείο" else tr("File added")) to note
    "reference_entered" -> (if (greek) "Καταχωρίσατε αριθμό αναφοράς" else tr("Reference number recorded")) to note
    else -> title to note
}

@Composable
internal fun CaseJournal(
    record: CaseRecord, catalog: CatalogPackage, greek: Boolean, pro: Boolean,
    save: (CaseRecord) -> Boolean, upgrade: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TimelineEntry?>(null) }
    OutlinedButton(onClick = { if (pro) expanded = !expanded else upgrade() }, modifier = Modifier.fillMaxWidth()) {
        Text(if (greek) "Ιστορικό και επόμενα βήματα (Pro)" else tr("Timeline and next steps (Pro)"))
    }
    if (!expanded || !pro) return
    val edges = catalog.edges.takeIf { record.catalogVersion == catalog.catalogVersion }.orEmpty().filter { it.from == record.procedureId ||
        (it.to == record.procedureId && it.relation in setOf(EdgeRelation.conflicts_with, EdgeRelation.alternative_to)) }
    if (edges.isNotEmpty()) {
        Text(if (greek) "Δείτε ποιες άλλες διαδικασίες σχετίζονται με την υπόθεσή σας. Ελέγξτε τις προϋποθέσεις για καθεμία."
            else tr("These procedures may also be relevant. Check the requirements for each one."), fontWeight = FontWeight.SemiBold)
        for (edge in edges) {
            val other = if (edge.from == record.procedureId) edge.to else edge.from
            val target = catalog.procedureById(other) ?: continue
            if (target.sourceIds.isEmpty() || target.sourceIds.any { catalog.sourceById(it) == null }) continue
            val relation = when (edge.relation) {
                EdgeRelation.escalates_to -> if (greek) "Αν δεν λυθεί το θέμα" else tr("If the issue remains unresolved")
                EdgeRelation.alternative_to -> if (greek) "Άλλη επιλογή" else tr("Another option")
                EdgeRelation.conflicts_with -> if (greek) "Δεν συνδυάζεται με τη διαδικασία σας" else tr("Incompatible with your current procedure")
                EdgeRelation.requires -> if (greek) "Τι πρέπει να προηγηθεί" else tr("Required first")
                EdgeRelation.supersedes -> if (greek) "Η διαδικασία σας αντικαθιστά την παρακάτω" else tr("Your current procedure replaces this one")
            }
            Surface(shape = MaterialTheme.shapes.small, color = colors.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(relation, color = colors.primary, style = fonts.labelMedium)
                    Text(if (greek) target.titleEl else tr(target.titleEn), style = fonts.titleSmall)
                    if (target.reviewStatus != "reviewed") Text(if (greek) "Ο νομικός έλεγχος δεν έχει ολοκληρωθεί." else tr("This information still needs legal review."),
                        color = colors.tertiary, style = fonts.bodySmall)
                    var showSources by remember(target.id) { mutableStateOf(false) }
                    TextButton(onClick = { showSources = !showSources }) {
                        Text(if (showSources) (if (greek) "Απόκρυψη πηγών" else tr("Hide sources"))
                            else if (greek) "Δείτε τις πηγές" else tr("View sources"))
                    }
                    if (showSources) References(target, catalog, greek)
                }
            }
        }
    }
    HorizontalDivider()
    Text(if (greek) "Ιστορικό" else tr("Timeline"), fontWeight = FontWeight.Bold)
    val clock = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT) }
    for ((index, event) in record.timeline.asReversed().withIndex()) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(11.dp).background(colors.primary, CircleShape))
                if (index < record.timeline.lastIndex) Box(Modifier.width(2.dp).weight(1f).background(colors.outlineVariant))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val timestamp = try {
                    val local = Instant.parse(event.timestampIso).atZone(ZoneId.systemDefault())
                    val date = displayDate(local.toLocalDate().toString(), greek)
                    "$date · ${local.format(clock)}"
                } catch (_: DateTimeException) {
                    event.timestampIso
                }
                Text(timestamp, style = fonts.labelSmall, color = colors.primary)
                val (title, note) = event.displayEntry(greek)
                Text(title, style = fonts.titleSmall)
                if (note.isNotBlank()) Text(note, style = fonts.bodyMedium)
                record.evidence.find { it.id == event.receiptEvidenceId }?.let {
                    Text(it.displayName, color = colors.onSurfaceVariant, style = fonts.bodySmall)
                }
                if (record.state != CaseState.CLOSED && event.provenance == "manual_event") {
                    TextButton(onClick = { editing = event }) {
                        Icon(Icons.Outlined.Edit, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (greek) "Επεξεργασία" else tr("Edit entry"))
                    }
                }
            }
        }
    }
    if (record.state == CaseState.CLOSED) return
    TextButton(onClick = {
        editing = TimelineEntry(UUID.randomUUID().toString(), Instant.now().toString(), "", "", "manual_event")
    }) { Text(if (greek) "Προσθήκη στο ιστορικό" else tr("Add event")) }

    val original = editing ?: return
    var entry by remember(original.id) { mutableStateOf(original) }
    AppAlertDialog(
        onDismissRequest = { editing = null },
        title = { Text(if (greek) "Καταχώριση στο ιστορικό" else tr("Timeline entry")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = entry.title, onValueChange = { entry = entry.copy(title = it.take(160)) },
                    label = { Text(if (greek) "Τίτλος" else tr("Title")) })
                OutlinedTextField(value = entry.note, onValueChange = { entry = entry.copy(note = it.take(4000)) },
                    label = { Text(if (greek) "Σημειώσεις" else tr("Notes")) })
                if (record.evidence.isNotEmpty()) Text(if (greek) "Σχετικό αποδεικτικό (προαιρετικό)" else tr("Related evidence (optional)"))
                for (evidence in record.evidence) {
                    val chosen = entry.receiptEvidenceId == evidence.id
                    FilterChip(selected = chosen, onClick = {
                        entry = entry.copy(receiptEvidenceId = if (chosen) null else evidence.id)
                    }, label = { Text(evidence.displayName) })
                }
            }
        },
        confirmButton = {
            TextButton(enabled = entry.title.isNotBlank(), onClick = {
                val timeline = record.timeline.toMutableList()
                val index = timeline.indexOfFirst { it.id == entry.id }
                if (index >= 0) timeline[index] = entry else timeline.add(entry)
                if (save(record.copy(timeline = timeline, updatedAtIso = Instant.now().toString()))) editing = null
            }) { Text(if (greek) "Αποθήκευση" else tr("Save")) }
        },
        dismissButton = { TextButton(onClick = { editing = null }) { Text(if (greek) "Άκυρο" else tr("Cancel")) } }
    )
}

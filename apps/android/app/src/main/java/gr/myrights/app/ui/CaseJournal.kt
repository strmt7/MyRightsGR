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
import java.time.Instant
import java.util.UUID

@Composable
internal fun CaseJournal(
    record: CaseRecord, catalog: CatalogPackage, greek: Boolean, pro: Boolean,
    save: (CaseRecord) -> Boolean, upgrade: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TimelineEntry?>(null) }
    OutlinedButton(onClick = { if (pro) expanded = !expanded else upgrade() }, modifier = Modifier.fillMaxWidth()) {
        Text(if (greek) "Ιστορικό και επόμενα βήματα (Pro)" else "Timeline and next steps (Pro)")
    }
    if (!expanded || !pro) return
    val edges = catalog.edges.takeIf { record.catalogVersion == catalog.catalogVersion }.orEmpty().filter { it.from == record.procedureId ||
        (it.to == record.procedureId && it.relation in setOf(EdgeRelation.conflicts_with, EdgeRelation.alternative_to)) }
    if (edges.isNotEmpty()) {
        Text(if (greek) "Σχετικές διαδικασίες • Ελέγξτε τις προϋποθέσεις κάθε διαδικασίας"
            else "Related procedures • Check eligibility separately for each option", fontWeight = FontWeight.SemiBold)
        for (edge in edges) {
            val other = if (edge.from == record.procedureId) edge.to else edge.from
            val target = catalog.procedureById(other) ?: continue
            if (target.sourceIds.isEmpty() || target.sourceIds.any { catalog.sourceById(it) == null }) continue
            val relation = when (edge.relation) {
                EdgeRelation.escalates_to -> if (greek) "Κλιμάκωση" else "Escalation"
                EdgeRelation.alternative_to -> if (greek) "Εναλλακτική" else "Alternative"
                EdgeRelation.conflicts_with -> if (greek) "Ασυμβίβαστη διαδικασία" else "Conflicting procedure"
                EdgeRelation.requires -> if (greek) "Προαπαιτούμενο" else "Prerequisite"
                EdgeRelation.supersedes -> if (greek) "Αντικαθιστά" else "Replaces"
            }
            Surface(shape = MaterialTheme.shapes.small, color = colors.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(relation, color = colors.primary, style = fonts.labelMedium)
                    Text(if (greek) target.titleEl else target.titleEn, style = fonts.titleSmall)
                    if (target.reviewStatus != "reviewed") Text(if (greek) "Εκκρεμεί νομικός έλεγχος" else "Legal review pending",
                        color = colors.tertiary, style = fonts.bodySmall)
                    Text(target.id + " · " + target.sourceIds.joinToString(), style = fonts.labelSmall)
                }
            }
        }
    }
    HorizontalDivider()
    Text(if (greek) "Ιστορικό" else "Timeline", fontWeight = FontWeight.Bold)
    for ((index, event) in record.timeline.asReversed().withIndex()) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(11.dp).background(colors.primary, CircleShape))
                if (index < record.timeline.lastIndex) Box(Modifier.width(2.dp).weight(1f).background(colors.outlineVariant))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(event.timestampIso.take(16).replace('T', ' ') + " UTC", style = fonts.labelSmall, color = colors.primary)
                Text(event.title, style = fonts.titleSmall)
                if (event.note.isNotBlank()) Text(event.note, style = fonts.bodyMedium)
                record.evidence.find { it.id == event.receiptEvidenceId }?.let {
                    Text(it.displayName, color = colors.onSurfaceVariant, style = fonts.bodySmall)
                }
                if (event.provenance == "manual_event") {
                    TextButton(onClick = { editing = event }) {
                        Icon(Icons.Outlined.Edit, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (greek) "Επεξεργασία" else "Edit entry")
                    }
                }
            }
        }
    }
    TextButton(onClick = {
        editing = TimelineEntry(UUID.randomUUID().toString(), Instant.now().toString(), "", "", "manual_event")
    }) { Text(if (greek) "Προσθήκη συμβάντος" else "Add event") }

    val original = editing ?: return
    var entry by remember(original.id) { mutableStateOf(original) }
    AlertDialog(
        onDismissRequest = { editing = null },
        title = { Text(if (greek) "Συμβάν" else "Timeline entry") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = entry.title, onValueChange = { entry = entry.copy(title = it.take(160)) },
                    label = { Text(if (greek) "Τίτλος" else "Title") })
                OutlinedTextField(value = entry.note, onValueChange = { entry = entry.copy(note = it.take(4000)) },
                    label = { Text(if (greek) "Σημείωση" else "Notes") })
                if (record.evidence.isNotEmpty()) Text(if (greek) "Σύνδεση αποδεικτικού" else "Link receipt")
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
            }) { Text(if (greek) "Αποθήκευση" else "Save") }
        },
        dismissButton = { TextButton(onClick = { editing = null }) { Text(if (greek) "Άκυρο" else "Cancel") } }
    )
}

package gr.myrights.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import gr.myrights.domain.*
import java.time.Instant

internal data class PreparationDraft(val caseId: String, val label: String, val items: List<PreparationItem>)

@Composable
internal fun CasePreparation(
    record: CaseRecord, catalog: CatalogPackage, session: Session, greek: Boolean,
    save: (CaseRecord) -> Boolean
) {
    val items = record.checklist(catalog)
    val start = PreparationDraft(record.id, record.privateLabel, items)
    val done = items.count { it.collected }
    val closed = record.state == CaseState.CLOSED
    val title = if (greek) "Προετοιμασία" else tr("Preparation")
    val draft = session.preparation?.takeIf { it.caseId == record.id }
    if (!closed || items.isNotEmpty()) {
        Surface(onClick = { session.preparation = start }, shape = MaterialTheme.shapes.large,
            color = colors.primaryContainer) {
            Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!needsTextSpace) Icon(Icons.Outlined.Checklist, null)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, style = fonts.titleMedium)
                    if (items.isNotEmpty()) {
                        Text(if (greek) "$done από ${items.size}" else tr("{0} of {1} checked", done, items.size), style = fonts.bodyMedium)
                        LinearProgressIndicator(progress = { done.toFloat() / items.size },
                            modifier = Modifier.fillMaxWidth(), trackColor = colors.surface)
                    } else Text(if (greek) "Τίτλος υπόθεσης" else tr("Case name"), style = fonts.bodyMedium)
                }
                Icon(Icons.Outlined.ChevronRight, null)
            }
        }
    }
    if (draft == null) return
    var discard by remember { mutableStateOf(false) }
    val leave = { if (draft == start) session.preparation = null else discard = true }
    PageDialog(title, greek, leave) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pageInsets),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (!closed) OutlinedTextField(
                draft.label, { if (it.length <= 60) session.preparation = draft.copy(label = it) },
                Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(if (greek) "Τίτλος υπόθεσης" else tr("Case name")) },
                supportingText = { Text(if (greek) "Προαιρετικό. Δεν εμφανίζεται στο PDF ή στο ZIP."
                    else tr("Optional. Hidden in PDF and ZIP exports.")) }
            )
            if (draft.items.isNotEmpty()) Panel {
                Text(if (greek) "Ποια στοιχεία έχετε συγκεντρώσει;" else tr("What you’ve gathered"), style = fonts.titleLarge)
                if (!closed) Text(if (greek) "Σημειώστε όσα έχετε συγκεντρώσει. Η εφαρμογή δεν ελέγχει τα έγγραφα. Με το Pro μπορείτε να τα επισυνάψετε χωριστά στην υπόθεση."
                    else tr("Tick what you have. The app can’t verify your documents. With Pro, you can attach them separately."), style = fonts.bodyMedium)
                draft.items.forEachIndexed { index, item ->
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .toggleable(value = item.collected, enabled = !closed, role = Role.Checkbox) { checked ->
                            val current = session.preparation ?: return@toggleable
                            session.preparation = current.copy(items = current.items.mapIndexed { i, entry ->
                                if (index == i) entry.copy(collected = checked) else entry
                            })
                        }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Checkbox(item.collected, onCheckedChange = null, enabled = !closed)
                        Text(if (greek) item.el else tr(item.en), style = fonts.bodyLarge)
                    }
                }
            }
            if (!closed) Primary(if (draft.items.isEmpty()) {
                if (greek) "Αποθήκευση τίτλου" else tr("Save case name")
            } else if (greek) "Αποθήκευση λίστας" else tr("Save checklist"), draft != start) {
                if (save(record.copy(preparation = draft.items, privateLabel = draft.label.trim(),
                        updatedAtIso = Instant.now().toString()))) session.preparation = null
            }
            Text((if (greek) "Έκδοση λίστας " else tr("Checklist version ")) + record.catalogVersion,
                style = fonts.labelSmall, color = colors.onSurfaceVariant)
        }
    }
    if (discard) AppAlertDialog(
        onDismissRequest = { discard = false },
        title = { Text(if (greek) "Να απορριφθούν οι αλλαγές σας;" else tr("Discard your changes?")) },
        confirmButton = { TextButton({ session.preparation = null }) { Text(if (greek) "Απόρριψη" else tr("Discard")) } },
        dismissButton = { TextButton({ discard = false }) { Text(if (greek) "Συνέχεια επεξεργασίας" else tr("Keep editing")) } }
    )
}

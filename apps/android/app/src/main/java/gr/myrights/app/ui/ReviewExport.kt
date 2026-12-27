package gr.myrights.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import gr.myrights.app.security.VaultStore
import gr.myrights.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ReviewExport(
    store: VaultStore, record: CaseRecord, procedure: ProcedureRecord, draft: String, greek: Boolean,
    packet: Boolean, cancel: () -> Unit, choose: (Set<String>) -> Unit
) {
    val copies = remember(record.evidence) { record.evidence.filter { it.isRedactedCopy } }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var preview by remember { mutableStateOf<EvidenceItem?>(null) }
    val format = if (packet) "ZIP" else "PDF"
    PageDialog(if (greek) "Ελέγξτε το $format" else tr("Review {0} contents", format), greek, cancel) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pageInsets),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Notice(if (greek) "Το αρχείο θα αποθηκευτεί έξω από την εφαρμογή, χωρίς κρυπτογράφηση. Ελέγξτε μήπως περιέχει προσωπικά στοιχεία που θέλετε να αφαιρέσετε."
                else tr("This file will be saved outside the app without encryption. Check for personal details you’d like to remove."))
            Panel {
                Text(if (greek) procedure.titleEl else tr(procedure.titleEn), style = fonts.titleMedium)
                Text(if (greek) "Προσχέδιο" else tr("Draft"), color = colors.primary, style = fonts.labelLarge)
                Text(draft.ifBlank { if (greek) "Δεν έχετε γράψει ακόμη κείμενο." else tr("Your draft is empty.") },
                    modifier = Modifier.heightIn(max = 268.dp).verticalScroll(rememberScrollState()), style = fonts.bodyMedium)
                Text(if (greek) "Το αρχείο θα περιέχει επίσης τον φορέα, την κατάσταση του φακέλου και τους κωδικούς των πηγών."
                    else tr("The file also includes the organisation, case status and source IDs."),
                    style = fonts.bodySmall, color = colors.onSurfaceVariant)
            }
            if (packet && copies.isNotEmpty()) {
                Text(if (greek) "Αντίγραφα με απόκρυψη στοιχείων" else tr("Edited copies"), style = fonts.titleLarge)
                Text(if (greek) "Επιλέξτε τα αντίγραφα που θέλετε να προσθέσετε στο ZIP. Τα πρωτότυπα μένουν στον φάκελό σας."
                    else tr("Choose which copies to add to the ZIP. The originals stay in your case."))
                copies.forEachIndexed { index, item ->
                    val checked = item.id in selected
                    val label = (if (greek) "Αντίγραφο " else tr("Copy ")) + (index + 1)
                    Panel {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(value = checked, role = Role.Checkbox) {
                                selected = if (it) selected + item.id else selected - item.id
                            }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Checkbox(checked, onCheckedChange = null)
                            Column {
                                Text(label, style = fonts.titleMedium)
                                val date = displayDate(item.addedAtIso, greek)
                                val fingerprint = "SHA-256 " + item.sha256.take(10) + "…"
                                Text(if (date.isBlank()) fingerprint else "$date · $fingerprint", style = fonts.labelMedium)
                            }
                        }
                        val expanded = preview == item
                        TextButton({ preview = if (expanded) null else item }) {
                            val number = index + 1
                            Text(if (expanded) {
                                if (greek) "Κλείσιμο προεπισκόπησης αντιγράφου $number" else tr("Hide preview of copy {0}", number)
                            } else if (greek) "Προεπισκόπηση αντιγράφου $number" else tr("Preview copy {0}", number))
                        }
                        if (expanded) key(item.id) { CopyPreview(store, item, label, greek) }
                    }
                }
                Text(if (greek) "Επιλεγμένα αντίγραφα · ${selected.size}" else tr("Selected copies · {0}", selected.size),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = fonts.titleMedium, color = colors.primary)
            } else {
                Text(if (greek) "Το $format δεν θα περιλαμβάνει συνημμένα." else tr("The {0} won’t include any attachments.", format))
            }
            Primary(if (greek) "Επιλογή θέσης αποθήκευσης" else tr("Choose where to save")) { choose(selected) }
        }
    }
}

@Composable
private fun CopyPreview(store: VaultStore, item: EvidenceItem, label: String, greek: Boolean) {
    val loaded by produceState<Result<Bitmap>?>(null, item) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = requireNotNull(store.readEvidenceBytes(item))
                require(VaultStore.sha256Hex(bytes) == item.sha256)
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                require(options.outWidth > 0 && options.outHeight > 0 &&
                    options.outWidth.toLong() * options.outHeight <= 12_000_000L)
                options.inJustDecodeBounds = false
                options.inSampleSize = 1
                while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 1200) {
                    options.inSampleSize *= 2
                }
                requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options))
            }
        }
    }
    val bmp = loaded?.getOrNull()
    when {
        loaded == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
        bmp == null -> Text(if (greek) "Δεν ήταν δυνατή η προεπισκόπηση της εικόνας." else tr("We couldn’t show a preview of this image."),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        else -> Image(bmp.asImageBitmap(), label, Modifier.fillMaxWidth().heightIn(max = 360.dp))
    }
}

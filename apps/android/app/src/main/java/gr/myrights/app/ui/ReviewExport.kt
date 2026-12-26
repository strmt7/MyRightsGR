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
    PageDialog(if (greek) "Έλεγχος εξαγωγής · $format" else "Review export · $format", greek, cancel) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pageInsets),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Notice(if (greek) "Το αρχείο αποθηκεύεται χωρίς κρυπτογράφηση εκτός εφαρμογής. Ελέγξτε το κείμενο για προσωπικά στοιχεία."
                else "This file will be saved outside the app without encryption. Check your text for personal details.")
            Panel {
                Text(if (greek) procedure.titleEl else procedure.titleEn, style = fonts.titleMedium)
                Text(if (greek) "Προσχέδιο" else "Draft", color = colors.primary, style = fonts.labelLarge)
                Text(draft.ifBlank { if (greek) "Κενό προσχέδιο" else "Empty draft" },
                    modifier = Modifier.heightIn(max = 268.dp).verticalScroll(rememberScrollState()), style = fonts.bodyMedium)
                Text(procedure.id + " · v" + record.catalogVersion, style = fonts.labelSmall, color = colors.onSurfaceVariant)
            }
            if (packet && copies.isNotEmpty()) {
                Text(if (greek) "Αντίγραφα με απόκρυψη" else "Redacted copies", style = fonts.titleLarge)
                Text(if (greek) "Επιλέξτε όσα θέλετε να συμπεριλάβετε. Τα πρωτότυπα μένουν στον φάκελο."
                    else "Choose the copies to include. Originals stay in your case.")
                copies.forEachIndexed { index, item ->
                    val checked = item.id in selected
                    val label = (if (greek) "Αντίγραφο " else "Copy ") + (index + 1)
                    Panel {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(value = checked, role = Role.Checkbox) {
                                selected = if (it) selected + item.id else selected - item.id
                            }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Checkbox(checked, onCheckedChange = null)
                            Column {
                                Text(label, style = fonts.titleMedium)
                                Text(item.addedAtIso.take(10) + " · " + item.sha256.take(10), style = fonts.labelMedium)
                            }
                        }
                        val expanded = preview == item
                        TextButton({ preview = if (expanded) null else item }) {
                            val number = index + 1
                            Text(if (expanded) {
                                if (greek) "Κλείσιμο προεπισκόπησης αντιγράφου $number" else "Hide preview of copy $number"
                            } else if (greek) "Προεπισκόπηση αντιγράφου $number" else "Preview copy $number")
                        }
                        if (expanded) key(item.id) { CopyPreview(store, item, label, greek) }
                    }
                }
                Text(if (greek) "Επιλεγμένα αντίγραφα · ${selected.size}" else "Selected copies · ${selected.size}",
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = fonts.titleMedium, color = colors.primary)
            } else {
                Text(if (greek) "Δεν περιλαμβάνονται συνημμένα." else "No attachments included.")
            }
            Primary(if (greek) "Επιλογή αρχείου" else "Choose file") { choose(selected) }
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
        bmp == null -> Text(if (greek) "Η εικόνα δεν είναι διαθέσιμη" else "Image unavailable",
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        else -> Image(bmp.asImageBitmap(), label, Modifier.fillMaxWidth().heightIn(max = 360.dp))
    }
}

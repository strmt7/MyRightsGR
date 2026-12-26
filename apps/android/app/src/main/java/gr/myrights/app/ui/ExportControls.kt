package gr.myrights.app.ui

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import gr.myrights.app.export.PdfExporter
import gr.myrights.app.security.VaultStore
import gr.myrights.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ExportControls(
    store: VaultStore, record: CaseRecord, procedure: ProcedureRecord, authority: AuthorityRecord,
    draft: String, greek: Boolean, pro: Boolean, upgrade: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var packet by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null && pro) {
            busy = true
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { out ->
                            if (packet) PdfExporter.writePacket(out, record, procedure, authority, draft, greek) {
                                requireNotNull(store.readEvidenceBytes(it))
                            } else PdfExporter.writePdf(out, record, procedure, authority, draft, greek)
                        }
                    }.isSuccess
                }
                busy = false
                val message = if (ok) (if (greek) "Αρχείο αποθηκεύτηκε" else "File saved")
                    else (if (greek) "Αποτυχία εξαγωγής. Διαγράψτε το μερικό αρχείο." else "Export failed. Delete any partial file.")
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (zip in listOf(false, true)) {
            OutlinedButton(enabled = !busy, onClick = {
                if (!pro) upgrade() else { packet = zip; confirm = true }
            }) { Text((if (zip) "ZIP" else "PDF") + if (pro) "" else " · Pro") }
        }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(if (greek) "Εξαγωγή χωρίς κρυπτογράφηση" else "Unencrypted export") },
        text = {
            val count = record.evidence.count { it.isRedactedCopy }
            Text(if (greek) "Ελέγξτε το προσχέδιο για προσωπικά στοιχεία. Το αρχείο παραμένει εκτός εφαρμογής. Πρωτότυπα συνημμένα δεν εξάγονται. Αντίγραφα με απόκρυψη στο αρχείο: " + (if (packet) count else 0)
                else "Check your draft for personal details. The file stays outside this app. Originals are excluded. Redacted images included: " + (if (packet) count else 0))
        },
        confirmButton = {
            TextButton(onClick = {
                confirm = false
                picker.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = if (packet) "application/zip" else "application/pdf"
                    putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                    putExtra(Intent.EXTRA_TITLE, if (packet) "case.zip" else "case.pdf")
                })
            }) { Text(if (greek) "Επιλογή αρχείου" else "Choose file") }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(if (greek) "Άκυρο" else "Cancel") } }
    )
}

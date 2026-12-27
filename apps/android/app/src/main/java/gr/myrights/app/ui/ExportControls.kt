package gr.myrights.app.ui

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import gr.myrights.app.export.ExportOutcome
import gr.myrights.app.export.PdfExporter
import gr.myrights.app.export.writeAndCheckExport
import gr.myrights.app.security.VaultStore
import gr.myrights.domain.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream

private data class ReviewedExport(
    val record: CaseRecord, val text: String, val greek: Boolean,
    val packet: Boolean, val selection: Set<String>,
    val procedure: ProcedureRecord, val authority: AuthorityRecord
)

// Only the URI returned by ACTION_CREATE_DOCUMENT is ever considered. An unknown
// initial size or missing provider flag rules out automatic deletion.
private fun mayCleanUp(context: Context, uri: Uri): Boolean = runCatching {
    if (!DocumentsContract.isDocumentUri(context, uri)) return@runCatching false
    val columns = arrayOf(Document.COLUMN_SIZE, Document.COLUMN_FLAGS)
    context.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
        val size = cursor.getColumnIndexOrThrow(Document.COLUMN_SIZE)
        val flags = cursor.getColumnIndexOrThrow(Document.COLUMN_FLAGS)
        cursor.count == 1 && cursor.moveToFirst() && !cursor.isNull(size) && cursor.getLong(size) == 0L &&
            (cursor.getInt(flags) and Document.FLAG_SUPPORTS_DELETE) != 0
    } == true
}.getOrDefault(false)

/** Called on the I/O dispatcher only for a destination returned by ACTION_CREATE_DOCUMENT. */
internal fun writeAndCheckDocument(context: Context, uri: Uri, write: (OutputStream) -> Unit): ExportOutcome {
    val resolver = context.contentResolver
    val cleanup = mayCleanUp(context, uri)
    return writeAndCheckExport(
        open = { requireNotNull(resolver.openOutputStream(uri, "wt")) },
        reopen = { requireNotNull(resolver.openInputStream(uri)) },
        removeNewDocument = { cleanup && DocumentsContract.deleteDocument(resolver, uri) },
        write = write
    )
}

// Keep confirmed writes, cleanup and completion messages alive through navigation and
// rotation without retaining an Activity.
private object ActiveExports {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var running by mutableIntStateOf(0)
    val busy get() = running > 0
    var latest by mutableStateOf<Pair<String, ExportOutcome>?>(null)

    fun start(context: Context, uri: Uri, store: VaultStore, plan: ReviewedExport) {
        val app = context.applicationContext
        scope.launch {
            latest = null
            running++
            try {
                val outcome = withContext(Dispatchers.IO) {
                    writeAndCheckDocument(app, uri) { out ->
                        if (plan.packet) {
                            PdfExporter.writePacket(out, plan.record, plan.procedure, plan.authority,
                                plan.text, plan.greek, plan.selection) { requireNotNull(store.readEvidenceBytes(it)) }
                        } else {
                            PdfExporter.writePdf(out, plan.record, plan.procedure, plan.authority, plan.text, plan.greek)
                        }
                    }
                }
                latest = plan.record.id to outcome
                Toast.makeText(app, outcome.text(plan.greek), Toast.LENGTH_LONG).show()
            } finally {
                running--
            }
        }
    }
}

private fun ExportOutcome.text(greek: Boolean): String = when (this) {
    ExportOutcome.VERIFIED -> if (greek) "Το αρχείο αποθηκεύτηκε και ελέγχθηκε." else tr("File saved and verified.")
    ExportOutcome.UNVERIFIED -> if (greek) "Δεν μπορέσαμε να ελέγξουμε αν αποθηκεύτηκε σωστά το αρχείο. Ανοίξτε το και ελέγξτε το πριν το μοιραστείτε."
        else tr("We couldn’t verify the saved file. Open it and check it before sharing.")
    ExportOutcome.FAILED_REMOVED -> if (greek) "Η αποθήκευση δεν ολοκληρώθηκε. Το ημιτελές αρχείο διαγράφηκε."
        else tr("We couldn’t save the file. The incomplete copy was deleted.")
    ExportOutcome.FAILED -> if (greek) "Η αποθήκευση δεν ολοκληρώθηκε. Αν δημιουργήθηκε ημιτελές αρχείο, διαγράψτε το."
        else tr("We couldn’t save the file. Delete any incomplete copy.")
}

@Composable
internal fun ExportControls(
    store: VaultStore, record: CaseRecord, procedure: ProcedureRecord, authority: AuthorityRecord,
    draft: String, greek: Boolean, pro: Boolean, upgrade: () -> Unit
) {
    val context = LocalContext.current
    var packet by remember { mutableStateOf(false) }
    val busy = ActiveExports.busy
    var confirm by remember(record, draft, greek, pro) { mutableStateOf(false) }
    var reviewed by remember { mutableStateOf<ReviewedExport?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        val plan = reviewed
        reviewed = null
        if (result.resultCode == Activity.RESULT_OK) {
            if (uri == null || uri.scheme != ContentResolver.SCHEME_CONTENT || plan == null ||
                !pro || plan.record != record || plan.text != draft || plan.greek != greek ||
                plan.procedure != procedure || plan.authority != authority) {
                Toast.makeText(context, if (greek) "Το περιεχόμενο δεν αποθηκεύτηκε. Ελέγξτε το ξανά πριν συνεχίσετε."
                    else tr("The contents weren’t saved. Review them again before continuing."), Toast.LENGTH_LONG).show()
                return@rememberLauncherForActivityResult
            }
            ActiveExports.start(context, uri, store, plan)
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (zip in listOf(false, true)) {
            OutlinedButton(enabled = !busy, onClick = {
                if (!pro) upgrade() else { packet = zip; confirm = true }
            }) {
                val format = if (zip) "ZIP" else "PDF"
                Text((if (greek) "Αποθήκευση ως $format" else tr("Save as {0}", format)) + if (pro) "" else tr(" · Pro"))
            }
        }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    // Keep the result visible on return and retranslate it after a language change.
    // The process retains neither a file location nor any document text for this notice.
    ActiveExports.latest?.takeIf { it.first == record.id }?.let { (_, outcome) ->
        Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(outcome.text(greek), style = fonts.bodyMedium,
                color = if (outcome == ExportOutcome.VERIFIED) colors.primary else colors.error)
            TextButton(onClick = { ActiveExports.latest = null }) {
                Text(if (greek) "Κλείσιμο μηνύματος" else tr("Dismiss message"))
            }
        }
    }
    if (confirm) {
        ReviewExport(store, record, procedure, draft, greek, packet, { confirm = false }) { selection ->
            reviewed = ReviewedExport(record, draft, greek, packet, selection.toSet(), procedure, authority)
            confirm = false
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = if (packet) "application/zip" else "application/pdf"
                putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                putExtra(Intent.EXTRA_TITLE, if (packet) "case.zip" else "case.pdf")
            }
            try {
                picker.launch(intent)
            } catch (_: android.content.ActivityNotFoundException) {
                reviewed = null
                Toast.makeText(context, if (greek) "Δεν ανοίγει η εφαρμογή διαχείρισης αρχείων."
                    else tr("Your device can’t open the file browser."), Toast.LENGTH_LONG).show()
            }
        }
    }
}

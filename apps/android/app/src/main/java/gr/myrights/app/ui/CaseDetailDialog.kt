package gr.myrights.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import android.net.Uri
import androidx.core.net.toUri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import gr.myrights.adapters.DomainAllowlistValidator
import gr.myrights.adapters.HandoffDecision
import gr.myrights.adapters.HandoffRequest
import gr.myrights.adapters.SubmissionSafetyGate
import gr.myrights.app.MyRightsApplication
import gr.myrights.app.reminders.DeadlineReminderWorker
import gr.myrights.domain.*
import gr.myrights.inference.DeterministicFallbackEngine
import gr.myrights.rules.ReviewPolicy
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

private fun handoffProblem(code: String, greek: Boolean): String = when (code) {
    "CATALOG_EXPIRED", "REVIEW_REQUIRED" ->
        if (greek) "Η διαδικασία χρειάζεται νέο έλεγχο. Η μετάβαση δεν είναι διαθέσιμη."
        else "This procedure needs review. The handoff is unavailable."
    "PREVIOUS_STATE_UNKNOWN" ->
        if (greek) "Ελέγξτε πρώτα αν η προηγούμενη υποβολή ολοκληρώθηκε."
        else "Check whether your previous submission went through first."
    "CASE_NOT_APPROVED", "MISSING_CONSENT", "CONSENT_HASH_MISMATCH" ->
        if (greek) "Ελέγξτε ξανά τον παραλήπτη και το κείμενο και επιβεβαιώστε την επιλογή σας."
        else "Review the recipient and text again, then confirm your choice."
    "CATALOG_MISMATCH" ->
        if (greek) "Ελέγξτε τη διαδικασία και τον φορέα στον τρέχοντα κατάλογο."
        else "Check the procedure and authority in the current catalog."
    "DOMAIN_NOT_ALLOWLISTED" ->
        if (greek) "Η διεύθυνση δεν έγινε δεκτή. Ελέγξτε τον επίσημο σύνδεσμο του φορέα."
        else "This address was rejected. Check the authority’s official website link."
    "EMAIL_NOT_ALLOWLISTED" ->
        if (greek) "Ελέγξτε τη διεύθυνση email και δηλώστε έναν μόνο παραλήπτη."
        else "Check the email address and enter a single recipient."
    "AUTO_SUBMIT_FORBIDDEN" ->
        if (greek) "Η αυτόματη υποβολή δεν επιτρέπεται." else "Automatic submission is disabled."
    else -> if (greek) "Αυτός ο τρόπος επικοινωνίας δεν είναι διαθέσιμος." else "This contact method is unavailable."
}

@Composable
internal fun CaseDetailDialog(
    session: Session,
    caseRecord: CaseRecord,
    catalog: CatalogPackage,
    app: MyRightsApplication,
    isGreek: Boolean,
    isPro: Boolean,
    onDismiss: () -> Unit,
    onUpdateCase: (CaseRecord) -> Boolean,
    onDeleteCase: (String) -> Unit,
    onOpenProUpgrade: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val sameVersion = caseRecord.catalogVersion == catalog.catalogVersion
    val procedure = catalog.procedureById(caseRecord.procedureId)?.takeIf { sameVersion && it.authorityId == caseRecord.authorityId }
    val authority = catalog.authorityById(caseRecord.authorityId)?.takeIf { procedure != null }
    val reviewed = procedure != null && authority != null && ReviewPolicy.procedure(catalog, procedure)
    val canHandOff = reviewed && ReviewPolicy.handoff(catalog, procedure)
    val template = procedure?.templateId?.takeIf { canHandOff }?.let { catalog.templateById(it) }
    var confirmDelete by remember(caseRecord) { mutableStateOf(false) }
    val engine = remember { DeterministicFallbackEngine() }

    val original = remember(caseRecord.id, caseRecord.savedDraft, isGreek, template) {
        fun confirmed(key: String) = caseRecord.facts[key]?.takeIf {
            it.key == key && it.provenance == FactProvenance.USER_CONFIRMED
        }?.value
        val base = if (template != null) {
            engine.draftFromTemplate(
                if (isGreek) template.bodyEl else template.bodyEn,
                mapOf(
                    "sender_name" to (confirmed("sender_name") ?: "[ΟΝΟΜΑ / NAME]"),
                    "sender_contact" to (confirmed("sender_contact") ?: "[EMAIL / ΤΗΛ]"),
                    "recipient_name" to (if (isGreek) authority?.nameEl ?: "" else authority?.nameEn ?: ""),
                    "order_ref" to (confirmed("order_ref") ?: "[ΑΡ. ΑΝΑΦΟΡΑΣ]"),
                    "event_date" to (confirmed("event_date") ?: "[ΗΜΕΡΟΜΗΝΙΑ]"),
                    "desired_remedy" to (confirmed("desired_remedy") ?: "[ΑΙΤΗΜΑ]"),
                    "summary" to caseRecord.description,
                    "today" to LocalDate.now().toString()
                )
            )
        } else {
            caseRecord.description
        }
        caseRecord.savedDraft ?: base
    }
    val draftText = session.editing ?: original
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmClose by remember(caseRecord) { mutableStateOf(false) }
    val leave = { if (draftText != original) confirmLeave = true else onDismiss() }

    var recipientInput by remember(caseRecord.id) {
        val defaultRec = when (procedure?.channel?.channelType) {
            "email_handoff" -> procedure.channel.officialEmail ?: ""
            else -> authority?.officialUrl ?: ""
        }
        mutableStateOf(defaultRec)
    }

    var consentChecked by remember(caseRecord) { mutableStateOf(false) }
    var protocolInput by remember { mutableStateOf("") }
    var showConsentPreview by remember(caseRecord) { mutableStateOf(false) }
    var redactTarget by remember { mutableStateOf<EvidenceItem?>(null) }

    // Whenever draft or recipient changes, invalidate consent checkbox per PDF B/26!
    LaunchedEffect(draftText, recipientInput, caseRecord.evidence, catalog.catalogVersion, showConsentPreview) {
        consentChecked = false
    }

    val scope = rememberCoroutineScope()
    var processing by remember { mutableStateOf(false) }
    val currentRecord by rememberUpdatedState(caseRecord)
    val entitled by rememberUpdatedState(isPro)
    fun attach(copy: Boolean, prepare: () -> Result<EvidenceItem>) {
        if (processing || !entitled) return
        processing = true
        scope.launch {
            try {
                val saved = app.vaultStore.attach(prepare) commit@{ item ->
                    val record = currentRecord
                    if (!entitled || record.id != caseRecord.id || record.state == CaseState.CLOSED ||
                        (copy && record.evidence.none { it.id == item.originalEvidenceId })) return@commit false
                    val now = Instant.now().toString()
                    val title = if (copy) (if (isGreek) "Αντίγραφο με απόκρυψη" else "Redacted copy")
                        else if (isGreek) "Προσθήκη αποδεικτικού" else "Evidence added"
                    onUpdateCase(record.copy(
                        evidence = record.evidence + item,
                        timeline = record.timeline + TimelineEntry(UUID.randomUUID().toString(), now, title, item.displayName),
                        updatedAtIso = now
                    ))
                }
                if (saved && copy) redactTarget = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(context, if (isGreek) "Το αρχείο δεν αποθηκεύτηκε. Ελέγξτε την πρόσβαση και τον χώρο."
                    else "Could not save this file. Check access and storage.", Toast.LENGTH_LONG).show()
            } finally {
                processing = false
            }
        }
    }

    val evidencePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && isPro) attach(copy = false) {
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val name = uri.lastPathSegment?.substringAfterLast('/')?.take(160) ?: "evidence_file"
            app.vaultStore.importEvidence(uri, name, mime)
        }
    }

    PageDialog(if (isGreek) "Φάκελος" else "Case", isGreek, leave) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pageInsets),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(caseRecord.state.display(isGreek), style = fonts.labelLarge, color = colors.primary)
            val heading = procedure?.let { if (isGreek) it.titleEl else it.titleEn } ?: caseRecord.title
            Text(caseRecord.privateLabel.ifBlank { heading }, style = fonts.headlineMedium)
            if (caseRecord.privateLabel.isNotBlank()) Text(heading, style = fonts.titleMedium)
            if (authority != null) Text(if (isGreek) authority.nameEl else authority.nameEn, style = fonts.bodyMedium)
            else Notice(if (isGreek) "Ο φάκελος βασίζεται σε άλλη έκδοση του καταλόγου. Ελέγξτε ξανά τις επιλογές από την αρχική."
                else "This case uses a different catalog. Check the current options from Home.")
            CasePreparation(caseRecord, catalog, session, isGreek, onUpdateCase)
            if (caseRecord.description.isNotBlank() && caseRecord.savedDraft != null && caseRecord.description != caseRecord.savedDraft) Panel {
                Text(caseRecord.description, style = fonts.bodyMedium)
            }
            Panel {
                // Non-lawyer / deadline warning if applicable
                if (procedure?.lawyerRecommended == true) {
                    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.small) {
                        Text(
                            if (isGreek) "Συνιστάται έλεγχος από δικηγόρο (κρίσιμες/αποκλειστικές προθεσμίες ή σύνθετη υπόθεση)."
                            else "Consulting a Greek lawyer is recommended (strict procedural deadline or complex matter).",
                            modifier = Modifier.padding(8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }

                // Evidence vault section (Pro)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isGreek) "Αποδεικτικά (${caseRecord.evidence.size})" else "Evidence Vault (${caseRecord.evidence.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(enabled = !processing && caseRecord.state != CaseState.CLOSED, onClick = {
                        if (!isPro) onOpenProUpgrade()
                        else try {
                            evidencePicker.launch(arrayOf("image/*", "application/pdf"))
                        } catch (_: android.content.ActivityNotFoundException) {
                            Toast.makeText(context, if (isGreek) "Δεν βρέθηκε εφαρμογή αρχείων"
                                else "File picker unavailable", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(if (isPro) Icons.Default.AttachFile else Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isGreek) "Προσθήκη" else "Add")
                    }
                }
                if (caseRecord.evidence.isNotEmpty()) {
                    caseRecord.evidence.forEach { ev ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.widthIn(min = 132.dp)) {
                                    Text(ev.displayName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(
                                        (if (ev.isRedactedCopy) (if (isGreek) "Αντίγραφο με απόκρυψη" else "Redacted copy")
                                            else if (isGreek) "Πρωτότυπο" else "Original") + " • sha256:${ev.sha256.take(10)}…",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                if (ev.mimeType.startsWith("image/") && isPro && caseRecord.state != CaseState.CLOSED) {
                                    TextButton(onClick = { redactTarget = ev }) {
                                        Text(if (isGreek) "Απόκρυψη" else "Redact")
                                    }
                                }
                            }
                        }
                    }
                }

            }
            Panel {
                CaseJournal(caseRecord, catalog, isGreek, isPro, onUpdateCase, onOpenProUpgrade)
                if (!canHandOff) Notice(if (isGreek) "Το προσχέδιο αποθηκεύεται στη συσκευή. Η διαβίβαση και οι προθεσμίες χρειάζονται χωριστή επαλήθευση."
                    else "The draft is saved on this device. Handoff and deadlines require separate verification.")
                if (procedure == null) Text(caseRecord.procedureId + " · v" + caseRecord.catalogVersion, style = fonts.labelSmall)
                if (procedure != null) {
                    var sources by remember { mutableStateOf(false) }
                    TextButton({ sources = !sources }) {
                        Text(if (isGreek) "Πηγές διαδικασίας" else "Procedure sources")
                        Icon(if (sources) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                    }
                    if (sources) References(procedure, catalog, isGreek)
                }
            }
            Panel {
                // Draft editor
                Text(
                    if (isGreek) "Προσχέδιο" else "Draft",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { session.editing = it.take(100_000) },
                    label = { Text(if (isGreek) "Κείμενο προσχεδίου" else "Draft text") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.bodySmall
                )
                Text(if (isGreek) "Αν κάνετε εξαγωγή PDF ή ZIP, το αρχείο θα περιέχει αυτό το κείμενο."
                    else "PDF and ZIP exports include this text.", style = fonts.bodySmall)

                // Copy / PDF export / Reminder actions
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("MyRightsGR Draft", draftText)
                            clip.description.extras = android.os.PersistableBundle().apply {
                                putBoolean("android.content.extra.IS_SENSITIVE", true)
                            }
                            cb.setPrimaryClip(clip)
                            Toast.makeText(context, if (isGreek) "Αντιγράφηκε" else "Copied", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isGreek) "Αντιγραφή" else "Copy")
                    }
                    TextButton(onClick = {
                        if (onUpdateCase(caseRecord.copy(savedDraft = draftText, updatedAtIso = Instant.now().toString()))) {
                            Toast.makeText(context, if (isGreek) "Αποθηκεύτηκε" else "Draft saved", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text(if (isGreek) "Αποθήκευση" else "Save draft") }
                }
                if (sameVersion && procedure != null && authority != null && procedure.authorityId == authority.id) {
                    ExportControls(app.vaultStore, caseRecord, procedure, authority, draftText, isGreek, isPro, onOpenProUpgrade)
                }

                if (caseRecord.state != CaseState.CLOSED) {
                    ReminderControls(caseRecord, catalog, isGreek, isPro, onUpdateCase, onOpenProUpgrade)
                }

                if (canHandOff && caseRecord.state != CaseState.CLOSED) {
                    HorizontalDivider()

                    // Explicit Handoff Consent Gate
                    val email = procedure.channel.channelType == "email_handoff"
                    Text(
                        if (isGreek) "Έλεγχος πριν από τη μετάβαση" else "Review before continuing",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(if (email) {
                        if (isGreek) "Μετά την επιβεβαίωση, το προσχέδιο θα ανοίξει στην εφαρμογή email. Εσείς επιλέγετε αν θα το στείλετε."
                        else "After confirmation, the draft opens in your email app. You decide whether to send it."
                    } else if (isGreek) "Θα ανοίξει ο ιστότοπος. Το κείμενο δεν μεταφέρεται αυτόματα."
                        else "The website opens without automatically transferring your draft.", style = fonts.bodySmall)
                    OutlinedTextField(
                        value = recipientInput,
                        onValueChange = { recipientInput = it },
                        label = { Text(if (email) {
                            if (isGreek) "Email παραλήπτη" else "Recipient email"
                        } else if (isGreek) "Επίσημος ιστότοπος" else "Official website") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        onClick = { showConsentPreview = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = canHandOff && recipientInput.isNotBlank() && !caseRecord.awaitingReconciliation &&
                            caseRecord.state in setOf(CaseState.DRAFT, CaseState.READY, CaseState.FAILED, CaseState.APPROVED)
                    ) {
                        Text(if (isGreek) "Έλεγχος στοιχείων" else "Review details")
                    }
                }

                if (caseRecord.awaitingReconciliation) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small) {
                        Text(
                            if (isGreek) "Η υποβολή δεν έχει επιβεβαιωθεί. Επιβεβαιώστε χειροκίνητα πριν ξαναπροσπαθήσετε (αποφυγή διπλοϋποβολής)."
                            else "Delivery is unconfirmed. Reconcile manually before retrying to prevent duplicate filing.",
                            modifier = Modifier.padding(8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                if (caseRecord.awaitingReconciliation) {
                    // Protocol number / manual reconciliation
                    HorizontalDivider()
                    Text(
                        if (isGreek) "Καταγραφή Αριθμού Πρωτοκόλλου (Χειροκίνητη)" else "Record Protocol Number (Manual)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = protocolInput,
                        onValueChange = { protocolInput = it },
                        label = { Text(if (isGreek) "Αρ. Πρωτοκόλλου / Αναφοράς" else "Protocol / Reference #") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                val updated = caseRecord.reconcile(CaseState.CONFIRMED, protocolInput).copy(
                                    timeline = caseRecord.timeline + TimelineEntry(
                                        id = UUID.randomUUID().toString(),
                                        timestampIso = Instant.now().toString(),
                                        title = if (isGreek) "Επιβεβαιώθηκε υποβολή" else "Submission confirmed",
                                        note = (if (isGreek) "Αριθμός που καταχωρίσατε · " else "Reference you entered · ") + protocolInput,
                                        provenance = "user_entered"
                                    ),
                                    updatedAtIso = Instant.now().toString()
                                )
                                if (onUpdateCase(updated)) protocolInput = ""
                            },
                            enabled = protocolInput.isNotBlank()
                        ) { Text(if (isGreek) "Επιβεβαίωση" else "Confirm") }

                        OutlinedButton(onClick = {
                            val updated = caseRecord.reconcile(CaseState.UNKNOWN).copy(
                                updatedAtIso = Instant.now().toString()
                            )
                            if (onUpdateCase(updated)) consentChecked = false
                        }) { Text(if (isGreek) "Άγνωστο" else "Unknown") }
                    }
                    TextButton(onClick = {
                        if (onUpdateCase(caseRecord.reconcile(CaseState.FAILED).copy(updatedAtIso = Instant.now().toString()))) {
                            consentChecked = false
                        }
                    }) { Text(if (isGreek) "Επιβεβαίωσα ότι δεν υποβλήθηκε" else "I verified that submission failed") }
                }

            }
            Panel {
                if (caseRecord.state.canTransitionTo(CaseState.CLOSED) && !caseRecord.awaitingReconciliation) {
                    OutlinedButton(onClick = { confirmClose = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (isGreek) "Κλείσιμο φακέλου" else "Close case")
                    }
                }
                TextButton(
                    onClick = { confirmDelete = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isGreek) "Οριστική διαγραφή φακέλου" else "Permanently delete case")
                }
            }
        }
    }

    if (confirmLeave) AlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text(if (isGreek) "Μη αποθηκευμένες αλλαγές" else "Unsaved changes") },
        confirmButton = {
            TextButton(onClick = {
                if (onUpdateCase(caseRecord.copy(savedDraft = draftText, updatedAtIso = Instant.now().toString()))) onDismiss()
            }) { Text(if (isGreek) "Αποθήκευση" else "Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text(if (isGreek) "Απόρριψη αλλαγών" else "Discard changes") } }
    )
    if (confirmClose) AlertDialog(
        onDismissRequest = { confirmClose = false },
        title = { Text(if (isGreek) "Κλείσιμο φακέλου;" else "Close this case?") },
        text = { Text(if (isGreek) "Το προσχέδιο θα αποθηκευτεί και οι υπενθυμίσεις θα σταματήσουν. Το κλείσιμο είναι οριστικό."
            else "Your draft will be saved and reminders stopped. This case cannot be reopened.",
            modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = {
            TextButton(onClick = {
                if (!caseRecord.awaitingReconciliation && caseRecord.state.canTransitionTo(CaseState.CLOSED) &&
                    onUpdateCase(caseRecord.copy(state = CaseState.CLOSED, savedDraft = draftText,
                        reminderEnabled = false, updatedAtIso = Instant.now().toString()))) {
                    DeadlineReminderWorker.cancel(context, caseRecord.id)
                    onDismiss()
                }
            }) { Text(if (isGreek) "Κλείσιμο" else "Close case") }
        },
        dismissButton = { TextButton({ confirmClose = false }) { Text(if (isGreek) "Άκυρο" else "Cancel") } }
    )
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(if (isGreek) "Διαγραφή φακέλου και αποδεικτικών;" else "Delete case and evidence?") },
        confirmButton = { TextButton(onClick = { onDeleteCase(caseRecord.id) }) { Text(if (isGreek) "Διαγραφή" else "Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(if (isGreek) "Άκυρο" else "Cancel") } }
    )

    // Explicit SHA-256 Consent Preview Dialog
    if (showConsentPreview && canHandOff) {
        // Browser and mail handoff launchers do not transmit files.
        val hashes = emptyList<String>()
        val previewHash = ConsentToken.computePayloadHash(recipientInput, draftText, hashes, catalog.catalogVersion)
        val email = procedure.channel.channelType == "email_handoff"
        var blocked by remember(previewHash) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showConsentPreview = false },
            title = { Text(if (isGreek) "Επιβεβαίωση" else "Confirm details") },
            text = {
                val scroll = rememberScrollState()
                LaunchedEffect(blocked) {
                    if (blocked != null) scroll.scrollTo(scroll.maxValue)
                }
                Column(Modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val destination = if (email) {
                        if (isGreek) "Email παραλήπτη" else "Recipient email"
                    } else if (isGreek) "Ιστότοπος" else "Website"
                    Text("$destination · $recipientInput", style = fonts.bodySmall, fontWeight = FontWeight.Bold)
                    if (email) {
                        Text((if (isGreek) "Θέμα · " else "Subject · ") + caseRecord.title, style = fonts.bodySmall)
                    } else {
                        Text(if (isGreek) "Το προσχέδιο δεν μεταφέρεται στον ιστότοπο."
                            else "Your draft stays in this app when the website opens.", style = fonts.bodySmall)
                    }
                    Text(if (isGreek) "Δεν αποστέλλονται συνημμένα." else "No evidence files will be attached.")
                    Text(draftText, style = MaterialTheme.typography.bodySmall)
                    Text((if (isGreek) "Αποτύπωμα συγκατάθεσης" else "Consent hash") + " · SHA-256 ${previewHash.take(20)}…",
                        style = fonts.labelSmall)
                    Text(
                        if (isGreek) "Το άνοιγμα της εφαρμογής δεν επιβεβαιώνει υποβολή. Ελέγξτε το αποτέλεσμα και καταγράψτε το στον φάκελο."
                        else "Opening another app does not confirm submission. Check the outcome and record it in your case.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(value = consentChecked, role = Role.Checkbox) { consentChecked = it },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Checkbox(checked = consentChecked, onCheckedChange = null)
                        Text(
                            if (email) {
                                if (isGreek) "Έλεγξα τον παραλήπτη και το προσχέδιο και συμφωνώ να ανοίξει το email."
                                else "I checked the recipient and draft and agree to open my email app."
                            } else if (isGreek) "Έλεγξα τη διεύθυνση και το προσχέδιο και συμφωνώ να ανοίξει ο ιστότοπος."
                                else "I checked the address and draft and agree to open the website.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    blocked?.let { code ->
                        Text(handoffProblem(code, isGreek), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = fonts.bodySmall, color = colors.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = consentChecked,
                    onClick = {
                        val token = ConsentToken.issue(recipientInput, draftText, hashes, catalog.catalogVersion, Instant.now().toString())
                        val decision = SubmissionSafetyGate.evaluate(
                            HandoffRequest(
                                procedure = procedure,
                                authority = authority,
                                recipient = recipientInput,
                                subject = caseRecord.title,
                                body = draftText,
                                attachmentHashes = hashes,
                                consent = token,
                                currentCaseState = CaseState.APPROVED,
                                previousSubmissionState = caseRecord.submissions.lastOrNull()?.state
                            ),
                            catalog = catalog,
                            allowUserSuppliedMerchantEmail = procedure.channel.channelType == "email_handoff" && procedure.channel.officialEmail == null
                        )
                        when (decision) {
                            is HandoffDecision.Approved -> {
                                val sub = SubmissionRecord(
                                    attemptId = UUID.randomUUID().toString(),
                                    channelType = decision.channelType,
                                    recipient = recipientInput,
                                    payloadHash = decision.payloadHash,
                                    consentAtIso = token.consentedAtIso,
                                    catalogVersion = catalog.catalogVersion,
                                    state = CaseState.HANDOFF
                                )
                                val saved = onUpdateCase(
                                    caseRecord.copy(
                                        state = CaseState.HANDOFF,
                                        savedDraft = draftText,
                                        submissions = caseRecord.submissions + sub,
                                        updatedAtIso = Instant.now().toString()
                                    )
                                )
                                if (!saved) return@Button
                                val intent = if (decision.channelType == "email_handoff") {
                                    Intent(Intent.ACTION_SENDTO, "mailto:${Uri.encode(recipientInput)}".toUri()).apply {
                                        putExtra(Intent.EXTRA_SUBJECT, caseRecord.title)
                                        putExtra(Intent.EXTRA_TEXT, draftText)
                                    }
                                } else {
                                    Intent(Intent.ACTION_VIEW, decision.targetUri.toUri())
                                }
                                runCatching { context.startActivity(intent) }.onFailure {
                                    val failed = caseRecord.copy(state = CaseState.FAILED,
                                        submissions = caseRecord.submissions + sub.copy(state = CaseState.FAILED),
                                        savedDraft = draftText, updatedAtIso = Instant.now().toString())
                                    if (onUpdateCase(failed)) Toast.makeText(context,
                                        if (isGreek) "Δεν βρέθηκε εφαρμογή" else "Cannot launch this channel", Toast.LENGTH_SHORT).show()
                                }
                                showConsentPreview = false
                            }
                            is HandoffDecision.Blocked -> blocked = decision.reasonCode
                        }
                    }
                ) {
                    Text(if (email) {
                        if (isGreek) "Άνοιγμα email" else "Open email app"
                    } else if (isGreek) "Άνοιγμα ιστοτόπου" else "Open website")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConsentPreview = false }) { Text(if (isGreek) "Άκυρο" else "Cancel") }
            }
        )
    }

    // Copy-safe Redaction Dialog
    val target = redactTarget
    if (target != null) {
        val decoded by produceState<Result<Bitmap>?>(null, target.id) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = requireNotNull(app.vaultStore.readEvidenceBytes(target))
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    require(bounds.outWidth > 0 && bounds.outHeight > 0 &&
                        bounds.outWidth.toLong() * bounds.outHeight <= 12_000_000L)
                    requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
                }
            }
        }
        val bmp = decoded?.getOrNull()
        if (decoded == null) {
            AlertDialog(onDismissRequest = { redactTarget = null }, text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
                confirmButton = { TextButton({ redactTarget = null }) { Text(if (isGreek) "Άκυρο" else "Cancel") } })
        }
        if (decoded?.isFailure == true) LaunchedEffect(target.id) {
            redactTarget = null
            Toast.makeText(context, if (isGreek) "Μη διαθέσιμη εικόνα ή μέγεθος άνω των 12 MP"
                else "Image unavailable or larger than 12 MP", Toast.LENGTH_LONG).show()
        }
        if (bmp != null) {
            // The background encoder keeps the bitmap alive even if rotation disposes the UI.
            RedactionDialog(
                bitmap = bmp,
                isGreek = isGreek,
                onDismiss = { if (!processing) redactTarget = null },
                onSaveCopy = { boxes ->
                    attach(copy = true) { app.vaultStore.saveRedactedCopy(target, bmp, boxes) }
                }
            )
        }
    }
    if (processing) AlertDialog(
        onDismissRequest = {},
        title = { Text(if (isGreek) "Αποθήκευση αρχείου" else "Saving file") },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
        confirmButton = {}
    )
}

fun openVerifiedUrl(context: Context, url: String, authority: AuthorityRecord) {
    val greek = context.resources.configuration.locales[0]?.language != "en"
    if (!DomainAllowlistValidator.isAllowedUrl(url, authority)) {
        Toast.makeText(context, if (greek) "Μη επαληθευμένος σύνδεσμος" else "Unverified link blocked", Toast.LENGTH_LONG).show()
        return
    }
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    }.onFailure {
        Toast.makeText(context, if (greek) "Ο ιστότοπος δεν άνοιξε" else "Could not open website", Toast.LENGTH_SHORT).show()
    }
}

package gr.myrights.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.net.Uri
import androidx.core.net.toUri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import gr.myrights.rules.DeadlineCalculator
import gr.myrights.rules.CatalogFreshnessGuard
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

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
    val reviewed = sameVersion && catalog.status in setOf(CatalogStatus.reviewed, CatalogStatus.published) &&
        procedure != null && procedure.reviewStatus == "reviewed" && procedure.sourceIds.isNotEmpty() &&
        procedure.sourceIds.all { catalog.sourceById(it)?.reviewStatus == "reviewed" } &&
        authority != null && procedure.authorityId == authority.id && CatalogFreshnessGuard.isFresh(catalog)
    val canHandOff = reviewed && procedure.channel.channelType != "information_only"
    val template = procedure?.templateId?.takeIf { canHandOff }?.let { catalog.templateById(it) }
    var confirmDelete by remember { mutableStateOf(false) }
    val engine = remember { DeterministicFallbackEngine() }

    val original = remember(caseRecord.id, caseRecord.savedDraft, isGreek) {
        val base = if (template != null) {
            engine.draftFromTemplate(
                if (isGreek) template.bodyEl else template.bodyEn,
                mapOf(
                    "sender_name" to (caseRecord.facts["sender_name"]?.value ?: "[ΟΝΟΜΑ / NAME]"),
                    "sender_contact" to (caseRecord.facts["sender_contact"]?.value ?: "[EMAIL / ΤΗΛ]"),
                    "recipient_name" to (if (isGreek) authority?.nameEl ?: "" else authority?.nameEn ?: ""),
                    "order_ref" to (caseRecord.facts["order_ref"]?.value ?: "[ΑΡ. ΑΝΑΦΟΡΑΣ]"),
                    "event_date" to (caseRecord.facts["event_date"]?.takeIf { it.provenance == FactProvenance.USER_CONFIRMED }?.value ?: "[ΗΜΕΡΟΜΗΝΙΑ]"),
                    "desired_remedy" to (caseRecord.facts["desired_remedy"]?.value ?: "[ΑΙΤΗΜΑ]"),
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
    var confirmClose by remember { mutableStateOf(false) }
    val leave = { if (draftText != original) confirmLeave = true else onDismiss() }

    var recipientInput by remember(caseRecord.id) {
        val defaultRec = when (procedure?.channel?.channelType) {
            "email_handoff" -> procedure.channel.officialEmail ?: ""
            else -> authority?.officialUrl ?: ""
        }
        mutableStateOf(defaultRec)
    }

    var consentChecked by remember { mutableStateOf(false) }
    var protocolInput by remember { mutableStateOf("") }
    var showConsentPreview by remember { mutableStateOf(false) }
    var redactTarget by remember { mutableStateOf<EvidenceItem?>(null) }

    // Whenever draft or recipient changes, invalidate consent checkbox per PDF B/26!
    LaunchedEffect(draftText, recipientInput, caseRecord.evidence, catalog.catalogVersion, showConsentPreview) {
        consentChecked = false
    }

    val evidencePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "evidence_file"
            app.vaultStore.importEvidence(uri, name, mime).onSuccess { item ->
                val updated = caseRecord.copy(
                    evidence = caseRecord.evidence + item,
                    timeline = caseRecord.timeline + TimelineEntry(
                        id = UUID.randomUUID().toString(),
                        timestampIso = Instant.now().toString(),
                        title = if (isGreek) "Προσθήκη αποδεικτικού" else "Evidence added",
                        note = item.displayName
                    ),
                    updatedAtIso = Instant.now().toString()
                )
                if (!onUpdateCase(updated)) return@onSuccess
            }.onFailure {
                Toast.makeText(context, it.message ?: "Import failed", Toast.LENGTH_SHORT).show()
            }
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
                    TextButton(onClick = {
                        if (isPro) evidencePicker.launch(arrayOf("image/*", "application/pdf"))
                        else onOpenProUpgrade()
                    }) {
                        Icon(if (isPro) Icons.Default.AttachFile else Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isGreek) "Προσθήκη" else "Add")
                    }
                }
                if (caseRecord.evidence.isNotEmpty()) {
                    caseRecord.evidence.forEach { ev ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ev.displayName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(
                                        (if (ev.isRedactedCopy) (if (isGreek) "Αντίγραφο με απόκρυψη" else "Redacted copy")
                                            else if (isGreek) "Πρωτότυπο" else "Original") + " • sha256:${ev.sha256.take(10)}…",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                if (ev.mimeType.startsWith("image/") && isPro) {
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
                if (!reviewed) Notice(if (isGreek) "Οι σημειώσεις μένουν εδώ. Αποστολή και υπολογισμός προθεσμιών παραμένουν ανενεργά μέχρι την επαλήθευση."
                    else "You can keep notes here. Handoff and deadline calculations are unavailable pending review.")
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
                    if (isGreek) "Προσχέδιο και σημειώσεις" else "Draft and notes",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { session.editing = it.take(100_000) },
                    label = { Text(if (isGreek) "Ιδιωτικές σημειώσεις" else "Private notes") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.bodySmall
                )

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

                // Local deadline reminder (Pro + ONLY verified deadline)
                if (reviewed && caseRecord.state != CaseState.CLOSED && procedure.deadlineRule != null) {
                    val trigger = caseRecord.facts["event_date"]?.takeIf { it.provenance == FactProvenance.USER_CONFIRMED }?.value?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    val calc = DeadlineCalculator.calculate(procedure.deadlineRule, trigger, catalogFresh = CatalogFreshnessGuard.isFresh(catalog))
                    if (calc.dueDate != null && calc.isVerified) {
                        OutlinedButton(
                            onClick = {
                                if (!isPro) {
                                    onOpenProUpgrade()
                                } else {
                                    val scheduled = DeadlineReminderWorker.scheduleIfVerified(
                                        context, caseRecord.id, caseRecord.title, calc.dueDate!!, true
                                    )
                                    Toast.makeText(
                                        context,
                                        if (scheduled) (if (isGreek) "Υπενθύμιση προγραμματίστηκε (${calc.dueDate})" else "Reminder scheduled (${calc.dueDate})")
                                        else (if (isGreek) "Η προθεσμία είναι σε ≤3 ημέρες ή παρήλθε" else "Deadline is within 3 days or passed"),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(if (isPro) Icons.Default.Alarm else Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isGreek) "Υπενθύμιση (${calc.dueDate})" else "Remind (${calc.dueDate})")
                        }
                    } else {
                        Text(
                            if (isGreek) "Δεν επιβεβαιώθηκε προθεσμία." else "No verified deadline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (canHandOff && caseRecord.state != CaseState.CLOSED) {
                    HorizontalDivider()

                    // Explicit Handoff Consent Gate
                    Text(
                        if (isGreek) "Ασφαλής Μετάβαση (Ρητή Συγκατάθεση)" else "Safe Handoff (Explicit Consent Gate)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = recipientInput,
                        onValueChange = { recipientInput = it },
                        label = { Text(if (isGreek) "Επίσημος παραλήπτης / URL" else "Official recipient / URL") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        onClick = { showConsentPreview = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = canHandOff && recipientInput.isNotBlank() && !caseRecord.awaitingReconciliation &&
                            caseRecord.state in setOf(CaseState.DRAFT, CaseState.READY, CaseState.FAILED, CaseState.APPROVED)
                    ) {
                        Text(if (isGreek) "Προεπισκόπηση & Επιβεβαίωση Μετάβασης" else "Preview & Confirm Handoff")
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
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                val updated = caseRecord.reconcile(CaseState.CONFIRMED, protocolInput).copy(
                                    timeline = caseRecord.timeline + TimelineEntry(
                                        id = UUID.randomUUID().toString(),
                                        timestampIso = Instant.now().toString(),
                                        title = if (isGreek) "Επιβεβαιώθηκε υποβολή" else "Submission confirmed",
                                        note = "Protocol: ${protocolInput.ifBlank { "-" }} (user_entered)",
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
        text = { Text(if (isGreek) "Οι σημειώσεις θα αποθηκευτούν και οι υπενθυμίσεις θα σταματήσουν. Το κλείσιμο είναι οριστικό."
            else "Notes will be saved and reminders stopped. This case cannot be reopened.") },
        confirmButton = {
            TextButton(onClick = {
                if (!caseRecord.awaitingReconciliation && caseRecord.state.canTransitionTo(CaseState.CLOSED) &&
                    onUpdateCase(caseRecord.copy(state = CaseState.CLOSED, savedDraft = draftText,
                        reminderEnabled = false, updatedAtIso = Instant.now().toString()))) {
                    androidx.work.WorkManager.getInstance(context).cancelUniqueWork("deadline_${caseRecord.id}")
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
        AlertDialog(
            onDismissRequest = { showConsentPreview = false },
            title = { Text(if (isGreek) "Επιβεβαίωση Παραλήπτη & Περιεχομένου" else "Confirm Recipient & Payload") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text((if (isGreek) "Παραλήπτης • " else "Recipient • ") + recipientInput, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    Text((if (isGreek) "Κανάλι • " else "Channel • ") + procedure.channel.channelType, style = MaterialTheme.typography.bodySmall)
                    Text(if (isGreek) "Δεν αποστέλλονται συνημμένα." else "No evidence files will be attached.")
                    Text(draftText, style = MaterialTheme.typography.bodySmall)
                    Text("SHA-256 Consent Hash: ${previewHash.take(20)}…", style = MaterialTheme.typography.labelSmall)
                    Text(
                        if (isGreek) "Σημείωση: Το άνοιγμα του browser ή email client ΔΕΝ αποτελεί υποβολή. Θα καταγραφεί ως HANDOFF."
                        else "Note: Opening browser or mail client does NOT prove submission. Case will move to HANDOFF.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = consentChecked, onCheckedChange = { consentChecked = it })
                        Text(
                            if (isGreek) "Έλεγξα παραλήπτη, περιεχόμενο και συνημμένα."
                            else "I verified recipient, content, and attachments.",
                            style = MaterialTheme.typography.bodySmall
                        )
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
                            is HandoffDecision.Blocked -> {
                                Toast.makeText(context, "${decision.reasonCode}: ${decision.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) {
                    Text(if (isGreek) "Άνοιγμα Επίσημου Καναλιού" else "Launch Official Channel")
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
            DisposableEffect(bmp) { onDispose { bmp.recycle() } }
            RedactionDialog(
                bitmap = bmp,
                isGreek = isGreek,
                onDismiss = { redactTarget = null },
                onSaveCopy = { boxes ->
                    app.vaultStore.saveRedactedCopy(target, bmp, boxes).onSuccess { redacted ->
                        val saved = onUpdateCase(
                            caseRecord.copy(
                                evidence = caseRecord.evidence + redacted,
                                updatedAtIso = Instant.now().toString()
                            )
                        )
                        if (saved) redactTarget = null
                    }.onFailure {
                        Toast.makeText(context, it.message ?: "Redaction failed", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }
    }
}

fun openVerifiedUrl(context: Context, url: String, authority: AuthorityRecord) {
    if (!DomainAllowlistValidator.isAllowedUrl(url, authority)) {
        Toast.makeText(context, "Blocked unverified URL: $url", Toast.LENGTH_LONG).show()
        return
    }
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    }.onFailure {
        Toast.makeText(context, "Could not open browser", Toast.LENGTH_SHORT).show()
    }
}

package gr.myrights.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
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
import androidx.core.content.FileProvider
import gr.myrights.adapters.DomainAllowlistValidator
import gr.myrights.adapters.HandoffDecision
import gr.myrights.adapters.HandoffRequest
import gr.myrights.adapters.SubmissionSafetyGate
import gr.myrights.app.MyRightsApplication
import gr.myrights.app.export.PdfExporter
import gr.myrights.app.reminders.DeadlineReminderWorker
import gr.myrights.app.ui.theme.EmergencyRed
import gr.myrights.app.ui.theme.ProGold
import gr.myrights.domain.*
import gr.myrights.inference.DeterministicFallbackEngine
import gr.myrights.rules.DeadlineCalculator
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@Composable
fun CaseDetailDialog(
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
    val procedure = catalog.procedureById(caseRecord.procedureId)
    val authority = catalog.authorityById(caseRecord.authorityId)
    val template = procedure?.templateId?.let { catalog.templateById(it) }
    val engine = remember { DeterministicFallbackEngine() }

    var draftText by remember(caseRecord.id) {
        val base = if (template != null) {
            engine.draftFromTemplate(
                if (isGreek) template.bodyEl else template.bodyEn,
                mapOf(
                    "sender_name" to (caseRecord.facts["sender_name"]?.value ?: "[ΟΝΟΜΑ / NAME]"),
                    "sender_contact" to (caseRecord.facts["sender_contact"]?.value ?: "[EMAIL / ΤΗΛ]"),
                    "recipient_name" to (if (isGreek) authority?.nameEl ?: "" else authority?.nameEn ?: ""),
                    "order_ref" to (caseRecord.facts["order_ref"]?.value ?: "[ΑΡ. ΑΝΑΦΟΡΑΣ]"),
                    "event_date" to (caseRecord.facts["event_date"]?.value ?: "[ΗΜΕΡΟΜΗΝΙΑ]"),
                    "desired_remedy" to (caseRecord.facts["desired_remedy"]?.value ?: "[ΑΙΤΗΜΑ]"),
                    "summary" to caseRecord.description,
                    "today" to LocalDate.now().toString()
                )
            )
        } else {
            caseRecord.description
        }
        mutableStateOf(base)
    }

    var recipientInput by remember(caseRecord.id) {
        val defaultRec = when (procedure?.channel?.channelType) {
            "email_handoff" -> authority?.officialEmail ?: ""
            else -> authority?.officialUrl ?: ""
        }
        mutableStateOf(defaultRec)
    }

    var consentChecked by remember { mutableStateOf(false) }
    var protocolInput by remember { mutableStateOf("") }
    var showConsentPreview by remember { mutableStateOf(false) }
    var redactTarget by remember { mutableStateOf<EvidenceItem?>(null) }

    // Whenever draft or recipient changes, invalidate consent checkbox per PDF B/26!
    LaunchedEffect(draftText, recipientInput, caseRecord.evidence.size) {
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(caseRecord.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "${caseRecord.state} • ${if (isGreek) authority?.nameEl ?: "" else authority?.nameEn ?: ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Non-lawyer / deadline warning if applicable
                if (procedure?.lawyerRecommended == true) {
                    Surface(color = Color(0xFFFFF3E0), shape = MaterialTheme.shapes.small) {
                        Text(
                            if (isGreek) "Συνιστάται έλεγχος από δικηγόρο (κρίσιμες/αποκλειστικές προθεσμίες ή σύνθετη υπόθεση)."
                            else "Consulting a Greek lawyer is recommended (strict procedural deadline or complex matter).",
                            modifier = Modifier.padding(8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF7A4100)
                        )
                    }
                }

                // Evidence vault section (Pro)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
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
                                        "${if (ev.isRedactedCopy) "REDACTED COPY" else "ORIGINAL"} • sha256:${ev.sha256.take(10)}…",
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

                // Draft editor
                Text(
                    if (isGreek) "Προσχέδιο αιτήματος (Deterministic)" else "Claim Draft (Deterministic)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.bodySmall
                )

                // Copy / PDF export / Reminder actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("MyRightsGR Draft", draftText))
                            Toast.makeText(context, if (isGreek) "Αντιγράφηκε" else "Copied", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isGreek) "Αντιγραφή" else "Copy", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            if (!isPro) {
                                onOpenProUpgrade()
                                return@Button
                            }
                            runCatching {
                                val file = PdfExporter.exportCasePdf(context, caseRecord, procedure, authority, draftText, isGreek)
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(share, "Export PDF"))
                            }.onFailure {
                                Toast.makeText(context, it.message ?: "PDF error", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = if (isPro) MaterialTheme.colorScheme.primary else ProGold)
                    ) {
                        Text(if (isGreek) "PDF" else "PDF", maxLines = 1)
                    }
                }

                // Local deadline reminder (Pro + ONLY verified deadline)
                if (procedure?.deadlineRule != null) {
                    val trigger = caseRecord.facts["event_date"]?.value?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    val calc = DeadlineCalculator.calculate(procedure.deadlineRule, trigger, catalogFresh = true)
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
                            if (isGreek) "Προθεσμία: ${procedure.deadlineRule!!.noteEl}" else "Deadline: ${procedure.deadlineRule!!.noteEn}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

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
                    enabled = procedure != null && authority != null &&
                        caseRecord.submissions.lastOrNull()?.state != CaseState.UNKNOWN
                ) {
                    Text(if (isGreek) "Προεπισκόπηση & Επιβεβαίωση Μετάβασης" else "Preview & Confirm Handoff")
                }

                if (caseRecord.submissions.lastOrNull()?.state == CaseState.UNKNOWN) {
                    Surface(color = Color(0xFFFFEBEE), shape = MaterialTheme.shapes.small) {
                        Text(
                            if (isGreek) "Η τελευταία αποστολή έχει κατάσταση UNKNOWN. Επιβεβαιώστε χειροκίνητα πριν ξαναπροσπαθήσετε (αποφυγή διπλοϋποβολής)."
                            else "Last submission state is UNKNOWN. Reconcile manually before retrying to prevent duplicate filing.",
                            modifier = Modifier.padding(8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = EmergencyRed
                        )
                    }
                }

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
                            val updated = caseRecord.copy(
                                state = CaseState.CONFIRMED,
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
                        val updated = caseRecord.copy(
                            state = CaseState.UNKNOWN,
                            updatedAtIso = Instant.now().toString()
                        )
                        if (onUpdateCase(updated)) consentChecked = false
                    }) { Text("UNKNOWN") }
                }

                TextButton(
                    onClick = { onDeleteCase(caseRecord.id) },
                    colors = ButtonDefaults.textButtonColors(contentColor = EmergencyRed)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isGreek) "Οριστική διαγραφή φακέλου" else "Permanently delete case")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(if (isGreek) "Κλείσιμο" else "Close") }
        }
    )

    // Explicit SHA-256 Consent Preview Dialog
    if (showConsentPreview && procedure != null && authority != null) {
        val hashes = caseRecord.evidence.map { it.sha256 }
        val previewHash = ConsentToken.computePayloadHash(recipientInput, draftText, hashes, catalog.catalogVersion)
        AlertDialog(
            onDismissRequest = { showConsentPreview = false },
            title = { Text(if (isGreek) "Επιβεβαίωση Παραλήπτη & Περιεχομένου" else "Confirm Recipient & Payload") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Recipient: $recipientInput", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    Text("Channel: ${procedure.channel.channelType}", style = MaterialTheme.typography.bodySmall)
                    Text("Attachments: ${hashes.size}", style = MaterialTheme.typography.bodySmall)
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
                            allowUserSuppliedMerchantEmail = (procedure.channel.channelType == "email_handoff")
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
                                    Toast.makeText(context, "No app found to open link", Toast.LENGTH_SHORT).show()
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
        val bytes = remember(target.id) { app.vaultStore.readEvidenceBytes(target) }
        val bmp = remember(target.id) { bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
        if (bmp != null) {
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

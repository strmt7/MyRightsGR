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
import gr.myrights.adapters.DraftFields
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
        if (greek) "Για να προχωρήσετε, πρέπει πρώτα να ελεγχθούν ξανά τα στοιχεία της διαδικασίας."
        else tr("The details for this procedure need to be checked before you can continue.")
    "PREVIOUS_STATE_UNKNOWN" ->
        if (greek) "Πριν δοκιμάσετε ξανά, ελέγξτε αν ολοκληρώθηκε η προηγούμενη υποβολή."
        else tr("Check whether your last submission went through before trying again.")
    "CASE_NOT_APPROVED", "MISSING_CONSENT", "CONSENT_HASH_MISMATCH" ->
        if (greek) "Ελέγξτε ξανά τον παραλήπτη και το κείμενο. Χρειάζεται νέα επιβεβαίωση."
        else tr("Check the recipient and draft again, then confirm.")
    "CATALOG_MISMATCH" ->
        if (greek) "Ελέγξτε αν η διαδικασία και ο φορέας συμφωνούν με τα στοιχεία του καταλόγου."
        else tr("Check that the procedure and authority match the current directory.")
    "DOMAIN_NOT_ALLOWLISTED" ->
        if (greek) "Η διεύθυνση δεν έγινε δεκτή. Ελέγξτε τον επίσημο σύνδεσμο του φορέα."
        else tr("This link could not be verified. Check the authority’s official web address.")
    "DRAFT_INCOMPLETE" -> if (greek)
        "Συμπληρώστε τα πεδία σε αγκύλες ή αφαιρέστε όσα δεν χρειάζονται πριν ανοίξετε το email."
        else tr("Fill in the fields in brackets or remove the ones you don’t need before opening email.")
    "EMAIL_NOT_ALLOWLISTED" ->
        if (greek) "Ελέγξτε το email του παραλήπτη. Συμπληρώστε μόνο μία διεύθυνση."
        else tr("Check the email address. You can enter only one recipient.")
    "AUTO_SUBMIT_FORBIDDEN" ->
        if (greek) "Η εφαρμογή δεν υποβάλλει αιτήματα αυτόματα." else tr("This app doesn’t submit requests automatically.")
    else -> if (greek) "Αυτός ο τρόπος επικοινωνίας δεν είναι διαθέσιμος." else tr("This contact method is unavailable.")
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
    val archived = caseRecord.state == CaseState.CLOSED
    val canHandOff = !archived && reviewed && ReviewPolicy.handoff(catalog, procedure)
    val template = if (reviewed) ReviewPolicy.draftTemplate(catalog, procedure) else null
    var confirmDelete by remember(caseRecord) { mutableStateOf(false) }
    val engine = remember { DeterministicFallbackEngine() }

    val original = remember(caseRecord.id, caseRecord.savedDraft, isGreek, template) {
        fun confirmed(key: String) = caseRecord.facts[key]?.takeIf {
            it.key == key && it.provenance == FactProvenance.USER_CONFIRMED
        }?.value
        val base = if (template != null) {
            engine.draftFromTemplate(
                if (isGreek) template.bodyEl else translatedLines(template.bodyEn),
                mapOf(
                    "sender_name" to (confirmed("sender_name") ?: if (isGreek) "[ΟΝΟΜΑΤΕΠΩΝΥΜΟ]" else tr("[FULL NAME]")),
                    "sender_contact" to (confirmed("sender_contact") ?: if (isGreek) "[EMAIL Ή ΤΗΛΕΦΩΝΟ]" else tr("[EMAIL OR PHONE]")),
                    "recipient_name" to (if (isGreek) "[ΕΠΩΝΥΜΙΑ Ή ΟΝΟΜΑ]" else tr("[NAME OR ORGANISATION]")),
                    "order_ref" to (confirmed("order_ref") ?: if (isGreek) "[ΑΡΙΘΜΟΣ ΠΑΡΑΓΓΕΛΙΑΣ Ή ΑΝΑΦΟΡΑΣ]" else tr("[ORDER OR REFERENCE NUMBER]")),
                    "event_date" to (confirmed("event_date")?.let(::canonicalDate)?.let { displayDate(it, isGreek) } ?: if (isGreek) "[ΗΜΕΡΟΜΗΝΙΑ]" else tr("[DATE]")),
                    "desired_remedy" to (confirmed("desired_remedy") ?: if (isGreek) "[ΤΙ ΖΗΤΑΤΕ]" else tr("[WHAT YOU ARE ASKING FOR]")),
                    "summary" to caseRecord.description,
                    "today" to displayDate(LocalDate.now().toString(), isGreek)
                )
            )
        } else {
            caseRecord.description
        }
        caseRecord.savedDraft ?: base
    }
    val draft = remember(session, caseRecord.id, archived, original) {
        if (archived) CaseDraft(original) else session.editing?.withOriginal(original) ?: CaseDraft(original)
    }
    SideEffect {
        if (session.caseId == caseRecord.id) session.editing = draft.takeUnless { archived }
    }
    val draftText = draft.field.text.toString()
    val formLimit = procedure?.let { ReviewPolicy.formSummaryLimit(catalog, it) }
    val unfinished = remember(draftText) { DraftFields.unfinished(draftText) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmClose by remember(caseRecord) { mutableStateOf(false) }
    val leave = { if (draftText != original) confirmLeave = true else onDismiss() }

    var recipientInput by remember(caseRecord.id) {
        val defaultRec = when (procedure?.channel?.channelType) {
            "email_handoff" -> procedure.channel.officialEmail ?: ""
            else -> procedure?.channel?.officialUrl.orEmpty()
        }
        mutableStateOf(defaultRec)
    }

    var consentChecked by remember(caseRecord) { mutableStateOf(false) }
    var protocolInput by remember { mutableStateOf("") }
    var showConsentPreview by remember(caseRecord) { mutableStateOf(false) }
    val redaction = session.redaction

    // Whenever draft or recipient changes, invalidate consent checkbox per PDF B/26!
    LaunchedEffect(draftText, recipientInput, caseRecord.evidence, catalog.catalogVersion, showConsentPreview) {
        consentChecked = false
    }

    val scope = rememberCoroutineScope()
    var processing by remember { mutableStateOf(false) }
    val currentRecord by rememberUpdatedState(caseRecord)
    val entitled by rememberUpdatedState(isPro)
    fun attach(edit: RedactionSelection? = null, prepare: () -> Result<EvidenceItem>) {
        if (processing || !entitled) return
        val copy = edit != null
        if (edit != null && (redaction.active !== edit || edit.source(currentRecord, entitled) == null)) return
        processing = true
        scope.launch {
            try {
                val saved = app.vaultStore.attach(prepare) commit@{ item ->
                    val record = currentRecord
                    if (!entitled || record.id != caseRecord.id || record.state == CaseState.CLOSED) return@commit false
                    if (edit != null) {
                        val source = edit.source(record, entitled) ?: return@commit false
                        if (redaction.active !== edit || source.id != item.originalEvidenceId) return@commit false
                    }
                    val now = Instant.now().toString()
                    val title = if (copy) (if (isGreek) "Αποθηκεύτηκε αντίγραφο με απόκρυψη στοιχείων" else tr("Saved a copy with details hidden"))
                        else if (isGreek) "Προστέθηκε αποδεικτικό" else tr("Evidence added")
                    onUpdateCase(record.copy(
                        evidence = record.evidence + item,
                        timeline = record.timeline + TimelineEntry(UUID.randomUUID().toString(), now, title, item.displayName,
                            provenance = if (copy) "redacted_copy" else "evidence_added"),
                        updatedAtIso = now
                    ))
                }
                if (saved && edit != null) redaction.clear(edit)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(context, if (isGreek) "Το αρχείο δεν αποθηκεύτηκε. Ελέγξτε τις άδειες και τον διαθέσιμο χώρο."
                    else tr("Couldn’t save the file. Check permissions and free space."), Toast.LENGTH_LONG).show()
            } finally {
                processing = false
            }
        }
    }

    val evidencePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && isPro) attach {
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val name = uri.lastPathSegment?.substringAfterLast('/')?.take(160) ?: "evidence_file"
            app.vaultStore.importEvidence(uri, name, mime)
        }
    }

    PageDialog(if (isGreek) "Στοιχεία υπόθεσης" else tr("Case details"), isGreek, leave) {
        // Use the page window's manager. Otherwise returning from a confirmation
        // can bring the editor and keyboard back over the action just selected.
        val pageFocus = androidx.compose.ui.platform.LocalFocusManager.current
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pageInsets),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(caseRecord.state.display(isGreek), style = fonts.labelLarge, color = colors.primary)
            val heading = procedure?.let { if (isGreek) it.titleEl else tr(it.titleEn) } ?: caseRecord.title
            Text(caseRecord.privateLabel.ifBlank { heading }, style = fonts.headlineMedium)
            if (caseRecord.privateLabel.isNotBlank()) Text(heading, style = fonts.titleMedium)
            if (procedure == null || authority == null) {
                Notice(if (isGreek) "Τα στοιχεία της υπόθεσης δεν αντιστοιχούν στον τρέχοντα κατάλογο. Δείτε τους διαθέσιμους οδηγούς στην Αρχική."
                    else tr("The details in this case don’t match the current directory. Go to Home to see your options."))
            } else if (procedure.hasAuthorityDestination) {
                Text(if (isGreek) authority.nameEl else tr(authority.nameEn), style = fonts.bodyMedium)
            }
            CasePreparation(caseRecord, catalog, session, isGreek, onUpdateCase)
            if (caseRecord.description.isNotBlank() && caseRecord.savedDraft != null && caseRecord.description != caseRecord.savedDraft) Panel {
                Text(caseRecord.description, style = fonts.bodyMedium)
            }
            Panel {
                // Non-lawyer / deadline warning if applicable
                if (procedure?.lawyerRecommended == true) {
                    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.small) {
                        Text(
                            if (isGreek) "Καλό είναι να συμβουλευτείτε δικηγόρο στην Ελλάδα. Η υπόθεση μπορεί να είναι σύνθετη ή να ισχύουν αυστηρές προθεσμίες."
                            else tr("Consider speaking to a lawyer in Greece. Your case may be complex or have strict deadlines."),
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
                        if (isGreek) "Αποδεικτικά (${caseRecord.evidence.size})" else tr("Evidence ({0})", caseRecord.evidence.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(enabled = !processing && caseRecord.state != CaseState.CLOSED, onClick = {
                        if (!isPro) onOpenProUpgrade()
                        else try {
                            evidencePicker.launch(arrayOf("image/*", "application/pdf"))
                        } catch (_: android.content.ActivityNotFoundException) {
                            Toast.makeText(context, if (isGreek) "Δεν ανοίγει η εφαρμογή διαχείρισης αρχείων."
                                else tr("Your device can’t open the file browser."), Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(if (isPro) Icons.Default.AttachFile else Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isGreek) "Προσθήκη αρχείου" else tr("Add file"))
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
                                        (if (ev.isRedactedCopy) (if (isGreek) "Αντίγραφο με απόκρυψη στοιχείων" else tr("Edited copy"))
                                            else if (isGreek) "Πρωτότυπο" else tr("Original")) + " • SHA-256 ${ev.sha256.take(10)}…",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                if (ev.mimeType.startsWith("image/") && isPro && caseRecord.state != CaseState.CLOSED) {
                                    TextButton(onClick = { redaction.open(caseRecord.id, ev) }) {
                                        Text(if (isGreek) "Απόκρυψη στοιχείων" else tr("Hide details"))
                                    }
                                }
                            }
                        }
                    }
                }

            }
            Panel {
                CaseJournal(caseRecord, catalog, isGreek, isPro, onUpdateCase, onOpenProUpgrade)
                if (!archived && !canHandOff) Notice(if (isGreek) "Το κείμενό σας μένει εδώ. Πριν το στείλετε, ελέγξτε πώς γίνεται η υποβολή και αν υπάρχει προθεσμία."
                    else tr("Your draft stays here. Before you send it, check where it needs to go and whether there’s a deadline."))
                if (procedure == null) Text(if (isGreek) "Ο αρχικός οδηγός δεν είναι διαθέσιμος σε αυτή την έκδοση." else tr("The original guide is unavailable in this version."), style = fonts.labelSmall)
                if (procedure != null) {
                    var sources by remember { mutableStateOf(false) }
                    TextButton({ sources = !sources }) {
                        Text(if (isGreek) "Πηγές για τη διαδικασία" else tr("Sources for this procedure"))
                        DisclosureArrow(sources)
                    }
                    Disclosure(sources) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val walk = currentWalkthrough(procedure, catalog)
                            GuideAdvice(procedure, catalog, isGreek, walk)
                            References(procedure, catalog, isGreek, walk)
                        }
                    }
                }
            }
            Panel {
                // Draft editor
                Text(
                    if (isGreek) "Το προσχέδιό σας" else tr("Your draft"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                CaseDraftField(draft.field, archived, draftPrompt(caseRecord.procedureId, isGreek), isGreek, formLimit)
                Text(if (isGreek) "Αν αποθηκεύσετε PDF ή ZIP, το αρχείο θα περιέχει ό,τι γράψετε εδώ."
                    else tr("Anything you write here will appear in the PDF or ZIP you save."), style = fonts.bodySmall)

                if (unfinished && !archived) {
                    Notice(if (isGreek) "Υπάρχουν ακόμη πεδία σε αγκύλες. Συμπληρώστε τα ή αφαιρέστε όσα δεν χρειάζονται."
                        else tr("Some fields are still in brackets. Fill them in or remove the ones you don’t need."))
                }

                // Copy / PDF export / Reminder actions
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val content = draft.field.copyRange(allowSelection = formLimit != null)
                            val clip = ClipData.newPlainText("MyRightsGR Draft", content)
                            clip.description.extras = android.os.PersistableBundle().apply {
                                putBoolean("android.content.extra.IS_SENSITIVE", true)
                            }
                            cb.setPrimaryClip(clip)
                            Toast.makeText(context, if (isGreek) "Το κείμενο αντιγράφηκε." else tr("Text copied."), Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        val selection = formLimit != null && !draft.field.selection.collapsed
                        Text(when {
                            selection && isGreek -> "Αντιγραφή επιλογής"
                            selection -> tr("Copy selection")
                            isGreek -> "Αντιγραφή"
                            else -> tr("Copy")
                        })
                    }
                    if (!archived) TextButton(onClick = {
                        if (onUpdateCase(caseRecord.copy(savedDraft = draftText, updatedAtIso = Instant.now().toString()))) {
                            Toast.makeText(context, if (isGreek) "Το προσχέδιο αποθηκεύτηκε." else tr("Draft saved."), Toast.LENGTH_SHORT).show()
                        }
                    }) { Text(if (isGreek) "Αποθήκευση" else tr("Save draft")) }
                }
                if (sameVersion && procedure != null && authority != null && procedure.authorityId == authority.id) {
                    ExportControls(app.vaultStore, caseRecord, procedure, authority, draftText, isGreek, isPro, onOpenProUpgrade)
                }

                if (caseRecord.state != CaseState.CLOSED) {
                    ReminderControls(caseRecord, catalog, isGreek, isPro, onUpdateCase, onOpenProUpgrade)
                }

                if (canHandOff) {
                    HorizontalDivider()

                    // Explicit Handoff Consent Gate
                    val email = procedure.channel.channelType == "email_handoff"
                    Text(
                        if (email) (if (isGreek) "Επικοινωνία με email" else tr("Contact by email"))
                        else if (isGreek) "Στον ιστότοπο του φορέα" else tr("Use the official website"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(if (email) {
                        if (isGreek) "Μόλις επιβεβαιώσετε τα στοιχεία, το προσχέδιο θα ανοίξει στην εφαρμογή email. Εσείς αποφασίζετε αν θα το στείλετε."
                        else tr("Once you confirm, your draft opens in your email app. You decide whether to send it.")
                    } else if (isGreek) "Θα ανοίξει μόνο η ιστοσελίδα. Αν χρειαστείτε το κείμενο εκεί, αντιγράψτε το πρώτα."
                        else tr("Only the website will open. Copy your draft first if you need it there."), style = fonts.bodySmall)
                    OutlinedTextField(
                        value = recipientInput,
                        readOnly = !email,
                        onValueChange = { recipientInput = it },
                        label = { Text(if (email) {
                            if (isGreek) "Email παραλήπτη" else tr("Recipient email")
                        } else if (isGreek) "Επίσημος ιστότοπος" else tr("Official website")) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    if (email && draftText.isBlank()) {
                        Text(if (isGreek) "Γράψτε το κείμενο του email στο προσχέδιο." else tr("Write your email in the draft above."),
                            style = fonts.bodySmall)
                    }
                    Button(
                        onClick = { showConsentPreview = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = canHandOff && recipientInput.isNotBlank() && !caseRecord.awaitingReconciliation &&
                            (!email || (draftText.isNotBlank() && !unfinished)) &&
                            caseRecord.state in setOf(CaseState.DRAFT, CaseState.READY, CaseState.FAILED, CaseState.APPROVED)
                    ) {
                        Text(if (isGreek) "Έλεγχος στοιχείων" else tr("Review details"))
                    }
                }

                if (caseRecord.awaitingReconciliation) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small) {
                        Text(
                            if (isGreek) "Η υποβολή δεν έχει επιβεβαιωθεί. Ελέγξτε αν ολοκληρώθηκε πριν δοκιμάσετε ξανά, για να μην υποβάλετε το ίδιο αίτημα δύο φορές."
                            else tr("Submission hasn’t been confirmed. Check whether it went through before trying again to avoid sending it twice."),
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
                        if (isGreek) "Ολοκληρώθηκε η υποβολή;" else tr("Did your submission go through?"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = protocolInput,
                        onValueChange = { protocolInput = it },
                        label = { Text(if (isGreek) "Αριθμός πρωτοκόλλου ή αναφοράς" else tr("Reference or receipt number")) },
                        supportingText = {
                            Text(if (isGreek) "Χρειάζεται μόνο αν θέλετε να επιβεβαιώσετε την υποβολή."
                                else tr("You only need this number to confirm a successful submission."))
                        },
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
                                        title = if (isGreek) "Επιβεβαιώσατε την υποβολή" else tr("You confirmed the submission"),
                                        note = protocolInput,
                                        provenance = "reference_entered"
                                    ),
                                    updatedAtIso = Instant.now().toString()
                                )
                                if (onUpdateCase(updated)) protocolInput = ""
                            },
                            enabled = protocolInput.isNotBlank()
                        ) { Text(if (isGreek) "Ναι, ολοκληρώθηκε" else tr("Yes, I submitted it")) }

                        OutlinedButton(onClick = {
                            val updated = caseRecord.reconcile(CaseState.UNKNOWN).copy(
                                updatedAtIso = Instant.now().toString()
                            )
                            if (onUpdateCase(updated)) consentChecked = false
                        }) { Text(if (isGreek) "Δεν ξέρω ακόμη" else tr("I’m not sure yet")) }
                    }
                    TextButton(onClick = {
                        if (onUpdateCase(caseRecord.reconcile(CaseState.FAILED).copy(updatedAtIso = Instant.now().toString()))) {
                            consentChecked = false
                        }
                    }) { Text(if (isGreek) "Έλεγξα και δεν υποβλήθηκε" else tr("I checked and it didn’t go through")) }
                }

            }
            Panel {
                if (caseRecord.state.canTransitionTo(CaseState.CLOSED) && !caseRecord.awaitingReconciliation) {
                    OutlinedButton(onClick = { pageFocus.clearFocus(); confirmClose = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (isGreek) "Αρχειοθέτηση υπόθεσης" else tr("Archive case"))
                    }
                }
                TextButton(
                    onClick = { pageFocus.clearFocus(); confirmDelete = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isGreek) "Οριστική διαγραφή υπόθεσης" else tr("Permanently delete case"))
                }
            }
        }
    }

    if (confirmLeave) DecisionDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text(if (isGreek) "Να αποθηκευτούν οι αλλαγές σας;" else tr("Save your changes?")) },
        confirmButton = {
            TextButton(onClick = {
                if (onUpdateCase(caseRecord.copy(savedDraft = draftText, updatedAtIso = Instant.now().toString()))) onDismiss()
            }) { Text(if (isGreek) "Αποθήκευση" else tr("Save")) }
        },
        dismissButton = { TextButton(onDismiss) { Text(if (isGreek) "Έξοδος χωρίς αποθήκευση" else tr("Leave without saving")) } }
    )
    if (confirmClose) DecisionDialog(
        onDismissRequest = { confirmClose = false },
        title = { Text(if (isGreek) "Να αρχειοθετηθεί η υπόθεση;" else tr("Archive this case?")) },
        text = { Text(if (isGreek) "Το προσχέδιο θα αποθηκευτεί και οι υπενθυμίσεις θα σταματήσουν. Θα μπορείτε να διαβάσετε την υπόθεση, αλλά δεν θα μπορείτε να την αλλάξετε ή να την επαναφέρετε στις ενεργές. Η αρχειοθέτηση δεν επηρεάζει τυχόν αίτημά σας στον φορέα."
            else tr("Your draft will be saved and reminders will stop. You can still read this case, but you won’t be able to edit or reopen it. Archiving won’t affect any request you’ve submitted.")) },
        confirmButton = {
            TextButton(onClick = {
                if (!caseRecord.awaitingReconciliation && caseRecord.state.canTransitionTo(CaseState.CLOSED) &&
                    onUpdateCase(caseRecord.copy(state = CaseState.CLOSED, savedDraft = draftText,
                        reminderEnabled = false, updatedAtIso = Instant.now().toString()))) {
                    DeadlineReminderWorker.cancel(context, caseRecord.id)
                    onDismiss()
                }
            }) { Text(if (isGreek) "Αρχειοθέτηση" else tr("Archive case")) }
        },
        dismissButton = { TextButton({ confirmClose = false }) { Text(if (isGreek) "Άκυρο" else tr("Cancel")) } }
    )
    if (confirmDelete) DecisionDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(if (isGreek) "Να διαγραφούν οριστικά η υπόθεση και τα αποδεικτικά της;" else tr("Permanently delete this case and its evidence?")) },
        confirmButton = { TextButton(onClick = { onDeleteCase(caseRecord.id) }) { Text(if (isGreek) "Διαγραφή" else tr("Delete")) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(if (isGreek) "Άκυρο" else tr("Cancel")) } }
    )

    // Explicit SHA-256 Consent Preview Dialog
    if (showConsentPreview && canHandOff) {
        // Browser and mail handoff launchers do not transmit files.
        val hashes = emptyList<String>()
        val previewHash = ConsentToken.computePayloadHash(recipientInput, draftText, hashes, catalog.catalogVersion)
        val email = procedure.channel.channelType == "email_handoff"
        var blocked by remember(previewHash) { mutableStateOf<String?>(null) }
        AppAlertDialog(
            onDismissRequest = { showConsentPreview = false },
            title = { Text(if (isGreek) "Επιβεβαίωση στοιχείων" else tr("Confirm details")) },
            text = {
                val scroll = rememberScrollState()
                LaunchedEffect(blocked) {
                    if (blocked != null) scroll.scrollTo(scroll.maxValue)
                }
                Column(Modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val destination = if (email) {
                        if (isGreek) "Email παραλήπτη" else tr("Recipient email")
                    } else if (isGreek) "Ιστότοπος" else tr("Website")
                    Text("$destination · $recipientInput", style = fonts.bodySmall, fontWeight = FontWeight.Bold)
                    if (email) {
                        Text((if (isGreek) "Θέμα · " else tr("Subject · ")) + caseRecord.title, style = fonts.bodySmall)
                    } else {
                        Text(if (isGreek) "Το κείμενό σας δεν θα σταλεί στον ιστότοπο."
                            else tr("Your draft won’t be sent to the website."), style = fonts.bodySmall)
                    }
                    Text(if (isGreek) "Δεν θα επισυναφθούν αρχεία." else tr("No files will be attached."))
                    Text(draftText, style = MaterialTheme.typography.bodySmall)
                    Text((if (isGreek) "Αποτύπωμα κειμένου και παραλήπτη" else tr("Draft and recipient fingerprint")) + " · SHA-256 ${previewHash.take(20)}…",
                        style = fonts.labelSmall)
                    Text(
                        if (isGreek) "Η εφαρμογή δεν υποβάλλει το αίτημα για εσάς. Όταν επιστρέψετε, σημειώστε στην υπόθεση αν ολοκληρώθηκε η υποβολή."
                        else tr("Opening another app doesn’t submit your request. Come back here to record whether it went through."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(value = consentChecked, role = Role.Checkbox) { consentChecked = it },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Checkbox(checked = consentChecked, onCheckedChange = null)
                        Text(
                            if (email) {
                                if (isGreek) "Έλεγξα τον παραλήπτη και το κείμενο. Συμφωνώ να ανοίξει η εφαρμογή email."
                                else tr("I’ve checked the recipient and draft. I agree to open my email app.")
                            } else if (isGreek) "Έλεγξα τη διεύθυνση και το κείμενο. Συμφωνώ να ανοίξει ο ιστότοπος."
                                else tr("I’ve checked the address and draft. I agree to open the website."),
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
                                        if (isGreek) "Δεν άνοιξε η εφαρμογή." else tr("Couldn’t open the app."), Toast.LENGTH_SHORT).show()
                                }
                                showConsentPreview = false
                            }
                            is HandoffDecision.Blocked -> blocked = decision.reasonCode
                        }
                    }
                ) {
                    Text(if (email) {
                        if (isGreek) "Άνοιγμα εφαρμογής email" else tr("Open email app")
                    } else if (isGreek) "Άνοιγμα ιστοτόπου" else tr("Open website"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConsentPreview = false }) { Text(if (isGreek) "Άκυρο" else tr("Cancel")) }
            }
        )
    }

    // Copy-safe Redaction Dialog
    val edit = redaction.active
    val target = edit?.source(caseRecord, isPro)
    if (edit != null && target == null) SideEffect { redaction.clear(edit) }
    if (edit != null && target != null) key(edit) {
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
            AppAlertDialog(onDismissRequest = { redaction.clear(edit) }, text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
                confirmButton = { TextButton({ redaction.clear(edit) }) { Text(if (isGreek) "Άκυρο" else tr("Cancel")) } })
        }
        if (decoded?.isFailure == true) LaunchedEffect(target.id) {
            redaction.clear(edit)
            Toast.makeText(context, if (isGreek) "Η εικόνα δεν ανοίγει ή ξεπερνά τα 12 MP."
                else tr("The image couldn’t be opened or is larger than 12 MP."), Toast.LENGTH_LONG).show()
        }
        if (bmp != null) {
            // The background encoder keeps the bitmap alive even if rotation disposes the UI.
            RedactionDialog(
                bitmap = bmp,
                isGreek = isGreek,
                selection = edit,
                onDismiss = { if (!processing) redaction.clear(edit) },
                onSaveCopy = { boxes ->
                    attach(edit) { app.vaultStore.saveRedactedCopy(target, bmp, boxes) }
                }
            )
        }
    }
    if (processing) AppAlertDialog(
        onDismissRequest = {},
        title = { Text(if (isGreek) "Αποθήκευση αρχείου…" else tr("Saving file…")) },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
        confirmButton = {}
    )
}

fun openVerifiedUrl(context: Context, url: String, authority: AuthorityRecord) {
    val greek = context.resources.configuration.locales[0]?.language == "el"
    if (!DomainAllowlistValidator.isAllowedUrl(url, authority)) {
        Toast.makeText(context, if (greek) "Ο σύνδεσμος δεν επαληθεύτηκε και δεν άνοιξε." else tr("Couldn’t verify this link. It wasn’t opened."), Toast.LENGTH_LONG).show()
        return
    }
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    }.onFailure {
        Toast.makeText(context, if (greek) "Ο ιστότοπος δεν άνοιξε." else tr("Couldn’t open the website."), Toast.LENGTH_SHORT).show()
    }
}

internal fun draftPrompt(id: String, greek: Boolean): String {
    val prompts = when {
        "courier" in id -> "Πότε περιμένατε το δέμα; Τι σας είπε η εταιρεία;" to tr("When was the parcel due? What did the courier tell you?")
        "flight" in id || "eu261" in id -> "Ποια πτήση είχατε κλείσει; Τι άλλαξε στο ταξίδι σας;" to tr("Which flight did you book? How did your journey change?")
        "bank" in id || "hobis" in id -> "Ποια συναλλαγή ή χρέωση σας απασχολεί; Τι απάντησε η τράπεζα;" to tr("Which transaction or charge are you asking about? What did the bank say?")
        "telecom" in id || "energy" in id -> "Από πότε υπάρχει το πρόβλημα; Τι έχετε ζητήσει από τον πάροχο;" to tr("When did this start? What have you asked your provider to do?")
        "consumer" in id -> "Τι αγοράσατε; Τι πήγε στραβά και τι θα θέλατε να κάνει ο πωλητής;" to tr("What did you buy? What went wrong and how could the seller put it right?")
        "lease" in id -> "Τι συμφωνήσατε για το σπίτι; Τι συνέβη στη συνέχεια;" to tr("What did you agree about the property? What happened next?")
        else -> "Πότε ξεκίνησε το πρόβλημα; Τι έχετε δοκιμάσει μέχρι τώρα;" to tr("When did this start? What have you tried so far?")
    }
    return if (greek) prompts.first else prompts.second
}

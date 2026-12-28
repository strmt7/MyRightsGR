package gr.myrights.app.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import gr.myrights.app.security.VaultStore
import gr.myrights.app.export.ExportOutcome
import gr.myrights.domain.CaseRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class ReadbackUnavailable : Exception()

private data class BackupDocument(val uri: Uri, val restoring: Boolean)

@Composable
internal fun BackupControls(
    store: VaultStore, greek: Boolean, pro: Boolean, upgrade: () -> Unit,
    restored: (List<CaseRecord>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<BackupDocument?>(null) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val password = remember { TextFieldState() }
    val repeat = remember { TextFieldState() }
    fun clear() {
        password.clearText()
        repeat.clearText()
        selected = null
    }
    fun accept(result: androidx.activity.result.ActivityResult, restoring: Boolean) {
        if (result.resultCode != Activity.RESULT_OK) return
        val uri = result.data?.data
        if (uri?.scheme != ContentResolver.SCHEME_CONTENT) {
            problem = if (greek) "Δεν μπορέσαμε να ανοίξουμε το αρχείο. Επιλέξτε το ξανά." else tr("We couldn’t open the file. Please select it again.")
            return
        }
        selected = BackupDocument(uri, restoring)
    }
    // Register separate callbacks in a stable order. No mutable mode survives or needs
    // to survive recreation. A restore result must never enter the writer.
    val readPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        accept(it, restoring = true)
    }
    val writePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        accept(it, restoring = false)
    }
    fun choose(importing: Boolean) {
        if (!pro) return upgrade()
        problem = null
        val intent = Intent(if (importing) Intent.ACTION_OPEN_DOCUMENT else Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (importing) "*/*" else "application/octet-stream"
            putExtra(Intent.EXTRA_LOCAL_ONLY, true)
            if (!importing) putExtra(Intent.EXTRA_TITLE, "myrights-" + System.currentTimeMillis() + ".enc")
        }
        try {
            if (importing) readPicker.launch(intent) else writePicker.launch(intent)
        } catch (_: ActivityNotFoundException) {
            problem = if (greek) "Δεν ανοίγει η εφαρμογή διαχείρισης αρχείων." else tr("Your device can’t open the file browser.")
        }
    }

    OutlinedButton(onClick = { choose(false) }, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
        Text(if (greek) "Δημιουργία (Pro)" else tr("Back up (Pro)"))
    }
    OutlinedButton(onClick = { choose(true) }, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
        Text(if (greek) "Επαναφορά (Pro)" else tr("Restore (Pro)"))
    }
    problem?.let {
        Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
    val (uri, restore) = selected ?: return
    AppAlertDialog(
        onDismissRequest = { if (!busy) clear() },
        title = {
            Text(if (restore) {
                if (greek) "Επαναφορά από αντίγραφο" else tr("Restore from backup")
            } else if (greek) "Νέο αντίγραφο" else tr("New encrypted backup"))
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (restore) {
                    if (greek) "Οι υποθέσεις και τα αρχεία που έχετε ήδη δεν θα αλλάξουν. Αν βρεθεί έστω ένα διπλότυπο, η επαναφορά ακυρώνεται. Μετά την επαναφορά, ρυθμίστε ξανά τις υπενθυμίσεις σας."
                    else tr("Your existing cases and files won’t change. If any case or attachment is already here, the entire restore stops. Set up your reminders again after restoring.")
                } else {
                    if (greek) "Το αντίγραφο ασφαλείας περιλαμβάνει όλες τις υποθέσεις σας, τα πρωτότυπα αρχεία και τα επεξεργασμένα αντίγραφα. Φυλάξτε τον κωδικό χωριστά. Αν τον ξεχάσετε, δεν θα μπορείτε να τον ανακτήσετε."
                    else tr("This backup includes all your cases, original files and edited copies. Keep the password separate from the backup. If you forget it, you won’t be able to recover it.")
                })
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    SecretInput(password, if (greek) "Κωδικός αντιγράφου (12–256 χαρακτήρες)" else tr("Backup password (12–256 characters)"))
                    if (!restore) {
                        val mismatch = if (repeat.text.isNotEmpty() && !password.text.contentEquals(repeat.text)) {
                            if (greek) "Οι κωδικοί δεν ταιριάζουν." else tr("The passwords don’t match.")
                        } else null
                        SecretInput(repeat, if (greek) "Γράψτε ξανά τον κωδικό" else tr("Enter the password again"), mismatch)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = pro && !busy && password.text.length >= 12 && password.text.isNotBlank() && (restore || password.text.contentEquals(repeat.text)),
                onClick = {
                    val pass = CharArray(password.text.length) { password.text[it] }
                    password.clearText()
                    repeat.clearText()
                    busy = true
                    scope.launch {
                        try {
                            val cases = withContext(Dispatchers.IO) {
                                if (restore) {
                                    requireNotNull(context.contentResolver.openInputStream(uri)).use { store.restoreBackup(it, pass) }
                                } else {
                                    val outcome = writeAndCheckDocument(context, uri) { store.exportBackup(it, pass) }
                                    if (outcome == ExportOutcome.UNVERIFIED) throw ReadbackUnavailable()
                                    check(outcome == ExportOutcome.VERIFIED)
                                    null
                                }
                            }
                            if (cases != null) restored(cases)
                            val message = if (restore) {
                                if (greek) "Η επαναφορά ολοκληρώθηκε. Ορίστε ξανά τις υπενθυμίσεις σας."
                                else tr("Backup restored. Set up your reminders again.")
                            } else if (greek) "Το αντίγραφο αποθηκεύτηκε και ελέγχθηκε." else tr("Backup saved and verified.")
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: ReadbackUnavailable) {
                            problem = if (greek) "Δεν μπορέσαμε να ελέγξουμε αν αποθηκεύτηκε σωστά το αντίγραφο. Κρατήστε τα αρχικά δεδομένα και δοκιμάστε άλλη θέση αποθήκευσης."
                                else tr("We couldn’t verify the backup. Keep your original data and try saving the backup somewhere else.")
                        } catch (_: Exception) {
                            problem = if (restore) {
                                if (greek) "Η επαναφορά δεν ολοκληρώθηκε. Ελέγξτε τον κωδικό και το αρχείο. Βεβαιωθείτε ότι καμία υπόθεση ή συνημμένο του αντιγράφου δεν υπάρχει ήδη στη συσκευή σας."
                                else tr("We couldn’t restore this backup. Check the password and file, then look for any cases or attachments you already have.")
                            } else {
                                if (greek) "Το αντίγραφο δεν δημιουργήθηκε. Διαγράψτε τυχόν ημιτελές αρχείο και ελέγξτε τον διαθέσιμο χώρο."
                                else tr("We couldn’t create the backup. Delete any incomplete file and check how much storage space you have.")
                            }
                        } finally {
                            pass.fill('\u0000')
                            clear()
                            busy = false
                        }
                    }
                }
            ) {
                Text(if (restore) {
                    if (greek) "Επαναφορά" else tr("Restore")
                } else if (greek) "Δημιουργία αντιγράφου" else tr("Create backup"))
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { clear() }) { Text(if (greek) "Άκυρο" else tr("Cancel")) } }
    )
}

@Composable
private fun SecretInput(state: TextFieldState, label: String, validation: String? = null) {
    val borderColor = if (validation == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error
    // Announce the label with the secure input and leave its password semantics intact.
    Text(label, modifier = Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge)
    BasicSecureTextField(
        state = state,
        inputTransformation = InputTransformation.maxLengthReject(256),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .semantics {
                contentDescription = label
                if (validation != null) error(validation)
            }
            .border(1.dp, borderColor, MaterialTheme.shapes.small)
            .padding(14.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
    )
    if (validation != null) Text(validation, color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall)
}

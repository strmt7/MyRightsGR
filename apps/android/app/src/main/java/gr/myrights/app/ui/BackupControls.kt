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
            problem = if (greek) "Επιλέξτε ξανά το αρχείο." else "Please select the file again."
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
            problem = if (greek) "Δεν υπάρχει εφαρμογή επιλογής αρχείου." else "No file picker is available."
        }
    }

    OutlinedButton(onClick = { choose(false) }, modifier = Modifier.fillMaxWidth()) {
        Text(if (greek) "Κρυπτογραφημένο αντίγραφο (Pro)" else "Encrypted backup (Pro)")
    }
    OutlinedButton(onClick = { choose(true) }, modifier = Modifier.fillMaxWidth()) {
        Text(if (greek) "Επαναφορά αντιγράφου (Pro)" else "Restore backup (Pro)")
    }
    problem?.let {
        Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
    val (uri, restore) = selected ?: return
    AlertDialog(
        onDismissRequest = { if (!busy) clear() },
        title = { Text(if (restore) (if (greek) "Επαναφορά" else "Restore") else (if (greek) "Αντίγραφο" else "Backup")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (restore) {
                    if (greek) "Προσθήκη φακέλων και συνημμένων χωρίς αντικατάσταση. Τα διπλότυπα ακυρώνουν την εισαγωγή. Οι υπενθυμίσεις χρειάζονται νέο έλεγχο."
                    else "Add cases and evidence without replacing anything. Duplicate cases cancel the import. Recheck reminders after restoring."
                } else {
                    if (greek) "Περιλαμβάνει όλα τα πρωτότυπα και αντίγραφα. Φυλάξτε τη φράση χωριστά. Δεν υπάρχει ανάκτηση κωδικού."
                    else "Includes all originals and copies. Keep the passphrase separately. There is no password recovery."
                })
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    SecretInput(password, if (greek) "Φράση (12–256 χαρακτήρες)" else "Passphrase (12–256 characters)")
                    if (!restore) {
                        val mismatch = if (repeat.text.isNotEmpty() && !password.text.contentEquals(repeat.text)) {
                            if (greek) "Οι φράσεις δεν ταιριάζουν." else "The passphrases do not match."
                        } else null
                        SecretInput(repeat, if (greek) "Επανάληψη φράσης" else "Repeat passphrase", mismatch)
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
                            Toast.makeText(context, if (greek) "Η διαδικασία ολοκληρώθηκε." else "Backup operation complete.", Toast.LENGTH_SHORT).show()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: ReadbackUnavailable) {
                            problem = if (greek) "Το αντίγραφο δεν επαληθεύτηκε. Κρατήστε τα αρχικά δεδομένα και δοκιμάστε άλλη θέση."
                                else "Could not verify the backup. Keep the original data and try a different location."
                        } catch (_: Exception) {
                            problem = if (restore) {
                                if (greek) "Η εισαγωγή απέτυχε. Ελέγξτε τη φράση, το αρχείο και τυχόν διπλότυπα."
                                else "Restore failed. Check the passphrase, file and duplicate cases."
                            } else {
                                if (greek) "Η δημιουργία αντιγράφου απέτυχε. Διαγράψτε τυχόν ημιτελές αρχείο και ελέγξτε τον χώρο αποθήκευσης."
                                else "Backup failed. Delete any partial file and check available storage."
                            }
                        } finally {
                            pass.fill('\u0000')
                            clear()
                            busy = false
                        }
                    }
                }
            ) { Text(if (greek) "Συνέχεια" else "Continue") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { clear() }) { Text(if (greek) "Άκυρο" else "Cancel") } }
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

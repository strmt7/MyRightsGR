package gr.myrights.app.ui

import android.app.Activity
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
import androidx.compose.ui.unit.dp
import gr.myrights.app.security.VaultStore
import gr.myrights.domain.CaseRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun BackupControls(
    store: VaultStore, greek: Boolean, pro: Boolean, upgrade: () -> Unit,
    restored: (List<CaseRecord>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var restore by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    val password = remember { TextFieldState() }
    val repeat = remember { TextFieldState() }
    fun clear() {
        password.clearText()
        repeat.clearText()
        selected = null
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) selected = result.data?.data
    }
    fun choose(importing: Boolean) {
        if (!pro) return upgrade()
        restore = importing
        picker.launch(Intent(if (importing) Intent.ACTION_OPEN_DOCUMENT else Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (importing) "*/*" else "application/octet-stream"
            putExtra(Intent.EXTRA_LOCAL_ONLY, true)
            if (!importing) putExtra(Intent.EXTRA_TITLE, "myrights-" + System.currentTimeMillis() + ".enc")
        })
    }

    OutlinedButton(onClick = { choose(false) }, modifier = Modifier.fillMaxWidth()) {
        Text(if (greek) "Κρυπτογραφημένο αντίγραφο (Pro)" else "Encrypted backup (Pro)")
    }
    OutlinedButton(onClick = { choose(true) }, modifier = Modifier.fillMaxWidth()) {
        Text(if (greek) "Επαναφορά αντιγράφου (Pro)" else "Restore backup (Pro)")
    }
    val uri = selected ?: return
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
                    if (!restore) SecretInput(repeat, if (greek) "Επανάληψη φράσης" else "Repeat passphrase")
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
                                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { store.exportBackup(it, pass) }
                                    null
                                }
                            }
                            if (cases != null) restored(cases)
                            Toast.makeText(context, if (greek) "Η διαδικασία ολοκληρώθηκε." else "Backup operation complete.", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            val error = if (restore) {
                                if (greek) "Η εισαγωγή απέτυχε. Ελέγξτε τη φράση, το αρχείο και τυχόν διπλότυπα."
                                else "Restore failed. Check the passphrase, file and duplicate cases."
                            } else {
                                if (greek) "Η εξαγωγή απέτυχε. Ελέγξτε τους φακέλους και τον χώρο αποθήκευσης."
                                else "Backup failed. Check for saved cases, missing evidence and available storage."
                            }
                            Toast.makeText(context, error, Toast.LENGTH_LONG).show()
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
private fun SecretInput(state: TextFieldState, label: String) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    BasicSecureTextField(
        state = state,
        inputTransformation = InputTransformation.maxLengthReject(256),
        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
            .padding(14.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary)
    )
}

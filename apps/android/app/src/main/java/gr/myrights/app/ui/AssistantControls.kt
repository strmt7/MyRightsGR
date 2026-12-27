package gr.myrights.app.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private class LocalModelDocument : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

@Composable
internal fun AssistantControls(
    runtime: AssistantRuntime, pack: ModelPack?, active: Boolean, greek: Boolean,
    choose: (ModelPack?, Boolean) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val options = remember(runtime) { runtime.supported(context) }
    if (options.isEmpty() && pack == null) return
    var show by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var operation by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val open = rememberLauncherForActivityResult(remember { LocalModelDocument() }) { uri ->
        if (uri != null && operation == null) {
            failed = false
            operation = scope.launch {
                try {
                    val result = runtime.install(context, uri)
                    if (result == null) failed = true else {
                        choose(result, true)
                        show = false
                    }
                } finally {
                    operation = null
                }
            }
        }
    }
    val title = if (greek) "Ρυθμίσεις βοηθού" else tr("On-device assistant")
    val guides = if (greek) "Χρήση οδηγών" else tr("Guides only")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (pack != null) {
            FilterChip(active, { choose(pack, !active) }, label = { Text(if (active) "AI · " + pack.label.substringBefore(" ·") else guides) },
                leadingIcon = { Icon(if (active) Icons.Outlined.AutoAwesome else Icons.AutoMirrored.Outlined.MenuBook, null) })
            Spacer(Modifier.weight(1f))
            IconButton({ show = true }) { Icon(Icons.Outlined.Tune, title) }
        } else {
            TextButton({ show = true }) {
                Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(title)
            }
        }
    }
    if (!show) return
    fun dismiss() {
        operation?.cancel()
        failed = false
        removing = false
        show = false
    }
    AlertDialog(
        onDismissRequest = ::dismiss, title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (removing) {
                    Text(if (greek) "Να διαγραφεί το μοντέλο από την εφαρμογή; Οι οδηγοί θα παραμείνουν διαθέσιμοι."
                        else tr("Remove the model from the app? You’ll still have all the guides."))
                } else {
                    Text(if (greek) "Μπορώ να σας βοηθήσω να περιγράψετε τι συνέβη με τη σειρά ή να συντάξετε ένα μήνυμα. Βλέπω μόνο τα πρόσφατα μηνύματα της συζήτησής μας. Δεν έχω πρόσβαση στις αποθηκευμένες υποθέσεις σας."
                        else tr("I can put events in order or help you write a message. I only see our recent exchanges. I can’t open your cases."))
                    Text(if (greek) "Η τεχνητή νοημοσύνη μπορεί να κάνει λάθη. Για διαδικασίες και προθεσμίες, ελέγξτε τις πηγές στους οδηγούς."
                        else tr("AI can make mistakes. Check the sources in the guides for procedures and deadlines."), style = fonts.bodySmall)
                    if (pack != null) Text(pack.label, style = fonts.titleSmall)
                    if (options.isNotEmpty()) {
                        Text(if (greek) "Επιλέξτε το αρχείο .litertlm από τη συσκευή. Η εφαρμογή κρατά ένα ιδιωτικό αντίγραφο και αντικαθιστά το προηγούμενο μοντέλο μόνο μετά τον έλεγχο."
                            else tr("Choose a .litertlm file on this device. The app keeps a private copy and replaces the previous model only after checking the file."))
                        Text(options.joinToString("\n") { it.label }, style = fonts.labelLarge)
                        if (operation == null) {
                            FilledTonalButton({
                                try {
                                    open.launch(arrayOf("*/*"))
                                } catch (_: android.content.ActivityNotFoundException) {
                                    failed = true
                                }
                            }) { Text(if (greek) "Επιλογή αρχείου" else tr("Choose file")) }
                        }
                    }
                    if (pack != null && operation == null) TextButton({ removing = true }) {
                        Text(if (greek) "Διαγραφή μοντέλου" else tr("Remove model"))
                    }
                }
                if (failed) Text(if (greek) "Η αλλαγή δεν έγινε. Ελέγξτε το αρχείο και τον διαθέσιμο χώρο."
                    else tr("Nothing changed. Check the file and available storage."), color = colors.error)
                if (operation != null) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            if (operation == null && removing) TextButton({
                operation = scope.launch {
                    try {
                        if (runtime.remove(context)) {
                            choose(null, false)
                            show = false
                            removing = false
                        } else failed = true
                    } finally {
                        operation = null
                    }
                }
            }) { Text(if (greek) "Διαγραφή μοντέλου" else tr("Remove model")) }
            else if (operation == null && pack != null) TextButton({
                choose(pack, !active)
                dismiss()
            }) { Text(if (active) guides else title) }
        },
        dismissButton = {
            TextButton(::dismiss) { Text(if (greek) "Κλείσιμο" else tr("Close")) }
        }
    )
}

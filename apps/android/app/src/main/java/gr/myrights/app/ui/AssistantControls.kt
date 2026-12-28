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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class LocalModelDocument : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

@Composable
internal fun AssistantRuntime.currentInventory(): AssistantInventory {
    val context = LocalContext.current.applicationContext
    val revision by storageRevision.collectAsState()
    return remember(this, context, revision) { inventory(context) }
}

@Composable
internal fun AssistantSettings(runtime: AssistantRuntime, greek: Boolean) {
    val options = LocalOptions.current
    val update = LocalChange.current
    val storage = runtime.currentInventory()
    val active = options.assistantEnabled && storage.pack != null
    Panel {
        val installed = storage.pack
        if (installed != null) {
            Text(installed.label, style = fonts.titleMedium)
            PreferenceSwitch(if (greek) "Χρήση του μοντέλου στη συνομιλία" else tr("Use the model in chat"), active) {
                update { current -> current.copy(assistantEnabled = it) }
            }
            if (active) {
                HorizontalDivider()
                CheckOnOpen(greek)
            } else {
                Text(if (greek) "Στη συνομιλία θα βλέπετε μόνο τους οδηγούς και τις πηγές τους."
                    else tr("Chat will only show guides and their sources."), style = fonts.bodySmall)
            }
        }
        AssistantControls(runtime, storage, active, greek, inSettings = true) { enabled ->
            update { current -> current.copy(assistantEnabled = enabled) }
        }
    }
}

@Composable
internal fun AssistantControls(
    runtime: AssistantRuntime, storage: AssistantInventory, active: Boolean, greek: Boolean,
    inSettings: Boolean = false, onEnabled: (Boolean) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val options = remember(runtime) { runtime.supported(context) }
    val pack = storage.pack
    if (options.isEmpty() && !storage.hasFiles) return
    val choose by rememberUpdatedState(onEnabled)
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
                        choose(true)
                        show = false
                    }
                } finally {
                    operation = null
                }
            }
        }
    }
    val title = when {
        inSettings -> if (greek) "Διαχείριση μοντέλου" else tr("Manage model")
        greek -> "Ρυθμίσεις βοηθού"
        else -> tr("On-device assistant")
    }
    val guides = if (greek) "Μόνο οδηγοί" else tr("Guides only")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (pack != null && !inSettings) {
            FilterChip(active, { choose(!active) }, label = { Text(if (active) "AI · " + pack.label.substringBefore(" ·") else guides) },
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
        if (removing && operation != null) return
        operation?.cancel()
        failed = false
        removing = false
        show = false
    }
    AppAlertDialog(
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
                    if (pack != null) {
                        Text(pack.label, style = fonts.titleSmall)
                        if (!inSettings && operation == null && active) CheckOnOpen(greek)
                    }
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
                    if (storage.hasFiles && operation == null) TextButton({ failed = false; removing = true }) {
                        Text(if (greek) "Διαγραφή μοντέλου" else tr("Remove model"))
                    }
                }
                if (failed) {
                    val message = when {
                        removing && greek -> "Δεν διαγράφηκαν όλα τα αρχεία του μοντέλου. Δοκιμάστε ξανά."
                        removing -> tr("Some model files couldn’t be deleted. Try again.")
                        greek -> "Η εισαγωγή δεν ολοκληρώθηκε. Ελέγξτε το αρχείο και τον διαθέσιμο χώρο."
                        else -> tr("The import didn’t finish. Check the file and available storage.")
                    }
                    Text(message, color = colors.error)
                }
                if (operation != null) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            if (operation == null && removing) TextButton({
                failed = false
                choose(false)
                operation = scope.launch {
                    try {
                        if (runtime.remove(context)) {
                            show = false
                            removing = false
                        } else failed = true
                    } finally {
                        operation = null
                    }
                }
            }) { Text(if (greek) "Διαγραφή μοντέλου" else tr("Remove model")) }
            else if (!inSettings && operation == null && pack != null) TextButton({
                choose(!active)
                dismiss()
            }) { Text(if (active) guides else if (greek) "Ενεργοποίηση βοηθού" else tr("Turn on assistant")) }
        },
        dismissButton = {
            TextButton(::dismiss, enabled = !removing || operation == null) {
                Text(if (greek) "Κλείσιμο" else tr("Close"))
            }
        }
    )
}

@Composable
private fun CheckOnOpen(greek: Boolean) {
    val options = LocalOptions.current
    val update = LocalChange.current
    PreferenceSwitch(if (greek) "Έλεγχος του μοντέλου μόλις ανοίξει η συνομιλία"
        else tr("Check the model when I open the chat"), options.checkOnOpen) {
        update { current -> current.copy(checkOnOpen = it) }
    }
    Text(if (greek) "Η πρώτη απάντηση μπορεί να έρθει πιο γρήγορα. Ο έλεγχος καταναλώνει μπαταρία ακόμη κι αν δεν γράψετε τίποτα."
        else tr("This can speed up your first reply. The check uses battery even if you don’t type anything."),
        style = fonts.bodySmall, color = colors.onSurfaceVariant)
}

@Composable
internal fun AssistantActivity(runtime: AssistantRuntime, greek: Boolean, generation: Long) {
    val progress by runtime.progress.collectAsState()
    var waiting by remember(generation) { mutableStateOf(false) }
    LaunchedEffect(generation) {
        delay(700)
        waiting = true
    }
    val step = progress
    val reduceMotion = LocalOptions.current.reduceMotion
    if (waiting || reduceMotion) {
        val label = when (step) {
            is AssistantProgress.Checking -> if (greek) "Ελέγχω το αρχείο του μοντέλου…" else tr("Checking the model file…")
            AssistantProgress.Loading -> if (greek) "Φορτώνω το μοντέλο στη συσκευή…" else tr("Loading the model on this device…")
            AssistantProgress.Writing -> if (greek) "Ετοιμάζω την απάντηση…" else tr("Writing a reply…")
            AssistantProgress.Reading -> if (greek) "Διαβάζω το μήνυμά σας…" else tr("Reading your message…")
            AssistantProgress.Idle -> if (greek) "Μια στιγμή…" else tr("One moment…")
        }
        // Keep the percentage outside the live region to avoid announcing every increment.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = fonts.bodySmall, color = colors.onSurfaceVariant)
            if (step is AssistantProgress.Checking) Text(step.percent.toString() + "%", style = fonts.labelMedium)
        }
    }
    if (step is AssistantProgress.Checking) {
        LinearProgressIndicator(progress = { step.percent / 100f }, modifier = Modifier.fillMaxWidth())
    } else if (!reduceMotion) LinearProgressIndicator(Modifier.fillMaxWidth())
}

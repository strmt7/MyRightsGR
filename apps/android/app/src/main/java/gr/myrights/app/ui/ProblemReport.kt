package gr.myrights.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import gr.myrights.app.R
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import gr.myrights.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// No vault, account, log, clipboard, identifier or conversation access.
internal data class Problem(
    val category: Int = 0, val frequency: Int = 0, val result: String = "",
    val steps: String = "", val expected: String = "", val diagnostics: Boolean = false
) {
    val ready get() = result.isNotBlank()
    fun preview(greek: Boolean, environment: String): String {
        val fields = if (greek) listOf("Τι συνέβη", "Βήματα", "Τι περίμενα")
            else listOf(tr("What happened"), tr("Steps to reproduce"), tr("Expected result"))
        return buildString {
            appendLine("MyRightsGR · " + categories(greek)[category] + " · " + frequencyLabels(greek)[frequency])
            listOf(result, steps, expected).forEachIndexed { index, text ->
                if (text.isNotBlank()) {
                    appendLine()
                    appendLine(fields[index])
                    appendLine(text.trim().replace(contact, "[…]"))
                }
            }
            if (diagnostics) appendLine("\n$environment")
        }
    }

    companion object {
        private val contact = Regex("""[^\s@]+@[^\s@]+|(?:\+?\d[ .()\-]*){8,}""")
        fun categories(el: Boolean) = if (el) listOf("Οθόνη", "Γλώσσα", "Οδηγίες", "Σφάλμα", "Άλλο")
            else listOf(tr("Layout"), tr("Language"), tr("Guidance"), tr("Crash"), tr("Other"))
        fun frequencyLabels(el: Boolean) = if (el) listOf("Μία φορά", "Μερικές φορές", "Κάθε φορά")
            else listOf(tr("Once"), tr("Sometimes"), tr("Every time"))
    }
}

internal class ProblemDraft : ViewModel() {
    var problem by mutableStateOf(Problem())
    var preview by mutableStateOf<String?>(null)
    var pending: String? = null
    fun clear() { problem = Problem(); preview = null; pending = null }
}

@Composable
internal fun ProblemReport(el: Boolean, version: String, dismiss: () -> Unit) {
    val state = viewModel<ProblemDraft>()
    var p by state::problem
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var discard by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val environment = "MyRightsGR " + BuildConfig.VERSION_NAME + " · $version · API " + Build.VERSION.SDK_INT +
        " · " + LocalLanguage.current + " · " + window.width + "×" + window.height + " px · " + density.fontScale
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val body = state.pending
        state.pending = null
        if (uri != null && body != null) {
            saving = true
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(body) }
                    }.isSuccess
                }
                saving = false
                status = if (ok) {
                    if (el) "Αποθηκεύτηκε το αρχείο. Δεν στάλθηκε αναφορά." else tr("File saved. No report was sent.")
                } else if (el) "Δεν αποθηκεύτηκε. Δοκιμάστε άλλη θέση." else tr("Couldn’t save. Try another location.")
            }
        }
    }
    fun close() {
        when {
            saving -> return
            state.preview != null -> { state.preview = null; status = "" }
            p != Problem() -> discard = true
            else -> dismiss()
        }
    }
    val formScroll = rememberScrollState()
    val previewScroll = rememberScrollState()
    PageDialog(stringResource(R.string.report_problem), el, ::close) {
        val scroll = if (state.preview == null) formScroll else previewScroll
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(pageInsets),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val text = state.preview
            if (text == null) {
                Text(if (el) "Πείτε μας πού κολλήσατε. Αφήστε έξω ονόματα, στοιχεία επικοινωνίας και λεπτομέρειες της υπόθεσης."
                    else tr("Where did you get stuck? Leave out names, contact details and anything about your case."))
                listOf(Problem.categories(el), Problem.frequencyLabels(el)).forEachIndexed { group, choices ->
                    Text(if (group == 0) (if (el) "Πού είναι το πρόβλημα;" else tr("What went wrong?"))
                        else if (el) "Πόσο συχνά;" else tr("How often?"), style = fonts.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        choices.forEachIndexed { index, label ->
                            FilterChip(index == (if (group == 0) p.category else p.frequency),
                                { p = if (group == 0) p.copy(category = index) else p.copy(frequency = index) }, { Text(label) })
                        }
                    }
                }
                OutlinedTextField(p.result, { p = p.copy(result = it.take(1600)) }, Modifier.fillMaxWidth(),
                    label = { Text(if (el) "Τι συνέβη;" else tr("What happened?")) }, minLines = 2)
                OutlinedTextField(p.steps, { p = p.copy(steps = it.take(1600)) }, Modifier.fillMaxWidth(),
                    label = { Text(if (el) "Τι πατήσατε πριν συμβεί;" else tr("What did you tap just before it happened?")) }, minLines = 2)
                OutlinedTextField(p.expected, { p = p.copy(expected = it.take(800)) }, Modifier.fillMaxWidth(),
                    label = { Text(if (el) "Τι περιμένατε να γίνει;" else tr("What did you expect?")) })
                PreferenceSwitch(if (el) "Προσθήκη τεχνικών στοιχείων" else tr("Include technical details"), p.diagnostics) { p = p.copy(diagnostics = it) }
                if (p.diagnostics) Text(environment, style = fonts.bodySmall)
                Primary(if (el) "Έλεγχος αναφοράς" else tr("Review report"), p.ready) {
                    state.preview = p.preview(el, environment)
                    scope.launch { previewScroll.scrollTo(0) }
                }
            } else {
                Panel { Text(text) }
                Text(if (el) "Ελέγξτε το κείμενο για προσωπικά στοιχεία. Το αρχείο δεν είναι κρυπτογραφημένο. Επιλέξτε πού θα το αποθηκεύσετε και με ποιον θα το μοιραστείτε."
                    else tr("Check for personal details. This is a plain text file. You choose where to save it and who to share it with."))
                if (status.isNotEmpty()) Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                Primary(if (el) "Αποθήκευση αναφοράς" else tr("Save report"), !saving) {
                    state.pending = text
                    try { export.launch("MyRightsGR-report.txt") }
                    catch (_: android.content.ActivityNotFoundException) {
                        state.pending = null
                        status = if (el) "Δεν βρέθηκε εφαρμογή για την αποθήκευση." else tr("No file picker is available.")
                    }
                }
                TextButton(::close) { Text(if (el) "Διόρθωση" else tr("Edit")) }
            }
        }
    }
    if (discard) AlertDialog(onDismissRequest = { discard = false },
        title = { Text(if (el) "Να κλείσει η αναφορά;" else tr("Close report?")) },
        text = { Text(if (el) "Θα χαθεί το πρόχειρο κείμενο. Αν αποθηκεύσατε αρχείο, θα παραμείνει στη θέση του."
            else tr("Your draft will be cleared. Any file you saved will stay where you put it.")) },
        confirmButton = { TextButton({ state.clear(); dismiss() }) { Text(if (el) "Κλείσιμο" else tr("Close")) } },
        dismissButton = { TextButton({ discard = false }) { Text(if (el) "Πίσω" else tr("Back")) } })
}

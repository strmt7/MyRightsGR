package gr.myrights.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import gr.myrights.app.MyRightsApplication
import gr.myrights.app.R

internal data class ReportOptions(val version: Boolean = true, val device: Boolean = false, val counters: Boolean = false) {
    fun encode() = listOf(version, device, counters).joinToString(",")
    companion object {
        fun read(raw: String?): ReportOptions {
            val bits = raw?.split(",")?.map { it.toBooleanStrictOrNull() ?: return ReportOptions() }
            if (bits?.size != 3) return ReportOptions()
            return ReportOptions(bits[0], bits[1], bits[2])
        }
    }
}

/** Main-thread counters. No event payload, identifier, clock, file or transmission. */
internal class ReportDiagnostics {
    var options by mutableStateOf(ReportOptions())
        private set
    var voice by mutableIntStateOf(0)
        private set
    var save by mutableIntStateOf(0)
        private set

    fun configure(value: ReportOptions) {
        options = value
        if (!value.counters) reset()
    }
    fun reset() { voice = 0; save = 0 }
    fun voiceFailed() { if (options.counters && voice < 999) voice++ }
    fun saveFailed() { if (options.counters && save < 999) save++ }
}

@Composable
internal fun ReportOptionsButton(modifier: Modifier = Modifier.fillMaxWidth()) {
    val app = LocalContext.current.applicationContext as MyRightsApplication
    val data = app.diagnostics
    var open by remember { mutableStateOf(false) }
    TextButton({ open = true }, modifier) { Text(stringResource(R.string.report_choices)) }
    if (!open) return
    var choice by remember { mutableStateOf(data.options) }
    fun applyOptions(options: ReportOptions) {
        app.vaultStore.setReportOptions(options.encode())
        data.configure(options)
        open = false
    }
    val greek = LocalLanguage.current == "el"
    PageDialog(stringResource(R.string.report_choices), greek, { open = false }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(pageInsets),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.report_local))
            Panel {
                PreferenceSwitch(stringResource(R.string.report_versions), choice.version) { choice = choice.copy(version = it) }
                PreferenceSwitch(stringResource(R.string.report_device), choice.device) { choice = choice.copy(device = it) }
                PreferenceSwitch(stringResource(R.string.report_count), choice.counters) { choice = choice.copy(counters = it) }
                Text(stringResource(R.string.report_count_info), style = fonts.bodySmall)
                if (data.options.counters) {
                    Text(errorCounts(data))
                    TextButton({ data.reset() }) { Text(stringResource(R.string.report_clear)) }
                }
            }
            Text(stringResource(R.string.report_play), style = fonts.bodySmall)
            OutlinedButton({ applyOptions(ReportOptions(version = false)) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.report_no))
            }
            OutlinedButton({ applyOptions(choice) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.report_save)) }
        }
    }
}

@Composable
internal fun errorCounts(data: ReportDiagnostics): String =
    stringResource(R.string.report_voice) + " · " + data.voice + "     " +
        stringResource(R.string.report_storage) + " · " + data.save

package gr.myrights.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import gr.myrights.app.R
import gr.myrights.app.diagnostics.CrashConsent
import gr.myrights.app.diagnostics.Sharing

@Composable
internal fun CrashPrompt(consent: CrashConsent, greek: Boolean, dismiss: () -> Unit) {
    var policy by rememberSaveable { mutableStateOf(false) }
    PageDialog(stringResource(R.string.crash_title), greek, dismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(pageInsets),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CrashControls(consent, { policy = true }, dismiss)
        }
    }
    if (policy) PrivacyPolicy(greek) { policy = false }
}

@Composable
internal fun CrashControls(consent: CrashConsent, learn: (() -> Unit)? = null, done: () -> Unit = {}) {
    Panel {
        if (learn == null) Text(stringResource(R.string.crash_title), style = fonts.titleMedium)
        if (consent.choice == Sharing.Unavailable) {
            Text(stringResource(R.string.crash_offline))
            return@Panel
        }
        val allowed = consent.choice == Sharing.Allowed
        Text(stringResource(if (allowed) R.string.crash_active else R.string.crash_inactive),
            style = fonts.titleSmall, color = colors.primary)
        Text(stringResource(R.string.crash_body))
        Text(stringResource(R.string.crash_period))
        if (learn != null) TextButton(learn) { Text(stringResource(R.string.crash_learn)) }
        if (consent.failed) Text(stringResource(R.string.crash_error), color = colors.error)
        if (!allowed) {
            OutlinedButton({ consent.decide(true); if (!consent.failed) done() }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.crash_allow))
            }
        }
        if (consent.choice != Sharing.Declined || consent.failed) {
            OutlinedButton({ consent.decide(false); if (!consent.failed) done() }, Modifier.fillMaxWidth()) {
                Text(stringResource(if (allowed) R.string.crash_stop else R.string.crash_decline))
            }
        }
    }
}

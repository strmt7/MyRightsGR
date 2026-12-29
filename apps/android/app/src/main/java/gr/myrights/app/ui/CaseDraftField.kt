package gr.myrights.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** The editor and its selection stay with the open case, outside saved instance state. */
internal class CaseDraft(val initial: String, val field: TextFieldState = TextFieldState(initial)) {
    fun withOriginal(value: String): CaseDraft = when {
        initial == value -> this
        // Saving an edit should not move the cursor or lose a selection.
        field.text.toString() == value -> CaseDraft(value, field)
        // A newly translated template can replace an untouched one, never an unsaved edit.
        field.text.toString() == initial -> CaseDraft(value)
        else -> CaseDraft(value, field)
    }
}

internal fun TextFieldState.copyRange(allowSelection: Boolean): String {
    val range = selection
    return if (allowSelection && !range.collapsed) text.subSequence(range.min, range.max).toString()
    else text.toString()
}

// Browser textarea maxlength counts UTF-16 code units with CRLF normalized to LF.
internal fun summaryLength(text: CharSequence, from: Int = 0, to: Int = text.length): Int {
    var count = to - from
    for (i in from + 1 until to) {
        if (text[i] == '\n' && text[i - 1] == '\r') count--
    }
    return count
}

@Composable
internal fun CaseDraftField(
    state: TextFieldState, archived: Boolean, prompt: String, greek: Boolean, formLimit: Int?
) {
    OutlinedTextField(
        state = state,
        inputTransformation = InputTransformation.maxLengthReject(100_000),
        readOnly = archived,
        label = { Text(if (greek) "Τι συνέβη;" else tr("What happened?")) },
        placeholder = { Text(prompt) },
        modifier = Modifier.fillMaxWidth().testTag("case-draft"),
        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 4, maxHeightInLines = 8),
        textStyle = MaterialTheme.typography.bodyMedium
    )
    if (formLimit == null) return
    val range = state.selection
    val selected = !range.collapsed
    val count = if (selected) summaryLength(state.text, range.min, range.max) else summaryLength(state.text)
    val fits = count <= formLimit
    Column(Modifier.fillMaxWidth().testTag("form-summary"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val label = when {
            greek && selected -> "Επιλεγμένο κείμενο · $count / $formLimit"
            greek -> "Σύνοψη για τη φόρμα · $count / $formLimit"
            selected -> tr("Selected text · {0} / {1}", count, formLimit)
            else -> tr("Form summary · {0} / {1}", count, formLimit)
        }
        Text(label, style = fonts.labelLarge, color = if (fits) colors.primary else colors.error)
        Text(when {
            !fits && greek -> "Το κείμενο ξεπερνά το όριο της φόρμας. Επιλέξτε μικρότερο απόσπασμα για αντιγραφή."
            !fits -> tr("This exceeds the form limit. Select a shorter passage to copy.")
            selected && greek -> "Η αντιγραφή θα περιλάβει μόνο το επιλεγμένο κείμενο. Το προσχέδιο θα μείνει ολόκληρο."
            selected -> tr("Only the selected text will be copied. Your full draft stays intact.")
            greek -> "Μπορείτε να επιλέξετε μόνο το απόσπασμα που θα βάλετε στη φόρμα."
            else -> tr("You can select just the passage you want to use on the form.")
        }, style = fonts.bodySmall, color = if (fits) colors.onSurfaceVariant else colors.error)
    }
}

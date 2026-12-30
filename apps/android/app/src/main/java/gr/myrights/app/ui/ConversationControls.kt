package gr.myrights.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import gr.myrights.app.R
import gr.myrights.domain.CatalogPackage

private const val messageSize = 1000

@Composable
internal fun ConversationIntro(greek: Boolean, model: Boolean, empty: Boolean, offerExamples: Boolean, insert: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (empty) {
            Text(if (greek) "Τι συνέβη;" else tr("What happened?"), style = fonts.headlineSmall)
            Text(if (greek) "Περιγράψτε σύντομα το περιστατικό, χωρίς ονόματα ή άλλα προσωπικά στοιχεία."
                else tr("Tell me a little about it. Leave out names and other personal details."))
        }
        if (model) Text(if (greek) "Συνομιλείτε με βοηθό τεχνητής νοημοσύνης που λειτουργεί στη συσκευή σας. Μπορεί να κάνει λάθη."
            else tr("You’re chatting with AI that runs on your device. It can make mistakes."),
            style = fonts.bodySmall, color = colors.onSurfaceVariant)
        else Text(if (greek) "Οι απαντήσεις βασίζονται στους οδηγούς. Η συνομιλία μένει στη συσκευή σας."
            else tr("Replies come from the guides. This conversation stays on your device."),
            style = fonts.bodySmall, color = colors.onSurfaceVariant)
        if (LocalLanguage.current !in listOf("el", "en")) Text(stringResource(R.string.partial), style = fonts.bodySmall)
        if (empty && offerExamples && model && LocalOptions.current.examples) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SuggestionChip({
                    insert((if (greek) "Θα ήθελα βοήθεια για τη σύνταξη ενός μηνύματος." else tr("Help me write a message.")) + " ")
                }, { Text(if (greek) "Σύνταξη μηνύματος" else tr("Write a message")) },
                    icon = { Icon(Icons.Outlined.EditNote, null) })
                SuggestionChip({
                    insert((if (greek) "Θα ήθελα ένα σύντομο χρονολόγιο των γεγονότων." else tr("Put these events in order.")) + " ")
                }, { Text(if (greek) "Χρονολόγιο γεγονότων" else tr("Organise a timeline")) },
                    icon = { Icon(Icons.Outlined.Timeline, null) })
            }
        }
    }
}

@Composable
internal fun MessageBubble(
    turn: Turn, catalog: CatalogPackage, greek: Boolean, last: Boolean, editable: Boolean, edit: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom,
        horizontalArrangement = if (turn.mine) Arrangement.End else Arrangement.Start) {
        if (editable) IconButton(edit) {
            Icon(Icons.Outlined.Edit, if (greek) "Διόρθωση μηνύματος" else tr("Edit message"),
                Modifier.size(19.dp), tint = colors.primary)
        }
        Surface(Modifier.weight(1f, fill = false).widthIn(max = 510.dp).then(if (turn.mine && !editable) Modifier.padding(start = 36.dp) else Modifier),
            shape = RoundedCornerShape(20.dp, 20.dp, if (turn.mine) 5.dp else 20.dp, if (turn.mine) 20.dp else 5.dp),
            color = if (turn.mine) colors.primaryContainer else colors.surface) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                turn.generatedBy?.let {
                    Text("AI · " + it.label.substringBefore(" ·"), style = fonts.labelMedium, color = colors.primary)
                    if (turn.isDraft) Text(if (greek) "Προσχέδιο · Δεν έχει σταλεί" else tr("Draft · Not sent"),
                        style = fonts.labelMedium, color = colors.onSurfaceVariant)
                }
                Text(turn.text, Modifier.semantics {
                    if (last && !turn.mine) liveRegion = LiveRegionMode.Polite
                })
                turn.lookup?.let { result ->
                    GazetteCitations(result, greek)
                    result.ids.forEach { id ->
                        catalog.sourceById(id)?.let { source ->
                            HorizontalDivider(Modifier.padding(vertical = 6.dp))
                            val guides = remember(catalog, id) { catalog.procedures.filter { id in it.sourceIds } }
                            Publication(source, guides, catalog, greek)
                        }
                    }
                }
                turn.procedureId?.let { id -> catalog.procedureById(id)?.let { guide ->
                    val step = turn.stepIndex?.let { currentWalkthrough(guide, catalog)?.items?.getOrNull(it) }
                    // Preserve each citation, without repeating a whole source
                    // directory between consecutive messages.
                    var expanded by remember(turn) { mutableStateOf(false) }
                    val label = if (expanded) {
                        if (greek) "Απόκρυψη πηγών" else tr("Hide sources")
                    } else if (greek) "Δείτε τις πηγές" else tr("View sources")
                    TextButton({ expanded = !expanded }, Modifier.testTag("chat-sources-" + (turn.stepIndex ?: -1))) {
                        Text(label)
                        Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                    }
                    if (expanded) {
                        if (step != null) StepLinks(step.sourceIds, catalog, greek)
                        else References(guide, catalog, greek)
                    }
                } }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CredentialActions(language: String, open: (Sector) -> Unit) {
    Column(Modifier.fillMaxWidth().testTag("chat-privacy"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(credentialNotice(language), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = fonts.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (topic in sectors.filter { it.key == "fraud_criminal" || it.key == "banking" }) {
                SuggestionChip({ open(topic) }, { Text(topic.localized()) },
                    modifier = Modifier.testTag("privacy-guide-" + topic.key))
            }
        }
    }
}

@Composable
internal fun ConfirmClear(greek: Boolean, dismiss: () -> Unit, clear: () -> Unit) {
    DecisionDialog(
        onDismissRequest = dismiss,
        title = { Text(if (greek) "Να διαγραφεί η συνομιλία;" else tr("Clear this conversation?")) },
        text = { Text(if (greek) "Θα διαγραφούν οριστικά τα μηνύματα και το τυχόν προσχέδιό σας."
            else tr("All messages, including any unsent text, will be lost.")) },
        confirmButton = { TextButton(clear) { Text(if (greek) "Διαγραφή" else tr("Delete"), color = colors.error) } },
        dismissButton = { TextButton(dismiss) { Text(if (greek) "Άκυρο" else tr("Cancel")) } }
    )
}

@Composable
internal fun EditPrompt(original: String, greek: Boolean, dismiss: () -> Unit, replace: (String) -> Unit) {
    // No saved instance state. Cancelling leaves the transcript and any answer untouched.
    val edit = remember(original) { TextFieldState(original) }
    AppAlertDialog(onDismissRequest = dismiss,
        title = { Text(if (greek) "Διόρθωση μηνύματος" else tr("Edit message")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (greek) "Αν το στείλετε ξανά, θα αντικατασταθούν το μήνυμα και η απάντηση."
                    else tr("Sending again replaces this message and its reply."), style = fonts.bodyMedium)
                OutlinedTextField(state = edit, modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (greek) "Μήνυμα" else tr("Your message")) },
                    inputTransformation = InputTransformation.maxLengthReject(messageSize),
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5))
            }
        },
        confirmButton = { TextButton({ replace(edit.text.toString()) }, enabled = edit.text.isNotBlank()) {
            Text(if (greek) "Αποστολή ξανά" else tr("Send again"))
        } },
        dismissButton = { TextButton(dismiss) { Text(if (greek) "Άκυρο" else tr("Cancel")) } })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatInput(
    chat: ConversationState, greek: Boolean, processing: Boolean, stop: () -> Unit,
    ask: (String) -> Unit, options: @Composable () -> Unit
) {
    val keyboard = WindowInsets.isImeVisible
    Surface(color = colors.surface, tonalElevation = 2.dp, shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            if (processing) {
                FilledTonalButton(stop, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Icon(Icons.Outlined.Stop, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (greek) "Διακοπή" else tr("Stop generating"))
                }
            } else {
                if (!keyboard) options()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val send = if (greek) "Αποστολή" else tr("Send")
                    val enabled = chat.draft.isNotBlank()
                    OutlinedTextField(state = chat.composer, modifier = Modifier.weight(1f),
                        label = { Text(if (greek) "Μήνυμα" else tr("Your message")) },
                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = if (keyboard) 2 else 4),
                        inputTransformation = InputTransformation.maxLengthReject(messageSize),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, showKeyboardOnFocus = false),
                        onKeyboardAction = { if (enabled) ask(chat.draft) },
                        trailingIcon = {
                            FilledIconButton({ ask(chat.draft) }, enabled = enabled) {
                                Icon(Icons.Outlined.ArrowUpward, send)
                            }
                        }, shape = MaterialTheme.shapes.large)
                    VoicePrompt(chat.draft, messageSize) { chat.draft = it }
                }
            }
        }
    }
}

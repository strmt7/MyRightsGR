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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalFocusManager
import gr.myrights.domain.CatalogPackage
import gr.myrights.retrieval.EmergencyDetector
import gr.myrights.retrieval.GreekTextNormalizer
import gr.myrights.retrieval.LocalBm25Retriever
import gr.myrights.rules.RightsGraphEngine
import kotlinx.coroutines.launch

internal enum class Request { Topic, Evidence, Source, Deadline, Next, Limits, Urgent }

internal fun guideReply(choice: gr.myrights.domain.ProcedureRecord, catalog: CatalogPackage, greek: Boolean, request: Request): String = when (request) {
    Request.Next -> readingAdvice(choice, catalog, greek, timing = false)
        ?: readingAdvice(choice, catalog, greek, timing = true)
        ?: if (greek) "Ελέγξτε την επίσημη πηγή πριν προχωρήσετε." else tr("Check the official source before acting.")
    Request.Deadline -> readingAdvice(choice, catalog, greek, timing = true)?.let {
        it + "\n\n" + if (greek) "Οι χρόνοι είναι γενικοί. Επιβεβαιώστε την προθεσμία της υπόθεσής σας με την αρμόδια υπηρεσία."
        else tr("These are general rules. Confirm the deadline for your case with the relevant office.")
    } ?: if (greek) "Δεν μπορώ να επιβεβαιώσω προθεσμία για την υπόθεσή σας. Ελέγξτε την πηγή πριν περιμένετε απάντηση." else tr("I can’t confirm a deadline for your case. Check the source before waiting for a reply.")
    Request.Evidence -> (if (greek) choice.evidenceChecklistEl else choice.evidenceChecklistEn.map { tr(it) }).joinToString("\n") { "• $it" }
    Request.Limits -> (if (greek) choice.exclusionsEl else choice.exclusionsEn.map { tr(it) }).joinToString("\n")
        .ifBlank { if (greek) "Δεν μπορώ να επιβεβαιώσω ποιες εξαιρέσεις ισχύουν για εσάς. Δείτε την αρχική πηγή."
            else tr("I can’t confirm which exceptions apply. Check the original source.") }
    Request.Source -> ""
    else -> if (greek) choice.summaryEl else tr(choice.summaryEn)
}

internal fun requestFor(raw: String): Request {
    if (EmergencyDetector.isEmergency(raw)) return Request.Urgent
    val tokens = GreekTextNormalizer.normalize(raw).split(' ')
    fun mentions(vararg roots: String) = tokens.any { t -> roots.any { t.startsWith(it) } }
    return when {
        mentions("προθεσμ", "ποτε", "διορι", "deadline", "when", "prothesm", "pote", "meres", "ημερ", "days", "afat", "termen", "срок", "рок", "sure", "tarih", "zaman") -> Request.Deadline
        mentions("αποδεικ", "δικαιολογ", "χαρτι", "εγγραφ", "evidence", "document", "paperwork", "proof", "xartia", "dikaiolog", "eggrafa", "χρειαζ", "xreiaz", "dokument", "provat", "dovezi", "acte", "документ", "доказ", "belge", "kanit") -> Request.Evidence
        mentions("πηγ", "νομο", "εγκυκλ", "source", "law", "reference", "nomos", "piges", "egkykl", "burim", "ligj", "surs", "lege", "източник", "извор", "закон", "kaynak", "kanun") -> Request.Source
        mentions("εξαιρεσ", "περιορισ", "except", "exclusions", "limits", "eksaires", "perjashtim", "exceptii", "изключени", "изуз", "istisna") -> Request.Limits
        mentions("μετα", "επειτα", "συνεχεια", "βημα", "next", "then", "meta", "vima", "pastaj", "hapi", "urmeaz", "следва", "даље", "sonra") -> Request.Next
        else -> Request.Topic
    }
}

// A generated guess may never displace a lexical match or write confirmed facts.
internal fun proposedTopics(found: List<Sector>, predictedKey: String?): List<Sector> {
    if (found.isNotEmpty()) return found.distinct().take(4)
    return listOfNotNull(sectors.singleOrNull { it.key == predictedKey })
}

internal data class Turn(val text: String, val mine: Boolean = false, val procedureId: String? = null)

internal class ConversationState {
    val turns = mutableStateListOf<Turn>()
    var draft by mutableStateOf("")
    var proposals by mutableStateOf(emptyList<Sector>())
    var intake by mutableStateOf(Intake())
    var topicText by mutableStateOf("")
    var request by mutableStateOf(Request.Topic)
    var urgent by mutableStateOf(false)
    var version by mutableStateOf<String?>(null)
    var visible by mutableStateOf(false)
    fun add(text: String, mine: Boolean = false, id: String? = null) {
        if (turns.size >= 48) turns.removeAt(0)
        turns.add(Turn(text, mine, id))
    }
    fun clear() {
        turns.clear()
        draft = ""
        topicText = ""
        proposals = emptyList()
        intake = Intake()
        request = Request.Topic
        urgent = false
    }
}

@Composable
internal fun ConversationPage(
    chat: ConversationState, catalog: CatalogPackage, engine: RightsGraphEngine, retriever: LocalBm25Retriever,
    greek: Boolean, emergency: () -> Unit, openGuide: (Intake) -> Unit, directory: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val list = rememberLazyListState()
    var processing by remember { mutableStateOf(false) }
    val eraseOnExit = LocalOptions.current.clearChat
    fun closeConversation() {
        chat.visible = false
        if (eraseOnExit) chat.clear()
    }
    val localModel = remember { PhoneModel.available(context) }
    var useModel by remember { mutableStateOf(false) }
    val language = LocalLanguage.current
    val labels = sectors.associateWith { it.localized() }
    val state = chat.intake
    val sector = state.sector
    val facts = state.facts()
    val question = sector?.let {
        relevantQuestions(it.key, catalog, engine).firstOrNull { q ->
            q.key !in state.answers && q.key !in listOf("region","event_date") && state.isRelevant(q.key)
        }
    }
    val route = if (sector != null && question == null && !chat.urgent) remember(catalog, facts, chat.topicText, greek) {
        engine.route(facts, retriever.search(chat.topicText), isGreek = greek)
    } else null
    val matches = route?.eligible?.filterNot { it.procedure.id in route.earlierContactIds }.orEmpty()
    val choice = matches.firstOrNull()?.procedure
    val ready = !chat.urgent && sector != null && chat.proposals.isEmpty()

    fun ask(raw: String) {
        if (raw.isBlank() || processing) return
        val message = raw.trim()
        focus.clearFocus()
        chat.draft = ""
        chat.add(message, true)
        val intent = requestFor(message)
        chat.urgent = intent == Request.Urgent
        if (chat.urgent) return
        val found = suggestions(message, retriever, catalog, engine, labels, language)
        val activeReply = choice?.let { guideReply(it, catalog, greek, chat.request) }?.takeIf { it.isNotBlank() }
        if (activeReply != null && ready) {
            chat.turns.removeAt(chat.turns.lastIndex)
            chat.add(activeReply, id = choice.id)
            chat.add(message, true)
        }
        val normalized = GreekTextNormalizer.normalize(message)
        val exact = labels.keys.firstOrNull { GreekTextNormalizer.normalize(labels.getValue(it)) == normalized }
        if (sector != null && intent != Request.Topic && exact == null &&
            (found.isEmpty() || found.first() == sector)) {
            chat.request = intent
            chat.proposals = emptyList()
            return
        }
        val fallback = (listOfNotNull(exact) + found).distinct()
        fun propose(topic: String?) {
            chat.proposals = proposedTopics(fallback, topic)
            if (chat.proposals.isEmpty()) {
                chat.add(if (greek) "Δεν κατάλαβα ποιο είναι το θέμα. Δοκιμάστε μια λέξη όπως «δέμα» ή «μισθός»."
                    else tr("I couldn’t place that. Try a word like “parcel” or “wages”."))
            } else {
                chat.topicText = message
                chat.request = intent
            }
        }
        if (useModel && fallback.isEmpty()) {
            processing = true
            val history = chat.turns.filter { it.mine }.takeLast(3).map { it.text }
            scope.launch {
                try {
                    val topic = PhoneModel.topic(context, history, sectors)
                    if (chat.visible) propose(topic)
                }
                finally { processing = false }
            }
        } else propose(null)
    }

    val title = stringResource(R.string.ask)
    PageDialog(title, greek, { closeConversation() }) {
        LaunchedEffect(chat.turns.size, chat.turns.lastOrNull(), chat.proposals, processing, question, chat.request) {
            if (chat.turns.isNotEmpty()) list.scrollToItem(chat.turns.size)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = pageInsets,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(if (greek) "Γράψτε τι έγινε, χωρίς προσωπικά στοιχεία. Μπορούμε να δούμε μαζί ποιον να ρωτήσετε και τι να έχετε πρόχειρο."
                    else tr("Tell me what happened, leaving out personal details. We can work out who to contact and what to have ready."))
                Text(if (greek) "Η συζήτηση μένει στη συσκευή. Οι απαντήσεις βασίζονται στους οδηγούς και δεν αποτελούν νομική συμβουλή."
                    else tr("This conversation stays on your device. Replies come from the guides and aren’t legal advice."),
                    style = fonts.bodySmall, color = colors.onSurfaceVariant)
                if (LocalLanguage.current !in listOf("el", "en")) Text(stringResource(R.string.partial), style = fonts.bodySmall)
                if (localModel) PreferenceSwitch(if (greek) "Δοκιμή μοντέλου στη συσκευή για εύρεση θέματος" else tr("Try on-device AI to suggest a topic"), useModel) { useModel = it }
            }
            items(chat.turns.toList()) { turn ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (turn.mine) Arrangement.End else Arrangement.Start) {
                    Surface(Modifier.fillMaxWidth(.9f), shape = MaterialTheme.shapes.large,
                        color = if (turn.mine) colors.primaryContainer else colors.surface) {
                        Column(Modifier.padding(14.dp)) {
                            Text(turn.text)
                            turn.procedureId?.let { id -> catalog.procedureById(id)?.let { References(it, catalog, greek) } }
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when {
                        processing -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        chat.urgent -> Primary(stringResource(R.string.urgent_text), onClick = emergency)
                        chat.proposals.isNotEmpty() -> {
                            Text(if (greek) "Ποιο από αυτά ταιριάζει καλύτερα;" else tr("Which of these fits best?"), style = fonts.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                chat.proposals.forEach { topic ->
                                    SuggestionChip({
                                        val name = labels.getValue(topic)
                                        chat.add(name, true)
                                        if (state.sector != topic) chat.intake = Intake().apply {
                                            choose(topic, relevantQuestions(topic.key, catalog, engine).isEmpty())
                                        }
                                        chat.proposals = emptyList()
                                    }, { Text(labels.getValue(topic)) })
                                }
                            }
                        }
                        ready && question != null -> {
                            val prompt = if (greek) question.el else tr(question.en)
                            Text(prompt, style = fonts.titleMedium)
                            val yes = stringResource(R.string.yes_answer)
                            val no = stringResource(R.string.no_answer)
                            val unknown = stringResource(R.string.unknown_answer)
                            AnswerChoices(question, null, greek) { id ->
                                val answer = question.options.firstOrNull { it.id == id }
                                chat.add(prompt)
                                chat.add(when {
                                    answer != null -> if (greek) answer.el else tr(answer.en)
                                    id == "true" -> yes
                                    id == "false" -> no
                                    else -> unknown
                                }, true)
                                state.answer(question.key, id)
                            }
                        }
                        ready && choice != null -> {
                            Text(if (greek) choice.titleEl else tr(choice.titleEn), style = fonts.titleMedium)
                            val reply = guideReply(choice, catalog, greek, chat.request)
                            if (reply.isNotBlank()) Text(reply)
                            if (matches.size > 1) Text(if (greek) "Υπάρχουν κι άλλες επιλογές στον οδηγό." else tr("You’ll find more options in the guide."))
                            Text(stringResource(R.string.unreviewed), style = fonts.bodySmall, color = colors.tertiary)
                            route?.freshnessWarning?.let { Notice(if (greek) it else tr(it)) }
                            matches.first().warnings.filterNot { it == route?.freshnessWarning }.forEach { Notice(if (greek) it else tr(it)) }
                            Primary(if (greek) "Δείτε τον οδηγό" else tr("Open the guide")) {
                                closeConversation()
                                openGuide(state)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(Request.Next to (if (greek) "Τι κάνω μετά;" else tr("What next?")),
                                    Request.Evidence to (if (greek) "Τι χρειάζομαι;" else tr("What do I need?")),
                                    Request.Source to (if (greek) "Πηγές" else tr("Sources")),
                                    Request.Deadline to (if (greek) "Προθεσμία" else tr("Deadline"))).forEach { (intent, label) ->
                                    SuggestionChip({
                                        if (reply.isNotBlank()) chat.add(reply, id = choice.id)
                                        chat.add(label, true)
                                        chat.request = intent
                                    }, { Text(label) })
                                }
                            }
                            References(choice, catalog, greek)
                        }
                        ready -> Text(if (greek) "Με όσα ξέρουμε δεν μπορώ να προτείνω συγκεκριμένη διαδικασία." else tr("I don’t have enough to suggest a procedure for this situation."))
                    }
                    if (!processing) TextButton({ closeConversation(); directory() }) { Text(stringResource(R.string.directory_title)) }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(chat.draft, { chat.draft = it.take(1000) }, Modifier.weight(1f), enabled = !processing,
                    label = { Text(if (greek) "Το μήνυμά σας" else tr("Your message")) }, maxLines = 4,
                    trailingIcon = { IconButton({ ask(chat.draft) }, enabled = chat.draft.isNotBlank() && !processing) {
                        Icon(Icons.Outlined.ArrowUpward, if (greek) "Αποστολή" else tr("Send"))
                    } }, shape = MaterialTheme.shapes.large)
                VoicePrompt(chat.draft, 1000, enabled = !processing) { chat.draft = it }
                IconButton({ chat.clear() }, enabled = !processing) {
                    Icon(Icons.Outlined.DeleteOutline, if (greek) "Διαγραφή συζήτησης" else tr("Clear conversation"))
                }
            }
        }
    }
}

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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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

// Route requests for an authority, a legal conclusion or timing to the cited guide.
// A weak language model is never asked to decide whether someone qualifies.
internal fun needsGuide(text: String, request: Request): Boolean {
    if (request in setOf(Request.Source, Request.Limits, Request.Urgent)) return true
    val tokens = GreekTextNormalizer.normalize(text).split(' ')
    val sensitive = listOf("δικαιου", "παρανομ", "νομιμ", "νομικ", "προθεσμ", "καταγγελ", "αρμοδι",
        "dikaiou", "nomim", "nomik", "paranom", "prothesm", "kataggel", "armodi",
        "deadline", "entitle", "legal", "illegal", "lawsuit", "authority", "authorities", "compensation",
        "afat", "ligj", "termen", "drepturi", "срок", "закон", "право", "рок", "kanun", "süre", "yasal")
    if (tokens.any { token -> sensitive.any { token.startsWith(it) } }) return true
    return request == Request.Deadline && tokens.any { token ->
        listOf("days", "weeks", "ημερ", "μερε", "meres", "προλαβ", "until", "limit", "expires", "ληγ").any { token.startsWith(it) }
    }
}

// A generated guess may never displace a lexical match or write confirmed facts.
internal fun proposedTopics(found: List<Sector>, predictedKey: String?): List<Sector> {
    if (found.isNotEmpty()) return found.distinct().take(4)
    return listOfNotNull(sectors.singleOrNull { it.key == predictedKey })
}

internal data class Turn(val text: String, val mine: Boolean = false, val procedureId: String? = null, val generatedBy: ModelPack? = null)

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
    var assistantEnabled by mutableStateOf<Boolean?>(null)
    var generation by mutableLongStateOf(0L)
        private set
    fun invalidate() { generation++ }
    fun add(text: String, mine: Boolean = false, id: String? = null, generatedBy: ModelPack? = null) {
        if (turns.size >= 48) turns.removeAt(0)
        turns.add(Turn(text, mine, id, generatedBy))
    }
    fun clear() {
        invalidate()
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
    var job by remember { mutableStateOf<Job?>(null) }
    val processing = job != null
    var foreground by remember { mutableStateOf(true) }
    fun stop() {
        chat.invalidate()
        job?.cancel()
        job = null
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, chat) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                foreground = false
                stop()
            } else if (event == Lifecycle.Event.ON_START) foreground = true
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); stop() }
    }
    val eraseOnExit = LocalOptions.current.clearChat
    fun closeConversation() {
        stop()
        chat.visible = false
        if (eraseOnExit) chat.clear()
    }
    val runtime = onDeviceAssistant
    var pack by remember { mutableStateOf(runtime?.installed(context)) }
    val useModel = pack != null && chat.assistantEnabled != false
    LaunchedEffect(runtime) {
        if (runtime != null) try {
            awaitCancellation()
        } finally {
            withContext(NonCancellable) { runtime.release() }
        }
    }
    LaunchedEffect(runtime, foreground, processing, useModel, chat.generation) {
        if (runtime != null && !processing) {
            if (foreground && useModel && chat.turns.isNotEmpty()) delay(45_000L)
            runtime.release()
        }
    }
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
        if (raw.isBlank() || processing || !foreground) return
        val message = raw.trim()
        focus.clearFocus()
        chat.draft = ""
        chat.add(message, true)
        val intent = requestFor(message)
        chat.urgent = intent == Request.Urgent
        if (chat.urgent) return
        val found = suggestions(message, retriever, catalog, engine, labels, language)
        val selected = pack
        if (runtime != null && selected != null && useModel) {
            val sameTopic = sector != null && (found.isEmpty() || found.first() == sector)
            if (found.isNotEmpty()) {
                chat.proposals = if (sameTopic) emptyList() else found
                chat.topicText = message
            }
            chat.request = intent
            val guide = choice?.takeIf { sameTopic && chat.proposals.isEmpty() }
            if (needsGuide(message, intent)) {
                if (guide == null) {
                    chat.add(if (greek) "Για να το ελέγξουμε στις πηγές, χρειάζεται ο σχετικός οδηγός. Επιλέξτε θέμα ή γράψτε τι συνέβη."
                        else tr("Let’s check the sources in the relevant guide. Choose a topic or tell me what happened."))
                } else if (intent == Request.Topic) {
                    chat.request = Request.Source
                }
                return
            }
            val excerpt = guide?.let { guideReply(it, catalog, greek, Request.Topic) }
            val input = dialogue(chat.turns, language, excerpt)
            val token = chat.generation
            job = scope.launch {
                try {
                    val rawReply = runtime.answer(context.applicationContext, input)
                    if (chat.generation != token || !chat.visible) return@launch
                    val response = rawReply?.let { conversationText(it, input) }
                    when {
                        response != null -> chat.add(response, generatedBy = selected)
                        rawReply == null -> chat.add(if (greek) "Ο βοηθός δεν μπόρεσε να απαντήσει. Δοκιμάστε ξανά ή συνεχίστε με τους οδηγούς."
                            else tr("The assistant couldn’t reply. Try again or continue with the guides."))
                        else -> chat.add(if (greek) "Δεν μπορώ να επιβεβαιώσω την απάντηση. Ας ελέγξουμε μαζί τι λέει ο οδηγός."
                            else tr("I can’t verify that answer. Let’s check the guide together."))
                    }
                } finally {
                    if (chat.generation == token) job = null
                }
            }
            return
        }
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
        chat.proposals = proposedTopics(fallback, null)
        if (chat.proposals.isEmpty()) {
            chat.add(if (greek) "Δεν κατάλαβα ποιο είναι το θέμα. Δοκιμάστε μια λέξη όπως «δέμα» ή «μισθός»."
                else tr("I couldn’t place that. Try a word like “parcel” or “wages”."))
        } else {
            chat.topicText = message
            chat.request = intent
        }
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
                if (useModel) Text(if (greek) "Συζητάτε με τεχνητή νοημοσύνη στη συσκευή σας. Μπορεί να κάνει λάθη. Δεν παρέχει νομικές συμβουλές."
                    else tr("You’re chatting with AI on this device. It can make mistakes and doesn’t give legal advice."),
                    style = fonts.bodySmall, color = colors.onSurfaceVariant)
                else Text(if (greek) "Η συζήτηση μένει στη συσκευή. Οι απαντήσεις βασίζονται στους οδηγούς και δεν αποτελούν νομική συμβουλή."
                    else tr("This conversation stays on your device. Replies come from the guides and aren’t legal advice."),
                    style = fonts.bodySmall, color = colors.onSurfaceVariant)
                if (LocalLanguage.current !in listOf("el", "en")) Text(stringResource(R.string.partial), style = fonts.bodySmall)
            }
            items(chat.turns.toList()) { turn ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (turn.mine) Arrangement.End else Arrangement.Start) {
                    Surface(Modifier.fillMaxWidth(.9f), shape = MaterialTheme.shapes.large,
                        color = if (turn.mine) colors.primaryContainer else colors.surface) {
                        Column(Modifier.padding(14.dp)) {
                            turn.generatedBy?.let {
                                Text("AI · " + it.label.substringBefore(" ·"), style = fonts.labelMedium, color = colors.primary)
                            }
                            Text(turn.text)
                            turn.procedureId?.let { id -> catalog.procedureById(id)?.let { References(it, catalog, greek) } }
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when {
                        processing -> {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            TextButton(::stop) { Text(if (greek) "Διακοπή" else tr("Stop generating")) }
                        }
                        chat.urgent -> Primary(stringResource(R.string.urgent_text), onClick = emergency)
                        chat.proposals.isNotEmpty() -> {
                            if (useModel) Text(if (greek) "Σχετικοί οδηγοί" else tr("Related guides"), style = fonts.labelLarge)
                            else Text(if (greek) "Ποιο από αυτά ταιριάζει καλύτερα;" else tr("Which of these fits best?"), style = fonts.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                chat.proposals.forEach { topic ->
                                    SuggestionChip({
                                        chat.assistantEnabled = false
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
                        useModel && ready && question != null -> {
                            TextButton({ chat.assistantEnabled = false }) {
                                Text(if (greek) "Συνέχεια στον οδηγό" else tr("Continue in the guide"))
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
                        useModel && ready && choice != null && chat.request == Request.Topic -> {
                            TextButton({ chat.assistantEnabled = false }) {
                                Text(if (greek) choice.titleEl else tr(choice.titleEn))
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
            if (runtime != null && !processing && !chat.urgent) {
                AssistantControls(runtime, pack, useModel, greek) { model, enabled ->
                    pack = model
                    chat.assistantEnabled = enabled
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(chat.draft, { chat.draft = it.take(1000) }, Modifier.weight(1f), enabled = !processing,
                    label = { Text(if (greek) "Το μήνυμά σας" else tr("Your message")) }, maxLines = 4,
                    trailingIcon = { IconButton({ ask(chat.draft) }, enabled = chat.draft.isNotBlank() && !processing) {
                        Icon(Icons.Outlined.ArrowUpward, if (greek) "Αποστολή" else tr("Send"))
                    } }, shape = MaterialTheme.shapes.large)
                VoicePrompt(chat.draft, 1000, enabled = !processing) { chat.draft = it }
                IconButton({ stop(); chat.clear() }) {
                    Icon(Icons.Outlined.DeleteOutline, if (greek) "Διαγραφή συζήτησης" else tr("Clear conversation"))
                }
            }
        }
    }
}

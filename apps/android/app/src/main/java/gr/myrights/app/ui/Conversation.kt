package gr.myrights.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import gr.myrights.app.R
import androidx.compose.foundation.lazy.itemsIndexed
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
    Request.Next -> currentWalkthrough(choice, catalog)?.asReply(greek)
        ?: readingAdvice(choice, catalog, greek, timing = false)
        ?: readingAdvice(choice, catalog, greek, timing = true)
        ?: if (greek) "Ελέγξτε την επίσημη πηγή πριν προχωρήσετε." else tr("Check the official source before acting.")
    Request.Deadline -> readingAdvice(choice, catalog, greek, timing = true)?.let {
        it + "\n\n" + if (greek) "Ρωτήστε την αρμόδια υπηρεσία ποια προθεσμία ισχύει στη δική σας περίπτωση."
        else tr("These are general rules. Confirm the deadline for your case with the relevant office.")
    } ?: if (greek) "Δεν μπορώ να επιβεβαιώσω προθεσμία για την υπόθεσή σας. Ελέγξτε την πηγή πριν περιμένετε απάντηση." else tr("I can’t confirm a deadline for your case. Check the source before waiting for a reply.")
    Request.Evidence -> (if (greek) choice.evidenceChecklistEl else choice.evidenceChecklistEn.map { tr(it) }).joinToString("\n") { "• $it" }
    Request.Limits -> (if (greek) choice.exclusionsEl else choice.exclusionsEn.map { tr(it) }).joinToString("\n")
        .ifBlank { if (greek) "Δεν μπορώ να επιβεβαιώσω ποιες εξαιρέσεις ισχύουν για εσάς. Δείτε την αρχική πηγή."
            else tr("I can’t confirm which exceptions apply. Check the original source.") }
    Request.Source -> ""
    else -> if (greek) choice.summaryEl else tr(choice.summaryEn)
}

// Durations in a description are not automatically questions about a time limit.
// Match complete question phrases and preserve the Turkish distinction between
// "süre" (duration) and the English word "sure" before accent folding.
private val timingPhrases = listOf(
    "ποσο χρονο", "ποσεσ μερεσ", "ποσεσ ημερεσ", "ποσεσ εβδομαδεσ", "μεχρι ποια",
    "poso xrono", "poso chrono", "poses meres", "mexri pote", "mechri pote",
    "how long", "how much time", "how many days", "how many weeks", "how soon",
    "by when", "time limit", "too late", "sa kohe", "sa dite", "cat timp", "cate zile",
    "колко време", "колко дни", "до кога", "докога", "до када", "до кад", "колико дана", "колико времена",
    "do kada", "do kad", "koliko dana", "ne zaman", "ne kadar sure", "son tarih"
)
private val timingRoots = listOf(
    "προθεσμ", "περιθωρι", "ληγει", "ληξη", "εκπνε", "προλαβ", "prothesm", "perithori",
    "prolav", "deadline", "expiry", "expires", "expiration", "afat", "termen", "срок", "рок", "suresi"
)
// "Πότε" (when) and "ποτέ" (never) are identical after folding accents.
// For unaccented Greek or Greeklish, use negation within the same clause.
private val timingClause = Regex("[.,;!?·;\\n]+")
private val timingWord = Regex("[\\p{L}\\p{M}\\p{Nd}]+")
private val timingWords = setOf("ποτε", "pote", "when", "until")
private val negations = setOf("δε", "δεν", "μη", "μην", "ουτε", "de", "den", "mi", "min", "oute")

private fun asksAboutTiming(raw: String, tokens: List<String>): Boolean {
    if (tokens.any { token -> timingRoots.any { token.startsWith(it) } }) return true
    if ("süre" in raw.lowercase() || tokens.zipWithNext().any { (a, b) -> a == "kac" && b.startsWith("gun") }) return true
    val sentence = tokens.joinToString(" ", prefix = " ", postfix = " ")
    if (timingPhrases.any { " $it " in sentence }) return true
    // Keep references to earlier turns in the conversation.
    val history = listOf("when did i", "when i", "ποτε ειπα", "ποτε σου ειπα", "pote sou eipa")
    if (tokens.none { it in timingWords }) return false
    val original = java.text.Normalizer.normalize(raw.lowercase(), java.text.Normalizer.Form.NFC)
    return timingClause.split(original).any { part ->
        val surface = timingWord.findAll(part).map { it.value }.toList()
        val words = surface.map(GreekTextNormalizer::normalize)
        words.indices.any timing@{ index ->
            val word = words[index]
            if (word == "until") return@timing true
            if (word !in timingWords) return@timing false
            val phrase = words.subList(index, minOf(index + 3, words.size)).joinToString(" ")
            val negated = when (surface[index]) {
                "ποτέ" -> true
                "πότε", "when" -> false
                else -> words.getOrNull(index + 1) in negations ||
                    words.subList(maxOf(0, index - 5), index).any { it in negations }
            }
            !negated && history.none { phrase == it || phrase.startsWith("$it ") }
        }
    }
}

// Short follow-ups refer to the current guide. A time sequence in someone’s story
// ("they called me the next day") is not a request for instructions.
private val stepQuestions = setOf(
    "και τωρα", "τωρα τι", "τι κανω", "και τωρα τι κανω", "και μετα", "μετα τι", "και επειτα", "συνεχεια", "επομενο βημα", "βηματα",
    "kai tora", "kai twra", "tora ti", "twra ti", "kai meta", "meta ti", "epomeno vima", "epomeno bhma",
    "now what", "what now", "and now", "and then what", "what next", "what s next", "and then", "next", "next step", "next steps",
    "po tani", "po pastaj", "hapi tjeter", "si procedez", "ce urmeaza", "а сега", "какво следва",
    "и сад", "шта даље", "sta dalje", "peki simdi", "sonra ne"
)
private val stepPhrases = listOf(
    "τι να κανω", "τι κανω τωρα", "τι κανω μετα", "τι πρεπει να κανω", "τι μπορω να κανω",
    "πωσ προχωραω", "πωσ να προχωρησω", "πωσ συνεχιζω", "πωσ το κανω", "πωσ κανω καταγγελια",
    "πωσ υποβαλλω", "που υποβαλλω", "που να απευθυνθω", "που απευθυνομαι", "που να παω",
    "ποιο ειναι το επομενο", "ποια ειναι τα βηματα", "δειξε μου τα βηματα",
    "ti na kano", "ti kanw twra", "ti kano tora", "ti kanw meta", "ti kano meta", "ti na kanw",
    "ti prepei na kano", "ti prepei na kanw", "ti mporo na kano", "ti mporw na kanw", "pos proxorao",
    "pws proxwraw", "pos na proxoriso", "pos na proxorhsw", "pou na apefthintho", "pou na apefthyntho",
    "what should i do", "what do i do", "how do i proceed", "how do i file", "how can i file",
    "where do i file", "where can i file", "where should i go", "who should i contact", "what are the steps",
    "what is the next step", "what are my next steps", "what s my next step", "show me the steps", "what can i do next", "what happens next",
    "si te veproj", "cfare te bej", "si te vazhdoj", "ce fac acum", "ce trebuie sa fac", "cum procedez",
    "какво да направя", "как да постъпя", "како да поступим", "шта да радим", "sta da radim",
    "kako da postupim", "ne yapmaliyim", "nasil basvururum", "ne yapacagim"
)

private fun requestsSteps(tokens: List<String>): Boolean {
    val sentence = tokens.joinToString(" ").replace('ı', 'i')
    if (sentence in stepQuestions) return true
    val padded = " $sentence "
    return stepPhrases.any { " $it " in padded }
}

internal fun requestFor(raw: String): Request {
    if (EmergencyDetector.isEmergency(raw)) return Request.Urgent
    val tokens = GreekTextNormalizer.normalize(raw).split(' ')
    fun mentions(vararg roots: String) = tokens.any { t -> roots.any { t.startsWith(it) } }
    return when {
        asksAboutTiming(raw, tokens) -> Request.Deadline
        tokens.joinToString(" ") in setOf("τι χρειαζομαι", "τι θα χρειαστω", "ti xreiazomai", "ti tha xreiasto") -> Request.Evidence
        mentions("αποδεικ", "δικαιολογ", "χαρτι", "εγγραφο", "εγγραφα", "εγγραφων", "evidence", "document", "paperwork", "proof", "xartia", "dikaiolog", "eggrafa", "eggrafo", "dokument", "provat", "dovezi", "acte", "документ", "доказ", "belge", "kanit") -> Request.Evidence
        mentions("πηγη", "πηγε", "πηγω", "νομο", "αρθρο", "διαταξ", "εγκυκλ", "source", "law", "reference", "article", "statute", "nomos", "piges", "egkykl", "burim", "ligj", "surs", "lege", "източник", "извор", "закон", "kaynak", "kanun") -> Request.Source
        mentions("εξαιρεσ", "περιορισ", "except", "exclusions", "limits", "eksaires", "perjashtim", "exceptii", "изключени", "изуз", "istisna") -> Request.Limits
        requestsSteps(tokens) -> Request.Next
        else -> Request.Topic
    }
}

// A statement about papers may be followed by a question about what
// happened. Permit only concrete past events. A separate question, a request
// for a checklist, an obligation or a legal topic still needs the guide.
private val documentRequirement = Regex(
    """\b(?:πρεπει|χρειαζ\p{L}*|απαιτ\p{L}*|απαραιτητ\p{L}*|ισχυ\p{L}*|εγκυρ\p{L}*|νομ\p{L}*|αρθρ\p{L}*|""" +
        """διαταξ\p{L}*|πηγ\p{L}*|θεσμ\p{L}*|κανον\p{L}*|υποβ\p{L}*|εξαιρεσ\p{L}*|""" +
        """need\p{L}*|should|must|required?|requirements?|valid\p{L}*|rules?|laws?|regulation\p{L}*|""" +
        """statute\p{L}*|articles?|sources?|exceptions?|submit\p{L}*|αρκ\p{L}*)\b"""
)

private val pastDocumentQuestion = Regex(
    """^(?:(?:σου |σασ )?(?:ειπα|ανεφερα|εγραψα) (?:αν |οτι )?|αρα |τελικα )?""" +
        """(?:(?:τι |ποια |ποιο )?(?:(?:τα |το )?(?:εγγραφ[αο] |χαρτια |δικαιολογητικα |αντιγραφ[αο] ))?""" +
        """(?:τουσ |μου )?(?:τα |το )?(?:εστειλα|στειλαμε|εστειλαν|ελαβε|ελαβαν|ελαβα|πηρα|πηραν|παρελαβαν|παρελαβα|παραλαβαμε)""" +
        """(?: (?:(?:τα |το )?(?:εγγραφ[αο]|χαρτια|δικαιολογητικα|αντιγραφ[αο])(?: μου| μασ)?|τελικα))?""" +
        """|(?:(?:did|have) i (?:say |tell you |mention )(?:if |whether |that )?)?""" +
        """(?:(?:what|which) (?:documents? |papers? )?)?(?:(?:did|have) )?(?:they|i|we) """ +
        """(?:send|sent|receive|received|get|got|keep|kept|return(?:ed)?)""" +
        """(?: (?:it|them|anything|(?:the |my |our )?(?:documents?|papers?|paperwork|copies)))?)$"""
)

private fun recallsPaperwork(text: String): Boolean {
    val spoken = Greeklish.reading(text) ?: text
    val question = spoken.trim().trimEnd('?', ';', ';')
    if (question.any { it in "?;;" } || documentRequirement.containsMatchIn(GreekTextNormalizer.normalize(question)))
        return false
    val part = question.substringAfterLast('.').substringAfterLast('!').substringAfterLast('\n')
    return pastDocumentQuestion.matches(GreekTextNormalizer.normalize(part))
}

// Route requests for an authority, a legal conclusion or timing to the cited guide.
// A weak language model is never asked to decide whether someone qualifies.
internal fun needsGuide(text: String, request: Request): Boolean {
    if (request in setOf(Request.Next, Request.Source, Request.Limits, Request.Deadline, Request.Urgent)) return true
    val tokens = GreekTextNormalizer.normalize(text).split(' ')
    if (request == Request.Evidence && !recallsPaperwork(text)) {
        // "I sent the documents" is useful context. A request for a checklist
        // must come from the guide, even if a conversational model is installed.
        val ask = setOf("τι", "ποια", "ποιο", "ποιασ", "ποιαν", "χρειαζομαι", "απαιτουνται",
            "ti", "poia", "xreiazomai", "what", "which", "need", "required", "duhen", "duhet",
            "ce", "necesare", "какви", "кои", "која", "потребна", "hangi", "gerekli")
        if (tokens.size <= 2 || tokens.any { it in ask } || text.trimEnd().lastOrNull() in listOf('?', ';', ';')) return true
    }
    val sensitive = listOf("δικαιου", "δικαιωμα", "παρανομ", "νομιμ", "νομικ", "αποζημι", "ενστασ", "υποχρε", "οφειλ", "δικαστ", "προθεσμ", "καταγγελ", "αρμοδι",
        "dikaiou", "dikaiwm", "dikaiom", "apozimi", "enstas", "ypoxre", "nomim", "nomik", "paranom", "prothesm", "kataggel", "armodi",
        "deadline", "entitle", "rights", "obligat", "liabil", "appeal", "sue", "statutor", "legal", "illegal", "lawsuit", "authority", "authorities", "compensation",
        "afat", "ligj", "termen", "drepturi", "despagub", "срок", "закон", "право", "рок", "kanun", "yasal", "tazminat")
    return tokens.any { token -> sensitive.any { token.startsWith(it) } }
}

// A generated guess may never displace a lexical match or write confirmed facts.
internal fun proposedTopics(found: List<Sector>, predictedKey: String?): List<Sector> {
    if (found.isNotEmpty()) return found.distinct().take(4)
    return listOfNotNull(sectors.singleOrNull { it.key == predictedKey })
}

internal data class Turn(
    val text: String, val mine: Boolean = false, val procedureId: String? = null,
    val generatedBy: ModelPack? = null, val guideContext: Boolean = false,
    val lookup: CitationResult? = null,
    val isDraft: Boolean = false,
    val standalone: Boolean = false,
    val orderCount: OrderCount? = null,
    val draftOrder: OrderDraft? = null,
    val stepIndex: Int? = null
)

// Keep the pre-send navigation state only until another action changes the conversation.
// Corrections replace a typed exchange. They never undo a confirmed guide answer.
private data class Submitted(
    val prompt: Turn, val proposals: List<Sector>, val topic: String, val intent: Request, val urgent: Boolean,
    val position: StepPosition?, val suggested: SuggestedAnswer?, val intake: Intake
)

internal class ConversationState {
    val turns = mutableStateListOf<Turn>()
    // Keep the same state while the IME is connected. Replacing it on
    // Send can leave Android delivering the next keystrokes to the old field.
    val composer = TextFieldState()
    var draft: String
        get() = composer.text.toString()
        set(value) {
            if (value.isEmpty()) {
                composer.clearText()
                // Neither a submitted draft nor a rejected credential may
                // reappear via undo, including after clearing the conversation.
                composer.undoState.clearHistory()
            } else composer.setTextAndPlaceCursorAtEnd(value)
        }
    // A warning lives outside the transcript. A rejected edit must not erase a
    // valid exchange or become the draft restored by Undo or interruption.
    var privacyLanguage by mutableStateOf<String?>(null)
        private set
    fun interceptCredential(text: String, language: String): Boolean {
        if (!mentionsCredential(GreekTextNormalizer.normalize(text))) return false
        invalidate()
        draft = ""
        privacyLanguage = replyLanguage(listOf(Turn(text, mine = true)), language)
        if (EmergencyDetector.isEmergency(text)) {
            urgent = true
            position = null
        }
        return true
    }

    private var submitted by mutableStateOf<Submitted?>(null)
    val editable: Turn? get() = submitted?.prompt?.takeIf { !urgent && draft.isEmpty() }
    var suggested by mutableStateOf<SuggestedAnswer?>(null)
        private set
    fun submit(message: String, guideContext: Boolean = false, answer: SuggestedAnswer? = null) {
        val prior = suggested
        draft = ""
        add(message, true, guideContext = guideContext)
        submitted = Submitted(turns.last(), proposals, topicText, request, urgent, position, prior, intake)
        suggested = answer
        if (startsNewCase(message)) {
            intake = Intake()
            proposals = emptyList()
            topicText = message
            request = Request.Topic
            position = null
            suggested = null
        }
    }

    fun showChoices() {
        suggested = suggested?.copy(value = null)
    }

    fun confirmAnswer(prompt: String, label: String) {
        // Replace the unconfirmed echo with the actual choice. Do not retain
        // a rejected answer in a transcript as if it were a second fact.
        if (suggested != null && turns.lastOrNull()?.mine == true)
            turns.removeAt(turns.lastIndex)
        position = null
        add(prompt)
        add(label, mine = true)
    }

    fun rewind(prompt: Turn): Boolean {
        val saved = submitted?.takeIf { it.prompt === prompt } ?: return false
        val index = turns.indexOfLast { it === prompt }
        if (index < 0 || turns.lastIndex - index > 1 || draft.isNotEmpty()) return false
        invalidate()
        submitted = null
        while (turns.size > index) turns.removeAt(turns.lastIndex)
        proposals = saved.proposals
        topicText = saved.topic
        request = saved.intent
        urgent = saved.urgent
        position = saved.position
        suggested = saved.suggested
        intake = saved.intake
        return true
    }

    fun interrupt() {
        val prompt = submitted?.prompt ?: return
        if (turns.lastOrNull() === prompt && rewind(prompt)) draft = prompt.text
    }

    var proposals by mutableStateOf(emptyList<Sector>())
    var intake by mutableStateOf(Intake())
    var topicText by mutableStateOf("")
    var request by mutableStateOf(Request.Topic)
    var position by mutableStateOf<StepPosition?>(null)
    fun navigate(sequence: GuideSequence, start: StepPosition?, move: StepMove) {
        position = sequence.move(start, move)
        request = Request.Next
    }
    var urgent by mutableStateOf(false)
    var version by mutableStateOf<String?>(null)
    var visible by mutableStateOf(false)
    var generation by mutableLongStateOf(0L)
        private set
    fun invalidate() { generation++ }
    fun add(
        text: String, mine: Boolean = false, id: String? = null, generatedBy: ModelPack? = null,
        guideContext: Boolean = false, lookup: CitationResult? = null, isDraft: Boolean = false,
        standalone: Boolean = false, orderCount: OrderCount? = null, draftOrder: OrderDraft? = null,
        stepIndex: Int? = null
    ) {
        if (mine) {
            privacyLanguage = null
            submitted = null
            suggested = null
        }
        if (turns.size >= 48) turns.removeAt(0)
        turns.add(Turn(text, mine, id, generatedBy, guideContext, lookup, isDraft && generatedBy != null && !mine,
            standalone || orderCount != null, orderCount, draftOrder.takeIf { isDraft && generatedBy != null && !mine }, stepIndex))
    }
    fun chooseEdition(turn: Turn, citations: CitationIndex, code: String, greek: Boolean) {
        if (urgent || privacyLanguage != null || turns.lastOrNull() !== turn || turn.mine) return
        val next = citations.chooseEdition(turn.lookup ?: return, code) ?: return
        // This is a local reading choice, not another sent message. Preserve the
        // draft, original question, delivery boundary, edit history and guide.
        turns[turns.lastIndex] = turn.copy(text = if (turn.standalone) turn.text else next.reply(greek), lookup = next)
    }
    fun clear() {
        invalidate()
        submitted = null
        suggested = null
        turns.clear()
        privacyLanguage = null
        draft = ""
        topicText = ""
        proposals = emptyList()
        intake = Intake()
        position = null
        request = Request.Topic
        urgent = false
    }
}

@Composable
internal fun ConversationPage(
    chat: ConversationState, catalog: CatalogPackage, engine: RightsGraphEngine, retriever: LocalBm25Retriever,
    greek: Boolean, emergency: () -> Unit, openGuide: (Intake, Stage) -> Unit, directory: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val list = rememberLazyListState()
    var job by remember { mutableStateOf<Job?>(null) }
    val processing = job != null
    var editing by remember { mutableStateOf<Turn?>(null) }
    var resend by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var foreground by remember { mutableStateOf(true) }
    fun stop() {
        chat.invalidate()
        if (job != null) chat.interrupt()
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
    val options = LocalOptions.current
    val changeOptions = LocalChange.current
    val eraseOnExit = options.clearChat
    fun closeConversation() {
        stop()
        chat.visible = false
        if (eraseOnExit) chat.clear()
    }
    val runtime = onDeviceAssistant
    val storage = runtime?.currentInventory()
    val pack = storage?.pack
    val useModel = pack != null && options.assistantEnabled
    LaunchedEffect(runtime) {
        if (runtime != null) try {
            awaitCancellation()
        } finally {
            withContext(NonCancellable) { runtime.release() }
        }
    }
    // Submit keeps an ongoing check alive. Cancel on exit, in the background,
    // in guides-only mode and for emergencies. Only Send loads the engine.
    val preparing = foreground && useModel && !chat.urgent &&
        (options.checkOnOpen || processing || chat.draft.isNotBlank())
    LaunchedEffect(runtime, pack, preparing) {
        if (runtime != null && preparing && !processing) {
            delay(600)
            if (options.checkOnOpen || chat.draft.isNotBlank()) runtime.prepare(context.applicationContext)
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
    val matches = route?.let { result ->
        state.ordered(result).filterNot { it.procedure.id in result.earlierContactIds }
    }.orEmpty()
    val missingDetail = if (sector != null) questions.firstOrNull {
        it.key in setOf("region", "event_date") && state.isRelevant(it.key) &&
            it.key in route?.missingCriticalFacts.orEmpty()
    }?.forTopic(sector.key) else null
    val activeField = question ?: missingDetail
    val proposed = chat.suggested?.takeIf { activeField != null && it.matches(activeField, facts) }
    val choice = matches.firstOrNull()?.procedure
    val ready = !chat.urgent && sector != null && chat.proposals.isEmpty()

    var guideExpanded by remember(chat.turns.lastOrNull()) { mutableStateOf(false) }
    val citations = remember(catalog) { CitationIndex(catalog.sources) }
    val sequence = remember(ready, choice, catalog, facts) {
        if (ready && choice != null) guideSequence(choice, catalog, facts) else null
    }
    val bookmark = sequence?.current(chat.position)
    val page = if (chat.request == Request.Next && sequence != null)
        bookmark ?: sequence.move(null, StepMove.Next) else null
    val currentReply = if (!ready || choice == null) null else when {
        page != null && sequence != null -> sequence.reply(page, greek)
        else -> guideReply(choice, catalog, greek, chat.request)
    }
    val saveReply = fun() {
        if (choice == null || currentReply.isNullOrBlank()) return
        val index = page?.takeUnless { it.all }?.index
        if (chat.turns.lastOrNull() != Turn(currentReply, procedureId = choice.id, stepIndex = index)) {
            chat.add(currentReply, id = choice.id, stepIndex = index)
        }
    }
    val selectStep = fun(move: StepMove, label: String) {
        if (sequence == null || job != null || !foreground) return
        focus.clearFocus()
        saveReply()
        chat.add(label, mine = true)
        chat.navigate(sequence, page ?: bookmark, move)
    }
    // A reference to a local function can compare equal after recomposition and
    // leave the editor holding an old mode, selection or guide. Capture those
    // inputs directly so button, IME and edit use the same current submission.
    val ask = fun(raw: String) {
        if (raw.isBlank() || job != null || !foreground) return
        val message = raw.trim()
        focus.clearFocus()
        if (chat.interceptCredential(message, language)) return
        val fresh = startsNewCase(message)
        val priorTurns = if (fresh) emptyList() else activeCaseTurns(chat.turns)
        val selected = pack
        val withModel = runtime != null && selected != null && useModel
        val intent = requestFor(message)
        val lookup = if (intent == Request.Urgent) null else citations.forConversation(message, priorTurns.lastOrNull()?.lookup)
        val boundary = if (intent == Request.Urgent) null else contactBoundary(message, priorTurns)
        val action = boundary != null
        val move = if (!fresh && ready && choice != null && !action && lookup == null &&
            (intent == Request.Next || intent == Request.Topic)) stepCommand(message) else null
        val guideVisible = chat.turns.lastOrNull()?.let {
            it.lookup != null || (!guideExpanded && (it.standalone ||
                (it.generatedBy != null && (question != null || choice != null && chat.request == Request.Topic))))
        } != true
        if (!fresh && ready && guideVisible && intent != Request.Urgent && lookup == null && !action) {
            val answer = activeField?.suggestAnswer(message, facts)
            if (answer != null) {
                chat.submit(message, answer = answer)
                return
            }
        }
        if (move != null) {
            if (guideVisible) saveReply()
            chat.submit(message)
            if (sequence != null) chat.navigate(sequence, page ?: bookmark, move)
            else chat.request = Request.Next
            return
        }
        val viaGuide = !action && withModel && intent != Request.Urgent && lookup == null && needsGuide(message, intent)
        val replyLocale = if (intent == Request.Urgent) language else replyLanguage(priorTurns + Turn(message, mine = true), language)
        val count = if (!action && lookup == null && intent == Request.Topic && !needsGuide(message, intent))
            OrderCounts.respond(priorTurns, message, replyLocale) else null
        if (!action && count == null && guideVisible && intent != Request.Urgent && (!withModel || page != null)) {
            saveReply()
        }
        val orderReport = !withModel && !action && lookup == null && intent == Request.Topic &&
            count == null && OrderCounts.isReport(message, replyLocale)
        chat.submit(message, guideContext = viaGuide || orderReport)
        chat.urgent = intent == Request.Urgent
        if (chat.urgent) {
            chat.position = null
            return
        }
        if (!fresh && page != null) chat.position = page.copy(boundary = null)
        if (boundary != null) {
            chat.add(boundary.reply(replyLocale), lookup = lookup, standalone = true)
            return
        }
        if (lookup != null) {
            chat.add(lookup.reply(greek), lookup = lookup)
            return
        }
        if (count != null) {
            chat.add(count.answer(replyLocale), orderCount = count)
            return
        }
        val found = suggestions(message, retriever, catalog, engine, labels, language)
        if (found.isNotEmpty() && found.first() != sector) chat.position = null
        if (runtime != null && selected != null && useModel) {
            val sameTopic = !fresh && sector != null && (found.isEmpty() || found.first() == sector)
            if (found.isNotEmpty()) {
                chat.proposals = if (sameTopic) emptyList() else found
                chat.topicText = message
            }
            chat.request = intent
            val guide = choice?.takeIf { sameTopic && chat.proposals.isEmpty() }
            if (viaGuide) {
                if (!sameTopic || chat.proposals.isNotEmpty()) {
                    chat.add(if (greek) "Για να εντοπίσουμε τις σχετικές διατάξεις, επιλέξτε κατηγορία ή περιγράψτε το περιστατικό."
                        else tr("Let’s check the sources in the relevant guide. Choose a topic or tell me what happened."))
                } else if (intent == Request.Topic) {
                    chat.request = Request.Source
                }
                return
            }
            val excerpt = guide?.let { guideReply(it, catalog, greek, Request.Topic) }
            val input = dialogue(chat.turns, language, excerpt)
            val token = chat.generation
            job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                try {
                    val rawReply = runtime.answer(context.applicationContext, input, selected)
                    if (chat.generation != token || !chat.visible) return@launch
                    when (val response = rawReply?.let { screenReply(it, input) }) {
                        is ScreenedReply.Accepted -> chat.add(response.text, generatedBy = selected,
                            isDraft = input.isDraft, draftOrder = input.order)
                        ScreenedReply.UnsupportedAction -> chat.add(actionLimit(replyLocale), standalone = true)
                        null -> chat.add(if (greek) "Ο βοηθός δεν μπόρεσε να απαντήσει. Δοκιμάστε ξανά ή συνεχίστε με τους οδηγούς."
                            else tr("The assistant couldn’t reply. Try again or continue with the guides."))
                        ScreenedReply.Withheld -> chat.add(if (greek) "Η απάντηση δεν ήταν αρκετά αξιόπιστη για να εμφανιστεί. Δείτε τον σχετικό οδηγό ή διατυπώστε διαφορετικά την ερώτησή σας."
                            else tr("I can’t verify that answer. Let’s check the guide together."))
                    }
                } finally {
                    if (chat.generation == token) job = null
                }
            }
            job?.start()
            return
        }
        val normalized = GreekTextNormalizer.normalize(message)
        val exact = labels.keys.firstOrNull { GreekTextNormalizer.normalize(labels.getValue(it)) == normalized }
        if (!fresh && sector != null && intent != Request.Topic && exact == null &&
            (found.isEmpty() || found.first() == sector)) {
            chat.request = intent
            chat.proposals = emptyList()
            return
        }
        val fallback = (listOfNotNull(exact) + found).distinct()
        chat.proposals = proposedTopics(fallback, null)
        if (chat.proposals.isEmpty()) {
            chat.add(if (greek) "Δεν βρέθηκε αντίστοιχη κατηγορία. Δοκιμάστε μια λέξη που περιγράφει το πρόβλημα, όπως «δέμα» ή «μισθός»."
                else tr("I couldn’t place that. Try a word like “parcel” or “wages”."))
        } else {
            chat.topicText = message
            chat.request = intent
        }
    }

    val title = stringResource(R.string.ask)
    PageDialog(title, greek, ::closeConversation, actions = {
        if (chat.turns.isNotEmpty() || chat.draft.isNotEmpty() || chat.privacyLanguage != null) {
            IconButton({ deleting = true }) {
                Icon(Icons.Outlined.DeleteOutline, if (greek) "Διαγραφή συνομιλίας" else tr("Clear conversation"))
            }
        }
    }) {
        if (deleting) ConfirmClear(greek, { deleting = false }) {
            deleting = false
            editing = null
            stop()
            chat.clear()
        }
        editing?.let { original ->
            EditPrompt(original.text, greek, { editing = null }) { updated ->
                editing = null
                if (foreground && job == null && !chat.interceptCredential(updated, language) && chat.rewind(original)) {
                    // The current ask callback still belongs to the old page.
                    // Restore first, then submit with the recomposed route and
                    // position. An interrupted edit stays in the composer.
                    chat.draft = updated
                    resend = updated
                }
            }
        }
        LaunchedEffect(resend) {
            val replacement = resend ?: return@LaunchedEffect
            resend = null
            if (foreground && job == null && chat.draft == replacement) ask(replacement)
        }
        val privacy = chat.privacyLanguage
        LaunchedEffect(chat.turns.size, chat.turns.lastOrNull(), chat.proposals, processing, question, choice?.id,
            chat.request, privacy, if (privacy != null) chat.generation else null) {
            if (privacy != null) list.scrollToItem(chat.turns.size + 1)
            else if (chat.turns.isNotEmpty()) {
                // Show the newest answer from its beginning. Keep 112 and the stop action reachable.
                val tail = processing || chat.urgent || chat.turns.last().mine
                list.scrollToItem(chat.turns.size + if (tail) 1 else 0)
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("chat-transcript"), state = list, contentPadding = pageInsets,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                ConversationIntro(greek, useModel, chat.turns.isEmpty(), chat.draft.isEmpty() && privacy == null) {
                    chat.draft = it
                }
            }
            itemsIndexed(chat.turns.toList()) { index, turn ->
                MessageBubble(turn, catalog, greek, last = index == chat.turns.lastIndex,
                    editable = !processing && turn === chat.editable, edit = { editing = turn },
                    chooseEdition = if (index != chat.turns.lastIndex || processing || privacy != null) null else { code ->
                        if (foreground && job == null) chat.chooseEdition(turn, citations, code, greek)
                    })
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (privacy != null && !chat.urgent) {
                        CredentialActions(privacy) { topic ->
                            val guide = Intake().apply {
                                choose(topic, relevantQuestions(topic.key, catalog, engine).isEmpty())
                            }
                            closeConversation()
                            openGuide(guide, guide.stage)
                        }
                    }
                    when {
                        processing -> runtime?.let { AssistantActivity(it, greek, chat.generation) }
                        chat.urgent -> {
                            Primary(stringResource(R.string.urgent_text), onClick = emergency)
                            if (privacy != null) Notice(credentialNotice(privacy))
                        }
                        chat.turns.lastOrNull()?.lookup != null -> Unit
                        chat.turns.lastOrNull()?.standalone == true && !guideExpanded -> {
                            if (ready || chat.proposals.isNotEmpty()) TextButton({ guideExpanded = true }) {
                                Text(if (greek) "Συνέχεια στον οδηγό" else tr("Continue in the guide"))
                            }
                        }
                        chat.proposals.isNotEmpty() -> {
                            if (useModel) Text(if (greek) "Σχετικοί οδηγοί" else tr("Related guides"), style = fonts.labelLarge)
                            else Text(if (greek) "Ποια κατηγορία αφορά η υπόθεσή σας;" else tr("Which of these fits best?"), style = fonts.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                chat.proposals.forEach { topic ->
                                    SuggestionChip({
                                        val name = labels.getValue(topic)
                                        chat.add(name, true)
                                        if (state.sector != topic) chat.position = null
                                        if (state.sector != topic) chat.intake = Intake().apply {
                                            choose(topic, relevantQuestions(topic.key, catalog, engine).isEmpty())
                                        }
                                        chat.proposals = emptyList()
                                    }, { Text(labels.getValue(topic)) }, modifier = Modifier.testTag("chat-topic-" + topic.key))
                                }
                            }
                        }
                        useModel && ready && question != null && !guideExpanded && chat.turns.lastOrNull()?.generatedBy != null -> {
                            TextButton({ guideExpanded = true }) {
                                Text(if (greek) "Συνέχεια στον οδηγό" else tr("Continue in the guide"))
                            }
                        }
                        ready && question != null -> {
                            val prompt = if (greek) question.el else tr(question.en)
                            Text(prompt, style = fonts.titleMedium)
                            QuestionHelp(question, catalog, greek)
                            val label = question.answerLabel(greek)
                            fun confirm(id: String) {
                                chat.confirmAnswer(prompt, label(id))
                                state.answer(question.key, id)
                            }
                            if (proposed?.value != null) {
                                Text(label(proposed.value), Modifier.testTag("chat-suggested-answer")
                                    .semantics { liveRegion = LiveRegionMode.Polite }, style = fonts.titleSmall, color = colors.primary)
                                Primary(if (greek) "Επιβεβαίωση απάντησης" else tr("Confirm answer")) { confirm(proposed.value) }
                                TextButton({ chat.showChoices() }) {
                                    Text(if (greek) "Άλλη απάντηση" else tr("Choose a different answer"))
                                }
                            } else {
                                if (proposed != null) Text(if (greek) "Ποια από τις παρακάτω απαντήσεις εννοείτε;"
                                    else tr("Which of these answers did you mean?"))
                                AnswerChoices(question, null, greek) { confirm(it) }
                            }
                        }
                        ready && missingDetail != null && proposed?.value != null -> {
                            ConfirmDetail(state, missingDetail, greek, proposed.value) { text ->
                                chat.confirmAnswer(if (greek) missingDetail.el else tr(missingDetail.en), text)
                            }
                        }
                        useModel && ready && choice != null && chat.request == Request.Topic && !guideExpanded && chat.turns.lastOrNull()?.generatedBy != null -> {
                            TextButton({ guideExpanded = true }) {
                                Text(if (greek) choice.titleEl else tr(choice.titleEn))
                            }
                        }
                        ready && choice != null && route != null -> {
                            Text(if (greek) choice.titleEl else tr(choice.titleEn), Modifier.testTag("chat-current-" + choice.id),
                                style = fonts.titleMedium)
                            val reply = currentReply.orEmpty()
                            val walk = if (chat.request == Request.Next) currentWalkthrough(choice, catalog) else null
                            if (page != null && sequence != null) GuidedStep(sequence, page, catalog, greek, selectStep)
                            else if (walk != null) GuideSteps(walk, catalog, greek)
                            else if (reply.isNotBlank()) Text(reply)
                            if (!gr.myrights.rules.ReviewPolicy.procedure(catalog, choice)) {
                                DraftGuideLabel(greek)
                            }
                            route.freshnessWarning?.let { Notice(if (greek) it else tr(it)) }
                            matches.first().warnings.filterNot { it == route.freshnessWarning }.forEach { Notice(if (greek) it else tr(it)) }
                            Primary(if (greek) "Δείτε τον οδηγό" else tr("Open the guide")) {
                                closeConversation()
                                openGuide(state, Stage.Results)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(Request.Next to (if (greek) "Επόμενο βήμα" else tr("What next?")),
                                    Request.Evidence to (if (greek) "Δικαιολογητικά" else tr("What do I need?")),
                                    Request.Source to (if (greek) "Πηγές" else tr("Sources")),
                                    Request.Deadline to (if (greek) "Προθεσμία" else tr("Deadline"))).forEach { (intent, label) ->
                                    if (chat.request != intent) SuggestionChip({
                                        if (intent == Request.Next && sequence != null) selectStep(StepMove.Next, label)
                                        else {
                                            saveReply()
                                            chat.add(label, true)
                                            if (page != null) chat.position = page.copy(boundary = null)
                                            chat.request = intent
                                        }
                                    }, { Text(label) }, modifier = Modifier.testTag("chat-ask-" + intent.name))
                                }
                            }
                            if (matches.size > 1) {
                                Text(if (greek) "Άλλες διαδικασίες για την ίδια υπόθεση" else tr("Other options for this case"),
                                    style = fonts.titleSmall)
                                for (other in matches.drop(1)) {
                                    val alternative = other.procedure
                                    val label = if (greek) alternative.titleEl else tr(alternative.titleEn)
                                    OutlinedButton(onClick = {
                                        if (state.prefer(alternative.id, route)) {
                                            saveReply()
                                            chat.position = null
                                            chat.add(label, mine = true, guideContext = true)
                                        }
                                    }, modifier = Modifier.fillMaxWidth().testTag("chat-route-" + alternative.id)) {
                                        Text(label)
                                    }
                                }
                            }
                            for (group in route.notes.groupBy { it.procedure.id }.values) {
                                ProcedureReasons(group, state, catalog, greek, chat)
                            }
                            MissingAnswers(route.openQuestions(state).filterNot { it == missingDetail }, state, catalog, greek, chat)
                            if (missingDetail != null) {
                                Text(if (greek) "Μπορεί να υπάρχει και άλλη διαδικασία. Για να το ελέγξουμε, συμπληρώστε το στοιχείο που λείπει."
                                    else tr("One more detail could help us check for other options."), style = fonts.bodyMedium)
                                key(missingDetail.key) { ConfirmDetail(state, missingDetail, greek) }
                            }
                            if (page != null && sequence != null && !page.all) {
                                References(choice, catalog, greek, visibleLinks = sequence.walk.items[page.index].sourceIds)
                            } else References(choice, catalog, greek, walk)
                        }
                        ready -> {
                            if (route != null) {
                                if (route.notes.isNotEmpty()) {
                                    if (route.notes.any { !gr.myrights.rules.ReviewPolicy.procedure(catalog, it.procedure) }) {
                                        DraftGuideLabel(greek)
                                    }
                                    for (group in route.notes.groupBy { it.procedure.id }.values) {
                                        ProcedureReasons(group, state, catalog, greek, chat)
                                    }
                                }
                                MissingAnswers(route.openQuestions(state), state, catalog, greek, chat)
                            }
                            if (state.hasQuestions()) TextButton({
                                closeConversation()
                                openGuide(state, Stage.Details)
                            }) { Text(if (greek) "Αλλαγή απαντήσεων" else tr("Change answers")) }
                            BrowseCategory(sector, catalog, engine, greek)
                        }
                    }
                    if (!processing) TextButton({ closeConversation(); directory() }, contentPadding = PaddingValues(vertical = 8.dp)) {
                        Icon(Icons.Outlined.AccountBalance, null, Modifier.size(19.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.directory_title))
                    }
                }
            }
        }
        ChatInput(chat, greek, processing, ::stop, ask) {
            if (runtime != null && storage != null && !processing && !chat.urgent) {
                AssistantControls(runtime, storage, useModel, greek) { enabled ->
                    changeOptions { current -> current.copy(assistantEnabled = enabled) }
                }
            }
        }
    }
}

package gr.myrights.app.ui

import android.content.Context
import android.net.Uri
import gr.myrights.retrieval.GreekTextNormalizer
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow

internal const val ASSISTANT_TIMEOUT_MS = 120_000L

internal enum class ModelPack(
    val label: String, val size: Long, val sha: String, val ram: Long, val headroom: Long
) {
    GemmaLarge("Gemma 4 E4B · 3.49 GB", 3_486_040_064L,
        "5fe10535721076d52470ace26f54952b1648fbbaf5e56f707e5432a74dc5bd1d", 11_000_000_000L, 6_000_000_000L),
    Gemma("Gemma 4 E2B · 2.48 GB", 2_481_831_936L,
        "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415", 7_000_000_000L, 3_000_000_000L),
    Qwen("Qwen3 0.6B · 343 MB", 343_490_560L,
        "bf1aba9ce8d963124407353c6aa4cbf72eba78db21ae133de983eac672ce83e0", 2_300_000_000L, 950_000_000L)
}

// Allow space for native prepacking and leave Android a separate reserve.
// Never switch to uncached execution under pressure. It increases peak RAM.
internal fun canPrepare(pack: ModelPack, usable: Long): Boolean =
    usable >= pack.size * 3 / 2 + 768L * 1024 * 1024

// Operation state is transient. It contains neither conversation data nor file names.
internal sealed interface AssistantProgress {
    data object Idle : AssistantProgress
    data class Checking(val percent: Int) : AssistantProgress
    data object Loading : AssistantProgress
    data object Reading : AssistantProgress
    data object Writing : AssistantProgress
}

internal data class AssistantInventory(val pack: ModelPack?, val hasFiles: Boolean)

internal interface AssistantRuntime {
    val storageRevision: StateFlow<Long>
    fun inventory(context: Context): AssistantInventory
    val progress: StateFlow<AssistantProgress>
    fun installed(context: Context): ModelPack?
    fun supported(context: Context): List<ModelPack>
    suspend fun install(context: Context, uri: Uri): ModelPack?
    suspend fun remove(context: Context): Boolean
    suspend fun prepare(context: Context)
    suspend fun release()
    suspend fun answer(context: Context, input: Dialogue, expected: ModelPack? = null): String?
}

// Stream even the largest file, with a hard bound independent of provider metadata.
internal suspend fun checkPack(
    input: InputStream, output: OutputStream?, allowed: List<ModelPack>,
    bytesChecked: ((Long) -> Unit)? = null, room: () -> Long = { Long.MAX_VALUE }
): ModelPack? {
    val limit = allowed.maxOfOrNull { it.size } ?: return null
    val digest = MessageDigest.getInstance("SHA-256")
    val chunk = ByteArray(256 * 1024)
    var size = 0L
    while (true) {
        currentCoroutineContext().ensureActive()
        val n = input.read(chunk)
        if (n < 0) break
        if (n == 0 || size + n > limit) return null
        if (output != null && size % (8 * 1024 * 1024) < n && room() < 128L * 1024 * 1024) return null
        size += n
        digest.update(chunk, 0, n)
        output?.write(chunk, 0, n)
        bytesChecked?.invoke(size)
    }
    val hash = digest.digest().toHexString()
    return allowed.singleOrNull { it.size == size && it.sha == hash }
}

internal data class Exchange(val user: String, val reply: String)
internal data class Dialogue(
    val system: String, val previous: List<Exchange>, val message: String,
    // Excludes model-only reminders and grammatical examples.
    val account: String, val isDraft: Boolean,
    // Original typed turns retained for this request, in chronological order.
    val userTurns: List<String>, val order: OrderDraft? = null
)

private val englishCue = Regex(
    """(?i)\b(?:i|my|how|what|please|can|write|it|you|the|which|give|help|could|make|they|shorter|again|thanks|yes|no|simpler|instead|actually|more)\b"""
)
private val requestEnglish = Regex("""\b(in english|στα αγγλικα|sta agglika|sta anglika)\b""")
private val requestGreek = Regex("""\b(in greek|στα ελληνικα|sta ellinika|sta elinika)\b""")

// Follow short corrections in the language of the last real exchange. A guide's language,
// an emergency prompt or a cancelled message is not a conversation preference.
internal fun replyLanguage(turns: List<Turn>, language: String): String {
    if (language !in setOf("el", "en")) return language
    fun detect(text: String): String? {
        val normalized = GreekTextNormalizer.normalize(text)
        val english = requestEnglish.containsMatchIn(normalized)
        val greek = requestGreek.containsMatchIn(normalized)
        return when {
            english != greek -> if (english) "en" else "el"
            Greeklish.reading(text) != null || text.count { it in 'Α'..'ώ' } >= 2 -> "el"
            englishCue.containsMatchIn(text) -> "en"
            else -> null
        }
    }
    detect(turns.last().text)?.let { return it }
    for (i in turns.lastIndex - 1 downTo 0) {
        if (turns[i].mine && (turns[i].guideContext || turns[i + 1].orderCount != null))
            detect(turns[i].text)?.let { return it }
        if (i > 0 && turns[i].generatedBy != null && turns[i - 1].mine) {
            detect(turns[i - 1].text)?.let { return it }
        }
    }
    return language
}

// After accent folding, "ζήτησε" can be a past event or an instruction.
// Treat ambiguous verbs as edits only at the start of an instruction.
private val writingRequest = Regex(
    """\b(?:γραψε|γραψτε|γραψτο|γραψω|γραψεισ|γραψουμε|συνταξε|συνταξτε|διατυπωσ\p{L}*|ξαναγραψ\p{L}*|""" +
        """θελω (?:ενα |μια )?(?:μηνυμα|κειμενο|email|επιστολη)|συντομοτερ\p{L}*|πιο (?:συντομ|ευγενικ|επισημ)\p{L}*)\b"""
)
private val shortening = Regex("""\b(?:συντομοτερ\p{L}*|πιο συντομ\p{L}*)\b""")
private val changedOutcome = Regex(
    """\b(?:ζητησε|ζητηστε|να ζητ\p{L}*|αντι για|προτιμ\p{L}*|αλλα θελω|τελικα θελω)\b"""
)
private val editingInstruction = Regex(
    """^(?:σε παρακαλω |παρακαλω )?(?:ζητησε|διορθωσε|προσθεσε|αλλαξε|βγαλε|αφαιρεσε|ετοιμασε)\b"""
)

// Distinguish the sender from the polite plural used to address the recipient.
// An instruction about how to address the company does not make the sender a group.
private val senderVoice = Regex("""\b(?:πρωτο (?:προσωπο )?(ενικου?|πληθυντικου?)|εκ μερουσ (?:ολων|τησ ομαδασ)|για ολουσ μασ)\b""")

// Optional verb forms for the model. Leave the transcript intact.
// Give a verb only when the person used it, without introducing a different event.
private val senderForms = listOf(
    "πλήρωσα" to "πληρώσαμε", "παρήγγειλα" to "παραγγείλαμε",
    "παρέλαβα" to "παραλάβαμε", "έστειλα" to "στείλαμε",
    "αγόρασα" to "αγοράσαμε", "πήρα" to "πήραμε", "έκλεισα" to "κλείσαμε",
    "ζήτησα" to "ζητήσαμε", "έλαβα" to "λάβαμε", "έκανα" to "κάναμε",
    "επικοινώνησα" to "επικοινωνήσαμε", "υπέγραψα" to "υπογράψαμε",
    "έφερα" to "φέραμε", "έγραψα" to "γράψαμε", "έχασα" to "χάσαμε",
    "επέστρεψα" to "επιστρέψαμε", "κατέθεσα" to "καταθέσαμε", "παρέδωσα" to "παραδώσαμε",
    "ανέφερα" to "αναφέραμε", "ανέβασα" to "ανεβάσαμε", "υπέβαλα" to "υποβάλαμε",
    "είχα" to "είχαμε", "ήθελα" to "θέλαμε", "θέλω" to "θέλουμε"
)
private val groupVerbs = senderForms.associateBy { GreekTextNormalizer.normalize(it.second) }
private val individualVerbs = senderForms.associateBy { GreekTextNormalizer.normalize(it.first) }

// Small models sometimes append a plural ending to the stressed singular past.
// Only repair known forms, preserving the person, the tense and quoted passages.
private val pastPlurals = buildMap {
    for ((one, many) in senderForms) {
        if (!one.endsWith("α") || !many.endsWith("αμε") || many == one + "με") continue
        put(one + "με", many)
        put(one + "τε", many.dropLast(2) + "τε")
    }
}
private val greekWord = Regex("""(?<![\p{L}\p{M}])[Α-Ωα-ωΆΈΉΊΌΎΏάέήίόύώϊϋΐΰ]+(?![\p{L}\p{M}])""")

// Repair stress on the known past forms only. Avoid guessing between
// ambiguous spellings (e.g. ποτέ / πότε), all caps, brand codes or quotations.
private val pastStress = senderForms.flatMap { (one, many) ->
    if (one.endsWith("α") && many.endsWith("αμε")) listOf(one, many, many.dropLast(2) + "τε")
    else emptyList()
}.associateBy(GreekTextNormalizer::normalize)

private fun polishedReply(text: String): String {
    if (text.any { it in "«»“”\"'" }) return text
    val polished = greekWord.replace(text) { match ->
        val word = match.value
        val corrected = if (word.lowercase() == "παραγγείλα") "παρήγγειλα" else pastPlurals[word.lowercase()]
            ?: (if (word.endsWith("α") || word.endsWith("με") || word.endsWith("τε"))
                pastStress[GreekTextNormalizer.normalize(word)] else null)
            ?: return@replace word
        when (word) {
            word.lowercase() -> corrected
            word.lowercase().replaceFirstChar { it.uppercase() } -> corrected.replaceFirstChar { it.uppercase() }
            else -> word
        }
    }
    return GreekSpelling.agreement(polished)
}

// Recall questions can repeat the speaker's own words. Supply the matching
// polite second person, without changing the question or implying the event happened.
private fun addressReader(words: String): String {
    val past = words.split(" ").mapNotNull { individualVerbs[it] }.distinct()
        .filter { (_, plural) -> plural.endsWith("αμε") }.take(2)
    if (past.isEmpty()) return ""
    return past.joinToString(", ", " Απάντησε σε μένα. Αν χρειαστεί να επαναλάβεις κάποιο ρήμα, άλλαξε το πρόσωπο: ", ".") { (one, plural) ->
        "αντί για «$one» γράψε «${plural.dropLast(2)}τε»"
    }
}

private fun senderInstruction(normalized: String, requestedPlural: Boolean?, previous: String): String {
    val words = normalized.split(" ")
    val plural = requestedPlural ?: words.any { it == "εμεισ" || it in groupVerbs }
    val vocabulary = if (requestedPlural == null || words.any { it in groupVerbs || it in individualVerbs }) words
        else previous.split(" ")
    val forms = vocabulary.mapNotNull { groupVerbs[it] }.distinct().take(3)
    val wording = when {
        plural -> "Γράφουμε σε πρώτο πληθυντικό (εμείς, μας, θα θέλαμε). "
        forms.isNotEmpty() -> "Γράψε σε πρώτο ενικό. Άλλαξε τα ρήματα: " +
            forms.joinToString { (one, many) -> "$many → $one" } + ". Χρησιμοποίησε μου αντί για μας. "
        "ειχα" in vocabulary -> "Γράψε σε πρώτο ενικό. Κράτησε το «είχα» με το ρήμα όπως το είπα. "
        else -> "Πες σε πρώτο ενικό τι συνέβη, με τις δικές μου λέξεις. "
    }
    return wording + "Ανάφερε το συγκεκριμένο πρόβλημα. "
}

private val approximateQuantity = Regex("""\b(?:μερικ(?:α|οι|εσ|ουσ)|καμποσ(?:α|οι|εσ|ουσ)|λιγ(?:α|οι|εσ|ουσ)|μεροσ τησ|περιπου|σχεδον|some|several|few|part of|approximately)\b""")
// Apply the same draft attribution to the other interface languages. Keep
// requests to send a message separate from requests to help compose one.
private val localizedDraft = mapOf(
    "sq" to Regex("""\b(?:shkruaj(?:e|eni)?|me shkruani|harto(?:je|ni)?|riformulo(?:je)?|shkurtoje)\b"""),
    "ro" to Regex("""\b(?:scrie(?:ti)?|redacteaza|redactati|reformuleaza|scurteaza)\b"""),
    "bg" to Regex("""\b(?:напиш(?:и|ете|еш)|състави|редактираи|съкрати|пренапиши)\b"""),
    "sr" to Regex("""\b(?:напиши(?:те)?|напишеш|састави(?:те)?|преформулиши|скрати)\b"""),
    "tr" to Regex("""\b(?:yaz|yazar m[ıi]s[ıi]n|yazabilir misin|haz[ıi]rla|haz[ıi]rlar m[ıi]s[ıi]n|duzenle|k[ıi]salt)\b""")
)
private val englishDraft = Regex(
    """^(?:(?:can|could|would|will) you |(?:please |kindly )|(?:what|how) should i |help me |i (?:need|want) (?:you to |to )?){0,3}""" +
        """(?:write|draft|compose|edit|reword|rewrite|revise|shorten|rephrase|correct (?:it|the message)|""" +
        """fix (?:it|the message)|make (?:it|that) (?:more|shorter|polite|formal)|ask (?:them|for))\b"""
)
// "Without a greeting" is an edit only immediately after a generated message.
// Do not treat a question or a past request as an instruction to speak as the sender.
private val reviseLastDraft = Regex(
    """^(?:μην? (?:ζητησεισ|γραψεισ|αναφερεισ|πεισ|βαλεισ)|χωρισ (?:χαιρετισμο|εισαγωγη|ευχαριστιεσ)|""" +
        """(?:θελω|θα ηθελα) (?:μονο )?να (?:τουσ )?(?:ρωτησω|ζητησω)|""" +
        """(?:please )?(?:remove|leave out|change|add|no greeting|without (?:a |the )?greeting|""" +
        """(?:do not|don t) (?:ask|mention|say|include)))\b"""
)
// Distinguish an explicit request to the recipient from a request to write a message.
// Never select a remedy on the user's behalf.
private val askedForOutcome = Regex(
    """\b(?:ζητησ\p{L}*|ζητα\p{L}*|ρωτησ\p{L}*|να (?:μασ |μου )?(?:το |τα |τη |την |τον |τουσ |τισ )?""" +
        """(?:στειλ|αλλαξ|επισκευασ|ελεγξ|κανουν|δωσουν|πουν|δουν|ερθουν|μαθω|δηλωσ|επιστρεψ|φερουν|διορθωσ)\p{L}*|""" +
        """(?:θελω|προτιμω|θελαμε|ηθελα) (?:μια |μονο )?(?:επισκευη|αλλαγη|αντικατασταση|επιστροφη|ελεγχο))\b"""
)
private val plannedAction = Regex("""\bθα\b""")
private val explicitNegative = Regex("""\b(?:δε|δεν|ουτε|οχι|ποτε δεν)\b""")
private val countQuestion = Regex("""\b(?:ποσα|ποσεσ|ποσοι|ποσουσ|how many)\b""")
private val recallQuestion = Regex("""^(?:τι|ποιοσ|ποια|ποιο|ποιεσ|ποιου|ποιων|που|πωσ|ποτε|ποσο|ποσα|ποσεσ|ποσοι|ποσουσ|θυμασαι|με ποιον|σε ποιον|απο ποιον)\b""")

// Guide questions are addressed to the app, not the letter's recipient.
// Use the user's standalone statements in a draft. If the facts and the
// question are inseparable, keep the full account for context.
private val sentenceBoundary = Regex("""(?<=[.!;;?])\s+|\n+""")
private val guideQuestion = Regex(
    """^(?:τι|ποιοσ|ποια|ποιο|ποιον|που|πωσ|ποτε|ποσο|ποσα|""" +
        """what|which|who|where|how|when|can i|am i|do i|is there)\b"""
)

internal fun accountForDraft(text: String): String? {
    val sentences = text.trim().split(sentenceBoundary)
    val statements = sentences.filterNot { sentence ->
        sentence.endsWith('?') || sentence.endsWith(';') ||
            (sentence.endsWith(';') && sentence.any { it in 'Α'..'ώ' }) ||
            (sentence.lastOrNull()?.isLetter() == true &&
                guideQuestion.containsMatchIn(GreekTextNormalizer.normalize(sentence)))
    }
    if (statements.size == sentences.size || statements.none { it.count(Char::isLetter) >= 5 }) return null
    return statements.joinToString(" ")
}

// Preserve complete pairs. A cancelled request, emergency or unconfirmed guide choice is never
// replayed as a model response. The user's latest message always takes priority.
internal fun asksForDraft(current: String, language: String): Boolean {
    val normalized = GreekTextNormalizer.normalize(current)
    return writingRequest.containsMatchIn(normalized) || senderVoice.containsMatchIn(normalized) ||
        localizedDraft[language]?.containsMatchIn(normalized) == true ||
        current.split('.', '!', ';', '?', ';', '\n', ',').any { clause ->
            val start = GreekTextNormalizer.normalize(clause)
            englishDraft.containsMatchIn(start) || editingInstruction.containsMatchIn(start)
        }
}

internal fun dialogue(turns: List<Turn>, language: String, excerpt: String?): Dialogue {
    val latest = turns.last()
    require(latest.mine && latest.text.isNotBlank())
    val responseLanguage = replyLanguage(turns, language)
    val lang = when (responseLanguage) {
        "el" -> "Greek (Ελληνικά)"
        "sq" -> "Albanian"
        "ro" -> "Romanian"
        "bg" -> "Bulgarian"
        "sr" -> "Serbian (Cyrillic)"
        "tr" -> "Turkish"
        else -> "English"
    }
    fun read(text: String) = if (language in setOf("el", "en")) Greeklish.reading(text) ?: text else text
    val current = if (responseLanguage == "en") latest.text else read(latest.text)
    // A reply to a question addresses the person asking. Only a draft should
    // adopt their voice. Check for writing requests even if they end in '?'.
    val normalized = GreekTextNormalizer.normalize(current)
    val requestedPlural = if (responseLanguage == "el") senderVoice.findAll(normalized).lastOrNull()
        ?.let { !it.groupValues[1].startsWith("ενικ") } else null
    val previousAccount = if (requestedPlural != null && turns.getOrNull(turns.lastIndex - 1)?.generatedBy != null)
        turns.getOrNull(turns.lastIndex - 2)?.takeIf { it.mine }?.let { GreekTextNormalizer.normalize(read(it.text)) }.orEmpty()
    else ""
    val afterDraft = turns.getOrNull(turns.lastIndex - 1)?.let { it.isDraft && it.generatedBy != null } == true
    val drafting = asksForDraft(current, responseLanguage) ||
        (afterDraft && current.split('.', '!', ';', '?', ';', '\n', ',').any { clause ->
            reviseLastDraft.containsMatchIn(GreekTextNormalizer.normalize(clause))
        })
    val question = responseLanguage == "el" && !drafting &&
        (current.trimEnd().lastOrNull()?.let { it in "?;;" } == true || recallQuestion.containsMatchIn(normalized))
    // For a choice between alternatives, avoid repeating earlier verbs
    // as a final instruction. They can distract from the actual question.
    val lastClause = if (question) GreekTextNormalizer.normalize(
        current.trimEnd(' ', '\n', '\r', '?', ';', ';', '.', '!')
            .substringAfterLast('.').substringAfterLast('!').substringAfterLast('?')
            .substringAfterLast(';').substringAfterLast(';').substringAfterLast('\n')
    ) else ""
    val selecting = question && lastClause.removePrefix("σε ").removePrefix("απο ").substringBefore(' ') in
        setOf("ποιο", "ποια", "ποιοσ", "ποιεσ", "ποιον")
    val count = !drafting && responseLanguage in setOf("el", "en") && countQuestion.containsMatchIn(normalized)
    val instructions = if (count && approximateQuantity.containsMatchIn(normalized)) {
        "Answer in $lang. An approximate or partial amount is unknown, not zero. " +
            "Ask one brief question to clarify the vague quantity. No object names, numbers or advice. " +
            if (responseLanguage == "el")
                "Αν δεν είναι σαφές πόσα παρέλαβα, ρώτησε απλώς «Πόσα παραλάβατε;»."
            else "Ask for the exact count."
    } else if (count) {
        "Answer in $lang, in one short sentence. Write quantities in words. " +
            "Use the user's latest corrected quantities, not earlier drafts. " +
            "If asked how many are missing, subtract the number received from the number expected for the same item. " +
            "Never guess. No legal advice, names or dates. " +
            if (responseLanguage == "el")
                "Όταν λείπει ένα αντικείμενο, γράψε «Σας λείπει» στον ενικό. " +
                    "Αν λείπουν στοιχεία για παραλαβή, ρώτησε μόνο ό,τι δεν ξέρεις: " +
                    "«Πόσα περιμένατε;», «Πόσα παραλάβατε;» ή «Πόσα περιμένατε και πόσα παραλάβατε;»."
            else "Ask for missing quantities only if needed. Do not ask again for known details."
    } else if (selecting) {
        "Απάντησε φυσικά στα ελληνικά, σε μία πρόταση. Δώσε κατευθείαν την πληροφορία που ζητά η τελευταία ερώτηση. " +
            "Αν ρωτώ ποιο από δύο, ξεκίνα με αυτό που ταιριάζει στην ερώτηση. " +
            "Πρόσεξε την άρνηση. Κράτησε ακριβώς τον βαθμό της ζημιάς ή της βεβαιότητας που περιέγραψα. " +
            "Μια διόρθωση αλλάζει μόνο το στοιχείο που διόρθωσα. " +
            "Αν κάτι δεν προκύπτει από όσα είπα, πες μου τι λείπει. " +
            "Μίλα μου στον πληθυντικό, χωρίς εισαγωγή, ονόματα, ημερομηνίες ή νομικές συμβουλές."
    } else if (question && plannedAction.containsMatchIn(normalized) && !explicitNegative.containsMatchIn(normalized)) {
        "Απάντησε στα ελληνικά. Explain in one short sentence what the user was actually told. " +
            "Address the user as εσείς. If the result was not stated, say it is still unknown. " +
            "A promise to act later is neither confirmation nor refusal. No advice, names or dates."
    } else if (question && afterDraft && lastClause != normalized) {
        "Απάντησε στην τελευταία ερώτηση στα ελληνικά, με μία πρόταση. " +
            "Βασίσου σε όσα μόλις σου είπα. Η προηγούμενη απάντησή σου ήταν προσχέδιο, όχι γεγονός. " +
            "Αν κάτι άλλαξε, πες μου τι ισχύει τώρα σύμφωνα με τη δική μου περιγραφή. " +
            "Μην υποθέσεις άλλα στοιχεία. Μίλα μου στον πληθυντικό, χωρίς νομικές συμβουλές, ονόματα ή ημερομηνίες."
    } else if (question) {
        "Απάντησε στα ελληνικά. Answer the last question in one sentence, using what the user said. " +
            "Address the user as εσείς. Remember what did NOT happen. A correction overrides earlier information. " +
            "Do not give legal advice, names or dates. " +
            "Examples: Δεν έκανα κράτηση. Έκανα κράτηση; → Όχι, δεν κάνατε κράτηση. " +
            "Αγόρασα ένα βιβλίο. Ποιος ήταν ο τίτλος; → Δεν αναφέρατε τον τίτλο. " +
            "Μου μίλησαν από κοντά. Πώς επικοινώνησαν; → Σας μίλησαν από κοντά."
    } else if (responseLanguage == "el" && !drafting) {
        "Απάντησε σύντομα και φυσικά στα ελληνικά. Μίλα στον πληθυντικό. " +
            "Λάβε υπόψη μόνο όσα σου είπα και τυχόν διορθώσεις. Για νομικά θέματα παρέπεμψε στον οδηγό. " +
            "Μην προσθέτεις ημερομηνίες ή προσωπικά στοιχεία. " +
            "Αν περιγράφω ένα πρόβλημα, ρώτησέ με τι θα ήθελα να γίνει. Μην γράψεις ακόμα μήνυμα."
    } else if (responseLanguage == "el" && turns.any { it.generatedBy != null } &&
        shortening.containsMatchIn(normalized) && !changedOutcome.containsMatchIn(normalized) && requestedPlural == null) {
        "Απάντησε στα ελληνικά. Edit the last draft in everyday Greek, keeping its wording where possible. " +
            "Cut the introduction, greeting, closing and redundant words. Keep the specific item and problem. " +
            "Include any new request from the user. Return only the shorter message. No dates, names or legal claims."
    } else if (responseLanguage == "el") {
        val direct = askedForOutcome.containsMatchIn(normalized)
        val ending = if (direct)
            "In the second sentence, turn my request into a direct, polite question to the recipient. Use Μπορείτε and the correct noun. "
        else "Close with a brief, polite question, e.g. «Τι προτείνετε;» or «Πώς μπορεί να λυθεί το πρόβλημα;». Do not choose a remedy. "
        "Απάντησε στα ελληνικά. Write only the customer's message in natural everyday Greek. " +
            "Address the business directly in the polite plural. Use my wording and corrections. " +
            senderInstruction(normalized, requestedPlural, previousAccount) +
            ending + "Two short sentences. No names, dates, legal claims or invented facts."
    } else if (responseLanguage == "en" && drafting && afterDraft) {
        "Write only the finished message to the recipient. Two short sentences in plain English. " +
            "Start with the current problem alone. Leave out the history of the edits and anything already resolved. " +
            "Keep relevant details. Ask for the latest requested action. " +
            "No names, dates, invented details or legal claims."
    } else if (responseLanguage == "en" && drafting) {
        "Respond in English. Write only the message to the recipient. Two short sentences in plain, friendly English. " +
            "Describe what happened in first person. Apply my latest correction. " +
            "Ask for the outcome I requested, or ask how we can resolve this. " +
            "Use only facts I supplied. No headings, dates, names, personal details or legal advice."
    } else if (responseLanguage == "en") {
        "Respond in English. Answer the latest question briefly and directly using only the facts I gave you. " +
            "Apply corrections to the details that changed. Keep track of who did what and what did not happen. " +
            "Say when a detail was not mentioned. Leave out names and dates. Never request identifiers or give legal advice. " +
            "Refer legal questions to the guides."
    } else "Respond in $lang, unless asked to switch. Use only facts from this conversation, including corrections. " +
        "Do not invent details. Leave out dates, time references and names. Never ask for identifiers, submit anything or give legal advice. " +
        "Refer legal questions to the guides. Answer briefly. If asked to write or edit, output only the finished message. " +
        "For a message to someone, greet them, explain what happened in first person and make the requested change. " +
        "Finish with a polite request. If no outcome was specified, ask how to proceed."
    val system = instructions +
        (excerpt?.takeIf { it.isNotBlank() }?.let { "\nGuide for context only: " + it.take(420) } ?: "")
    // Make it clear that a follow-up asks about this exchange. The assistant
    // has no access to the user's accounts or external records.
    val reminder = if (question && afterDraft && lastClause != normalized && !selecting && !count) {
        "Με βάση μόνο όσα σου αναφέρω, τι συμπέρασμα βγάζεις; "
    } else if (question && recallQuestion.containsMatchIn(normalized)) {
        "Με βάση όσα σου είπα προηγουμένως, απάντησε στην ερώτηση: "
    } else ""
    val address = if (question) addressReader(if (selecting) lastClause else normalized) else ""
    var budget = 3900 - address.toByteArray().size - system.toByteArray().size - current.toByteArray().size - reminder.toByteArray().size
    // A guide or an order calculation can answer before the model is involved.
    // Carry only the user's typed account forward, in the user role, once.
    // Never replay guide responses, choices, cancelled prompts or emergencies.
    val kept = mutableListOf(latest.text)
    fun withAccount(index: Int, prompt: String, writing: Boolean): String {
        var result = prompt
        for (i in index - 1 downTo 0) {
            val turn = turns[i]
            if (turn.generatedBy != null) break
            if (!turn.mine) continue
            val orderQuestion = turns[i + 1].orderCount != null
            if (!turn.guideContext && !orderQuestion) continue
            // The previous question was for the guide. It is not a request
            // to the recipient of a letter or a part of that letter.
            val report = read(turn.text)
            val facts = if (writing && responseLanguage in setOf("el", "en")) accountForDraft(report) else null
            val prefix = when {
                facts != null -> "$facts "
                orderQuestion && responseLanguage == "el" -> "Σχετικά με την παραγγελία είχα γράψει: «$report»\n"
                orderQuestion -> "I wrote this about the order: “$report”\n"
                writing && responseLanguage == "el" ->
                    "Πριν είχα ρωτήσει τον οδηγό: «$report»\nΚράτησε μόνο όσα συνέβησαν. Άφησε έξω την ερώτησή μου. "
                writing && responseLanguage == "en" ->
                    "I asked the guide: “$report”\nUse only the events. Omit my earlier question. "
                responseLanguage == "el" ->
                    "Η περιγραφή μου στον οδηγό: «$report»\nΜε βάση το περιστατικό, κάνε μόνο το εξής: "
                else -> "Earlier question for the guide: “$report”\nMy current request only: "
            }
            val size = prefix.toByteArray().size
            if (size > budget) {
                // Older turns must not displace a correction that no longer fits.
                budget = 0
                break
            }
            budget -= size
            kept.add(turn.text)
            result = prefix + result
        }
        return result
    }
    // A follow-up draft should see the latest quantities exactly once.
    // Keep source statements for screening, never use a generated reply as
    // evidence. Leave other kinds of follow-up with the normal history.
    val preceding = turns.getOrNull(turns.lastIndex - 1)
    val editingOrder = preceding?.draftOrder?.takeIf { afterDraft && it.greek == (responseLanguage == "el") }
    val order = preceding?.orderCount ?: editingOrder?.next
    if (drafting && order != null && OrderCounts.isReport(current, responseLanguage)) {
        // A new order should not inherit the previous item's details or reply.
        return Dialogue(system, emptyList(), current, current, true, listOf(latest.text))
    }
    if (drafting && order?.missing != null && responseLanguage in setOf("el", "en")) {
        val history = (maxOf(0, turns.lastIndex - 12) until turns.lastIndex).mapNotNull { i ->
            val t = turns[i]
            t.takeIf { it.mine && (it.guideContext || turns[i + 1].orderCount != null || turns[i + 1].generatedBy != null) }
        }.takeLast(order.statements)
        val revised = OrderFacts.draft(order, history, responseLanguage, requestedPlural ?: editingOrder?.plural)
        if (revised != null) {
            val prompt = revised.opening + "\n" + current
            // The first sentence can change person. Replaying a previous
            // opening makes small models copy the old voice into the edit.
            val closing = editingOrder?.let {
                preceding.text.takeIf { text -> text.startsWith(it.opening) }
                    ?.removePrefix(it.opening)?.trim()?.takeIf(String::isNotEmpty)
            }
            val previous = if (closing != null && history.isNotEmpty())
                listOf(Exchange(read(history.last().text), closing)) else emptyList()
            val size = previous.sumOf { it.user.toByteArray().size + it.reply.toByteArray().size + 48 }
            if (size + revised.instruction.toByteArray().size + prompt.toByteArray().size <= 3900)
                return Dialogue(revised.instruction, previous, prompt, current, drafting,
                    history.map { it.text } + latest.text, revised)
        }
    }
    val message = withAccount(turns.lastIndex, current, drafting)
    val pairs = mutableListOf<Exchange>()
    for (i in turns.lastIndex - 1 downTo 1) {
        val user = turns[i - 1]
        val reply = turns[i]
        if (!user.mine || reply.generatedBy == null) continue
        val priorOrder = reply.draftOrder
        val report = read(user.text)
        val pairPrompt = if (priorOrder != null) priorOrder.opening + "\n" + report else report
        budget -= pairPrompt.toByteArray().size + reply.text.toByteArray().size + 48
        if (budget < 0) break
        kept.add(user.text)
        if (priorOrder != null) {
            // Do not feed earlier, superseded amounts back into a later request.
            pairs.add(Exchange(pairPrompt, reply.text))
            break
        }
        pairs.add(Exchange(withAccount(i - 1, report, reply.isDraft), reply.text))
        if (pairs.size == 6) break
    }
    val prompt = (if (pairs.isEmpty() || message != current) message else reminder + current) + address
    // Explicit edits get inflection cues only for verbs shared by the last account
    // and its draft. Do not copy model inventions, a guide or an interrupted turn.
    if (requestedPlural == null || previousAccount.isEmpty() || pairs.isEmpty() || message != current)
        return Dialogue(system, pairs.reversed(), prompt, message, drafting, kept.reversed())
    val from = if (requestedPlural) individualVerbs else groupVerbs
    val account = previousAccount.split(" ").toSet()
    val edit = GreekTextNormalizer.normalize(pairs.first().reply).split(" ")
        .filter { it in account }.mapNotNull { from[it] }.distinct().take(3)
        .joinToString(" ") { (one, many) ->
            if (requestedPlural) "Αντί για «$one» γράψε «$many»." else "Αντί για «$many» γράψε «$one»."
        }
    return Dialogue(system, pairs.reversed(), if (edit.isEmpty() || edit.toByteArray().size + 1 > budget) prompt else "$prompt $edit", message, drafting, kept.reversed())
}

// A supplementary check on generated prose, never a validator of legal truth.
// Keep exact figures, contacts, authoritative claims and model control text out of chat.
private val restricted = Regex(
    """(?:https?[:/]|www\.|[\p{L}\d.-]+\.(?:gr|com|org|eu|net)\b|@|[€$£]|<[^>]*>|""" +
        """\b(?:law|article|deadline|entitled|legally|must|obliged|lawsuit|statute|regulation|guaranteed|""" +
        """days?|weeks?|months?|years?|hours?|νόμο\p{L}*|άρθρ\p{L}*|υποχρε\p{L}*|δικαιού\p{L}*|""" +
        """προθεσμ\p{L}*|οφείλ\p{L}*|ημ[έε]ρ\p{L}*|μέρες|μήνες|εβδομάδ\p{L}*|ώρες|""" +
        """ligj\p{L}*|afat\p{L}*|lege\p{L}*|termen\p{L}*|закон\p{L}*|рок\p{L}*|срок\p{L}*|kanun\p{L}*|süre\p{L}*)\b)""", RegexOption.IGNORE_CASE
)

// Capitalised Greek often drops stress marks. Check the folded form too.
// The model has no submission tool and cannot confirm delivery or eligibility.
private val unsupportedClaim = Regex(
    """\b(?:νομ[οω]\p{L}*|αρθρ\p{L}*|δικαιου\p{L}*|δικαιωμα\p{L}*|προθεσμ\p{L}*|οφειλ\p{L}*|""" +
        """ημερ\p{L}*|μερεσ|μηνεσ|εβδομαδ\p{L}*|ωρεσ|νομιμ\p{L}*|παρανομ\p{L}*|""" +
        """(?:εστειλα|υπεβαλα|κατεθεσα) (?:ηδη )?(?:το |την? )?\p{L}+ σασ|""" +
        """(?:εγινε|ολοκληρωθηκε) η υποβολη|υποβληθηκε επιτυχωσ|""" +
        """you (?:qualify|are eligible|have the right)|i (?:have |already )?(?:submitted|sent|filed) your|""" +
        """successfully (?:filed|submitted)|submission (?:was )?successful)\b"""
)

private val timeReferences = Regex(
    """\b(?:today|yesterday|tomorrow|tonight|σήμερα|χθες|χτες|αύριο|απόψε|sot|dje|nesër|azi|ieri|mâine|днес|вчера|утре|данас|јуче|сутра|bugün|dün|yarın)\b""", RegexOption.IGNORE_CASE
)

private val identifiers = Regex(
    """\b(?:αριθμ\p{L}* (?:τησ |τησ δικησ σασ )?(?:παραγγελιασ|ταυτοτητασ|λογαριασμου|καρτασ|τηλεφωνου)|""" +
        """ονοματεπωνυμ\p{L}*|αφμ|αμκα|iban|pin|password|(?:order|account|card|phone|identity) (?:number|id)|""" +
        """full name|social security|tracking (?:number|code)|κωδικ\p{L}* προσβασησ)\b"""
)

// A draft should have a single greeting even when the time of day is unknown.
private val greetingAlternatives = Regex(
    """^(?:καλημέρα|καλησπέρα)(?: σας)?\s*/\s*(?:καλημέρα|καλησπέρα)(?: σας)?(?=[,!.\s])""",
    RegexOption.IGNORE_CASE
)

// A generated word can contain letters from unrelated scripts. Preserve
// names and brands only if the user supplied the exact spelling. Combining
// marks alone are not a change of alphabet.
private val letterWord = Regex("""\p{L}[\p{L}\p{M}]*""")
private val supportedScripts = setOf(Character.UnicodeScript.GREEK,
    Character.UnicodeScript.LATIN, Character.UnicodeScript.CYRILLIC)

private fun unusualWords(text: String): Sequence<String> = letterWord.findAll(text)
    .map { it.value }.filter { word ->
        var prior: Character.UnicodeScript? = null
        var i = 0
        while (i < word.length) {
            val cp = Character.codePointAt(word, i)
            i += Character.charCount(cp)
            if (!Character.isLetter(cp)) continue
            val script = Character.UnicodeScript.of(cp)
            if (script !in supportedScripts || (prior != null && prior != script)) return@filter true
            prior = script
        }
        false
    }

internal sealed interface ScreenedReply {
    data class Accepted(val text: String) : ScreenedReply
    data object UnsupportedAction : ScreenedReply
    data object Withheld : ScreenedReply
}

internal fun conversationText(raw: String, request: Dialogue): String? =
    (screenReply(raw, request) as? ScreenedReply.Accepted)?.text

internal fun screenReply(raw: String, request: Dialogue): ScreenedReply {
    val cleaned = raw.substringAfterLast("</think>").trim()
    val text = polishedReply(cleaned.removeSurrounding("\"").removeSurrounding("“", "”").removeSurrounding("«", "»").trim())
        .replaceFirst(greetingAlternatives, "Γεια σας")
        .replace(Regex("""(?m)^[ \t]*[1-9][.)][ \t]+(?=\p{L})"""), "• ")
    if (text.isEmpty() || text.length > 1600) return ScreenedReply.Withheld
    val words = GreekTextNormalizer.normalize(text)
    if (unsupportedContact(text, words, request)) return ScreenedReply.UnsupportedAction
    if (request.order?.let { !OrderFacts.agrees(text, it.count) } == true) return ScreenedReply.Withheld
    if (text.any { it.isDigit() } || restricted.containsMatchIn(text)) return ScreenedReply.Withheld
    if (identifiers.containsMatchIn(words) || unsupportedClaim.containsMatchIn(words)) return ScreenedReply.Withheld
    val facts = request.userTurns.joinToString(" ")
    val unusual = unusualWords(text).toSet()
    if (unusual.isNotEmpty() && !unusualWords(facts).toSet().containsAll(unusual)) return ScreenedReply.Withheld
    val stated = timeReferences.findAll(facts).map { it.value.lowercase() }.toSet()
    if (timeReferences.findAll(text).any { it.value.lowercase() !in stated }) return ScreenedReply.Withheld
    val prompt = GreekTextNormalizer.normalize(request.account)
    if (words.isEmpty() || words == prompt || words == GreekTextNormalizer.normalize(request.message) || request.previous.lastOrNull()?.reply == text) return ScreenedReply.Withheld
    // A model can echo the last question after an introductory statement or
    // a recall cue. Quoting it or changing punctuation is still not an answer.
    if (text.last() in "?;;" && words.count { it == ' ' } >= 2 && prompt.endsWith(" $words")) return ScreenedReply.Withheld
    if (text.any { Character.getType(it) == Character.CONTROL.toInt() && it !in "\n\t" }) return ScreenedReply.Withheld
    if (text.length > 100 && text.windowed(32, 16).groupingBy { it }.eachCount().any { it.value >= 3 }) return ScreenedReply.Withheld
    val order = request.order ?: return ScreenedReply.Accepted(text)
    val lead = GreekTextNormalizer.normalize(order.opening)
    if (restricted.containsMatchIn(order.opening) || identifiers.containsMatchIn(lead) ||
        unsupportedClaim.containsMatchIn(lead) || unsupportedContact(order.opening, lead, request)) return ScreenedReply.Withheld
    val closing = order.closing(text, request.account) ?: return ScreenedReply.Withheld
    return ScreenedReply.Accepted(order.opening + " " + closing)
}

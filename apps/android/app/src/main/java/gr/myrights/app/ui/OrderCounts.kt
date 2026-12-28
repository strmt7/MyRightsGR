package gr.myrights.app.ui

import gr.myrights.retrieval.GreekTextNormalizer

// A local calculation on the quantities the user typed. Never copy a model
// answer into either operand, change case facts, or calculate time or money.
internal data class OrderCount(
    val expected: Int? = null,
    val received: Int? = null,
    val item: String? = null,
    val question: String = "",
    val ambiguous: Boolean = false,
    val ordered: Boolean = false,
    val asGroup: Boolean? = null,
    val statements: Int = 0
) {
    val missing: Int? get() = if (!ambiguous && expected != null && received != null && expected >= received)
        expected - received else null

    fun answer(language: String): String {
        val greek = language == "el"
        val difference = missing
        val quantity = when (question) {
            "ποσεσ" -> "Πόσες"
            "ποσοι" -> "Πόσους"
            else -> "Πόσα"
        }
        if (ambiguous || (received == null && expected == null))
            return if (greek) "Ας δούμε ένα είδος τη φορά. Πόσα τεμάχια περιμένατε και πόσα παραλάβατε;"
                else tr("Let’s take one item at a time. How many did you expect and how many did you receive?")
        if (received == null) return if (greek) "$quantity παραλάβατε;" else tr("How many did you receive?")
        if (expected == null) return if (greek) "$quantity περιμένατε;" else tr("How many were you expecting?")
        if (difference == null) return if (greek)
            "Αν κατάλαβα σωστά, παραλάβατε περισσότερα από όσα περιμένατε. Ισχύει;"
            else tr("It sounds like you received more than you expected. Is that right?")
        val result = if (greek) when (difference) {
            0 -> "Δεν λείπει κάτι."
            1 -> when (question) {
                "ποσεσ" -> "Λείπει μία."
                "ποσοι" -> "Λείπει ένας."
                else -> "Λείπει ένα."
            }
            2 -> "Λείπουν δύο."
            3 -> if (question == "ποσα") "Λείπουν τρία." else "Λείπουν τρεις."
            4 -> if (question == "ποσα") "Λείπουν τέσσερα." else "Λείπουν τέσσερις."
            else -> "Λείπουν $difference."
        } else when (difference) {
            0 -> tr("Nothing is missing.")
            1 -> tr("You’re missing one.")
            else -> tr("You’re missing {0}.", difference)
        }
        return "$result\n$expected − $received = $difference"
    }
}

internal object OrderCounts {
    private val counts = buildMap {
        listOf(
            "zero μηδεν", "one ενα εναν ενασ μια", "two δυο", "three τρια τρεισ",
            "four τεσσερα τεσσερισ", "five πεντε", "six εξι", "seven επτα εφτα",
            "eight οκτω οχτω", "nine εννεα εννια", "ten δεκα", "eleven ενδεκα",
            "twelve δωδεκα", "thirteen δεκατρια δεκατρεισ", "fourteen δεκατεσσερα δεκατεσσερισ",
            "fifteen δεκαπεντε", "sixteen δεκαεξι", "seventeen δεκαεπτα δεκαεφτα",
            "eighteen δεκαοκτω δεκαοχτω", "nineteen δεκαεννεα δεκαεννια", "twenty εικοσι"
        ).forEachIndexed { n, names -> for (name in names.split(' ')) put(name, n) }
    }
    private val whole = Regex("""(?:0|[1-9][0-9]{0,3})""")
    internal fun number(word: String) = counts[word] ?: word.takeIf { whole.matches(it) }?.toInt()
    private val question = Regex("""\b(how many|ποσα|ποσεσ|ποσοι)\b""")
    private val leadIn = Regex(
        """(?:(?:αρα|επομενωσ|οποτε|λοιπον|τελικα|και|τοτε|εν τελει|so|then|and|in the end|in total|altogether) ?){1,3}"""
    )
    private val missingGreek = Regex("""^(?:τελικα )?(.*?)(?:μου |μασ )?λειπουν(?: τελικα| ακομη| ακομα)?$""")
    private val missingEnglish = Regex("""^(.*?)(?:are |am i |are we |were )?(?:(?:still|actually) )?missing(?: in total| altogether| then)?$""")
    private val unsafe = Regex("""[\p{Sc}%/@#≤≥<>≈±]|(?:[.,:+−–—-]\s*\d)|\d\s*[-–—×+]""")
    private val unsupportedUnits = Regex(
        """\b(?:ημερ\p{L}*|μερ(?:α|εσ)|εβδομαδ\p{L}*|μην(?:α|εσ)|χρον\p{L}*|ωρ(?:α|εσ)|λεπτ\p{L}*|""" +
            """ευρω|χρηματα|κιλα|γραμ\p{L}*|μετρ\p{L}*|λιτρα|δοσεισ|εργασιμ\p{L}*|ατομ\p{L}*|ανθρωπ\p{L}*|""" +
            """days?|weeks?|months?|years?|hours?|minutes?|euros?|cents?|money|payments?|kg|meters?|litres?|people)\b"""
    )
    private val imprecise = Regex(
        """\b(?:αν|μεταξυ|μαλλον|τουλαχιστον|εωσ|περιπου|σχεδον|η|ισωσ|ακομα|επιπλεον|αλλαζω|πρωτο|""" +
            """ακομη|παραπανω|παλι|κι αλλα|και αλλα|μαζι|εκτοσ|μοιρασ\p{L}*|καθε|ανα|ουτε|μοιρα|""" +
            """if|another|more|less|extra|each|additional|again|somewhere|at least|approximately|about|maybe|almost|or|not|never|""" +
            """hundred|thousand|dozen|half|quarter|damaged|broken|defective|wrong|to|per|other|pair of|""" +
            """εκατο\p{L}*|χιλι\p{L}*|ντουζιν\p{L}*|μισ\p{L}*|σωρο|κατεστραμμ\p{L}*|χαλασμ\p{L}*|σπασμ\p{L}*)\b"""
    )
    private val parts = Regex("""[.;;?!,\n]+""")
    private val joins = Regex("""\s+(?:και|αλλα|and|but)\s+""")
    private val change = Regex("""^(?:διορθωση|λαθοσ|τελικα|εννοουσα|actually|correction|sorry|i meant|in fact)\b\s*""")
    private val ordered = Regex(
        """^(?:(?:i|we) (?:had |actually )?(?:ordered|expected|was expecting|were expecting)|""" +
            """(?:παρηγγειλα|παραγγειλα|παραγγειλαμε|περιμενα|περιμεναμε|(?:ειχα|ειχαμε) παραγγειλει)) """
    )
    private val arrived = Regex(
        """^(?:(?:(?:i|we) )?(?:(?:only|actually) )?(?:received|got)|παρελαβα|παραλαβαμε|ελαβα|λαβαμε|""" +
            """(?:μου |μασ )?(?:ηρθε|ηρθαν|εφεραν|παρεδωσαν|εφτασαν|εφτασε)) """
    )
    private val delivery = Regex("""^(.+?) (?:arrived|came|ηρθε|ηρθαν|εφτασε|εφτασαν)$""")
    private val zero = setOf("δεν παρελαβα τιποτα", "δεν ηρθε τιποτα", "δεν ελαβα τιποτα",
        "i received nothing", "nothing arrived", "i got none")
    private val generic = setOf("", "them", "of them", "item", "items", "pieces", "units", "τεμαχια", "κομματια",
        "απο αυτα", "cope", "bucati", "броя", "комада", "adet", "tane")
    private val skipped = Regex("""^(?:γραψ\p{L}*|συνταξε|please write|write|draft|can you write|make it)\b""")
    private val words = Regex("""\p{L}+(?: \p{L}+){0,2}""")

    private enum class Side { Expected, Received }
    private val group = Regex("""^(?:παραγγειλαμε|παραλαβαμε|περιμεναμε|λαβαμε|ειχαμε|μασ|we)\b""")
    private val individual = Regex("""^(?:παρηγγειλα|παραγγειλα|παρελαβα|ελαβα|περιμενα|ειχα|μου|i)\b""")
    private val placed = Regex("""\b(?:παρηγγειλα|παραγγειλα|παραγγειλαμε|παραγγειλει|ordered)\b""")
    private data class Fact(
        val side: Side, val value: Int?, val item: String?,
        val speaker: Boolean? = null, val ordered: Boolean = false
    )
    private data class Change(val facts: List<Fact>, val correction: Boolean, val unclear: Boolean)

    internal fun itemKey(text: String): String? {
        if (text in generic) return null
        // Nominative vs accusative in a question about the same Greek noun.
        return if (text.length > 4 && text.endsWith("ουσ")) text.dropLast(3) + "οι" else text
    }

    private fun fact(text: String, pending: Side?): Fact? {
        if (text in zero) return Fact(Side.Received, 0, null)
        val (side, value) = when {
            ordered.containsMatchIn(text) -> Side.Expected to ordered.replaceFirst(text, "")
            arrived.containsMatchIn(text) -> Side.Received to arrived.replaceFirst(text, "")
            delivery.matches(text) -> Side.Received to delivery.matchEntire(text)!!.groupValues[1]
            pending != null -> pending to text
            else -> return null
        }
        val amount = value.removePrefix("μονο ").removePrefix("only ").removePrefix("τα ")
        val token = amount.substringBefore(' ')
        val count = number(token)
        val unit = amount.substringAfter(' ', "")
        val speaker = when {
            group.containsMatchIn(text) -> true
            individual.containsMatchIn(text) -> false
            else -> null
        }
        val placedOrder = side == Side.Expected && placed.containsMatchIn(text)
        if (count == null) return Fact(side, null, null, speaker, placedOrder)
        if (unit.isNotEmpty() && (!words.matches(unit) || unit.split(' ').any { it in counts })) return null
        return Fact(side, count, itemKey(unit), speaker, placedOrder)
    }

    private fun parse(original: String, pending: Side?): Change {
        var changed = false
        var unclear = unsafe.containsMatchIn(original)
        val facts = mutableListOf<Fact>()
        for (part in parts.split(original)) {
            val text = GreekTextNormalizer.normalize(part).removeSuffix(" and").removeSuffix(" και")
            if (text.isBlank() || skipped.containsMatchIn(text)) continue
            if (change.containsMatchIn(text)) changed = true
            val remainder = text.replaceFirst(change, "").removePrefix("but ").removePrefix("αλλα ")
            if (remainder.isEmpty()) continue
            if (imprecise.containsMatchIn(remainder) || unsupportedUnits.containsMatchIn(remainder)) unclear = true
            for (clause in joins.split(remainder)) {
                val parsed = fact(clause, pending)
                if (parsed != null) facts.add(parsed) else unclear = true
            }
        }
        if (facts.map { it.side }.distinct().size != facts.size || changed && facts.isEmpty()) unclear = true
        return Change(facts, changed, unclear)
    }

    private fun apply(before: OrderCount?, change: Change, question: String, target: String?): OrderCount {
        val missing = OrderCount(question = question, ambiguous = true)
        if (change.unclear) return missing
        val order = change.facts.singleOrNull { it.side == Side.Expected }
        val received = change.facts.singleOrNull { it.side == Side.Received }
        // A new complete pair can stand on its own. Never combine different
        // orders or add together partial shipments on an assumption.
        val prior = before?.takeUnless { order != null && received != null }
        if (prior?.ambiguous == true) return missing
        val items = listOfNotNull(prior?.item, order?.item, received?.item, target).distinct()
        if (items.size > 1) return missing
        if (!change.correction && (order != null && prior?.expected != null ||
                received != null && prior?.received != null)) return missing
        val speakers = listOfNotNull(prior?.asGroup, order?.speaker, received?.speaker).distinct()
        if (speakers.size > 1) return missing
        return OrderCount(
            expected = if (order != null) order.value else prior?.expected,
            received = if (received != null) received.value else prior?.received,
            item = items.firstOrNull(), question = question,
            ordered = order?.ordered ?: prior?.ordered ?: false,
            asGroup = speakers.singleOrNull(),
            statements = (prior?.statements ?: 0) + 1
        )
    }

    private fun pending(previous: OrderCount?): Side? = when {
        previous == null || previous.ambiguous -> null
        previous.received == null && previous.expected != null -> Side.Received
        previous.expected == null && previous.received != null -> Side.Expected
        else -> null
    }

    fun isReport(text: String, language: String): Boolean {
        if (unsafe.containsMatchIn(text) || text.trimEnd().lastOrNull() in listOf('?', ';', ';')) return false
        val current = OrderVocabulary.read(text, language) ?: return false
        val report = parse(current, null)
        return !report.unclear && report.facts.any { it.value != null }
    }

    fun respond(prior: List<Turn>, message: String, language: String): OrderCount? {
        val previous = prior.lastOrNull()?.let { it.orderCount ?: it.draftOrder?.next }

        val current = OrderVocabulary.read(message, language) ?: return null
        val folded = GreekTextNormalizer.normalize(current)
        if (unsupportedUnits.containsMatchIn(folded) || skipped.containsMatchIn(folded) ||
            asksForDraft(message, language)) return null
        val asking = question.find(folded)
        if (asking == null) {
            if (previous == null || unsafe.containsMatchIn(message) || message.trimEnd().lastOrNull() in listOf('?', ';', ';')) return null
            val update = parse(current, pending(previous))
            if (update.facts.isEmpty() || update.unclear) return null
            if (pending(previous) == null && !previous.ambiguous && !update.correction) return null
            if (update.facts.none { it.value != null }) return null
            return apply(previous, update, previous.question, null)
        }

        val form = asking.value
        val rest = folded.substring(asking.range.last + 1).trim()
        val match = (if (form == "how many") missingEnglish else missingGreek).matchEntire(rest) ?: return null
        val unit = match.groupValues[1].trim()
        if (unit.isNotBlank() && !words.matches(unit)) return null
        if (unsafe.containsMatchIn(message) || question.findAll(folded).count() != 1)
            return OrderCount(question = form, ambiguous = true)
        // Locate the question in the original spelling, preserving punctuation
        // between quantity statements. Folded offsets need not be UTF-16 offsets.
        val clauses = parts.split(current)
        val index = clauses.indexOfFirst { question.containsMatchIn(GreekTextNormalizer.normalize(it)) }
        if (index < 0) return OrderCount(question = form, ambiguous = true)
        val before = GreekTextNormalizer.normalize(clauses[index]).substringBefore(form)
        // "Τελικά πόσα λείπουν;" asks for the result. "Τελικά παρέλαβα
        // τρία" replaces a quantity. Ignore only complete linking clauses
        // right before this question, never a correction or a new fact.
        val statement = (clauses.take(index) + before).dropLastWhile {
            val prefix = GreekTextNormalizer.normalize(it)
            prefix.isEmpty() || leadIn.matches(prefix)
        }.joinToString(". ")
        val update = parse(statement, pending(previous))
        if (update.facts.size == 2 || (update.unclear && update.facts.isNotEmpty()) || previous != null)
            return apply(previous, update, form, itemKey(unit))

        var history: OrderCount? = null
        for (i in maxOf(0, prior.size - 12) until prior.lastIndex) {
            val user = prior[i]
            val reply = prior[i + 1]
            if (!user.mine || (!user.guideContext && reply.generatedBy == null)) continue
            val text = OrderVocabulary.read(user.text, language)
            if (text == null || unsafe.containsMatchIn(user.text)) {
                history = null
                continue
            }
            val report = parse(text, null)
            history = if (report.facts.isEmpty() && !report.correction) null else apply(history, report, form, null)
        }
        if (history == null && update.facts.isEmpty()) return null
        return apply(history, update, form, itemKey(unit))
    }
}

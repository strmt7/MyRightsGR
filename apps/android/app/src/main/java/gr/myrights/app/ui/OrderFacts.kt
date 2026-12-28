package gr.myrights.app.ui

import gr.myrights.retrieval.GreekTextNormalizer

internal data class OrderDraft(val count: OrderCount, val opening: String, val plural: Boolean, val greek: Boolean) {
    // A follow-up still relies on the user's own counts. Retain the span of
    // the request that produced this draft, never parse the generated text.
    val next: OrderCount get() = count.copy(statements = count.statements + 1)

    fun closing(response: String, request: String): String? {
        // Screen the whole reply before extracting a single closing request.
        // An optional generic description of a short delivery is redundant.
        val tail = response.removePrefix(opening).trim()
        val intro = tail.substringBefore('.', "")
        val text = if (shortDelivery.matches(GreekTextNormalizer.normalize(intro)) &&
            count.missing?.let { it > 0 } == true && intro.none { it in "?!;;" })
            tail.substringAfter('.').trim() else tail
        val words = GreekTextNormalizer.normalize(text)
        val asked = GreekTextNormalizer.normalize(request)
        val polite = text.endsWith('.') && politeRequest.containsMatchIn(words)
        if (text.isEmpty() || (!polite && text.last() !in "?;;") ||
            text.dropLast(1).any { it in "?!;;.\n" } ||
            repeatsEvent.containsMatchIn(words) || inventedForm.containsMatchIn(words) ||
            (plural && singular.containsMatchIn(words))) return null
        // An operand can be true in the opening yet wrong in a request
        // ("send the six" when six arrived and only four are missing).
        if (words.split(' ').mapNotNull(OrderCounts::number).any { it != count.missing }) return null
        if (count.missing == 0 && outstanding.containsMatchIn(words)) return null
        if (shipment.containsMatchIn(asked)) {
            if (negated.containsMatchIn(asked)) {
                if (shipment.containsMatchIn(words)) return null
            } else if (!shipment.containsMatchIn(words)) return null
        }
        if (explanation.containsMatchIn(asked) && !explanation.containsMatchIn(words)) return null
        for (action in remedies) {
            if (action.containsMatchIn(words) && (!action.containsMatchIn(asked) || negated.containsMatchIn(asked))) return null
        }
        return text
    }

    private companion object {
        val shortDelivery = Regex(
            """(?:(?:i|we) received (?:my|our|the) order but )?(?:it (?:seems|appears) (?:that )?)?""" +
                """(?:some items|part of (?:my|our|the) order) (?:are|is) missing(?: from (?:my|our|the) (?:order|delivery))?"""
        )
        val politeRequest = Regex("""^(?:please |kindly |παρακαλω |σασ παρακαλω |θα ηθελα |θα θελαμε )""")
        val outstanding = Regex("""\b(?:remaining|rest|missing|υπολοιπ\p{L}*|λειπ\p{L}*)\b""")
        val shipment = Regex("""\b(?:στειλ\p{L}*|αποστειλ\p{L}*|αποστολ\p{L}*|send|sending|sent|ship|shipment|shipped|shipping|dispatch)\b""")
        val negated = Regex("""\b(?:χωρισ|μην?|δεν|not|don t|without|avoid)\b""")
        val explanation = Regex("""\b(?:τι συνεβη|τι εγινε|τι πηγε στραβα|why|explain|what happened|what went wrong|reason for)\b""")
        val remedies = listOf(
            Regex("""\b(?:επιστροφ\p{L}*|refund\p{L}*)\b"""),
            Regex("""\b(?:αποζημιωσ\p{L}*|compensat\p{L}*)\b"""),
            Regex("""\b(?:ακυρωσ\p{L}*|cancel\p{L}*)\b""")
        )
        val repeatsEvent = Regex("""\b(?:παρηγγειλα|παραγγειλ[αω]|παραγγειλαμε|παρελαβα|παραλαβαμε|περιμεναμε|περιμενα|i ordered|we ordered|i received|we received)\b""")
        val inventedForm = Regex("""\bλειπτ\p{L}*\b""")
        val singular = Regex("""\b(?:μου|εμενα|εγω|να με|my|i|me|mine)\b""")
    }

    val instruction: String get() {
        if (greek) {
            val sender = if (plural) "Το μήνυμα είναι εκ μέρους της ομάδας μας. Χρησιμοποίησε «μας»."
                else "Γράφω για δική μου παραγγελία, σε πρώτο ενικό."
            val context = when {
                count.missing == 0 -> "Παρέλαβα όλη την παραγγελία. Μη γράψεις ότι λείπει κάτι."
                count.received == 0 -> "Δεν έχει φτάσει τίποτα."
                else -> "Έχω ήδη περιγράψει τη μερική παράδοση στο κατάστημα."
            }
            return "$context " +
                "$sender Συνέχισέ το με μία μόνο σύντομη, ευγενική ερώτηση σε απλά ελληνικά. " +
                (if (count.missing == 0) "" else "Αν μιλήσεις για κάτι που δεν παραδόθηκε, πες «ό,τι λείπει» ή «το υπόλοιπο της παραγγελίας». ") +
                "Ζήτησε ευθέως αυτό που θέλω. Αν δεν ζήτησα κάτι συγκεκριμένο, ρώτησε «Πώς μπορούμε να προχωρήσουμε;». " +
                "Γράψε μόνο την τελική ερώτηση, χωρίς χαιρετισμό, αριθμούς, ονόματα ή νομικές συμβουλές."
        }
        val speaker = if (plural) "We are writing as a group. Use we, us or our." else "I am the sender."
        val context = when {
            count.missing == 0 -> "The entire order arrived. Do not imply that anything is missing."
            count.received == 0 -> "Nothing arrived."
            else -> "The first sentence already describes the partial delivery."
        }
        return "$speaker $context " +
            "Return only one brief, polite question or request to the shop in natural English. " +
            "Keep my exact request. Do not propose a different solution. No greeting, numbers or legal advice."
    }
}

// Use the latest unambiguous user counts in the first sentence. The model
// writes only the final request. It does not get the superseded amounts.
// The surface form is taken from the writer, never from a generated answer.
internal object OrderFacts {
    private val phrases = Regex("""\p{L}+""")
    private val greek = "μηδέν ένα δύο τρία τέσσερα πέντε έξι επτά οκτώ εννέα δέκα έντεκα δώδεκα δεκατρία δεκατέσσερα δεκαπέντε δεκαέξι δεκαεπτά δεκαοκτώ δεκαεννέα είκοσι".split(' ')
    private val english = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen twenty".split(' ')
    private fun noun(turns: List<Turn>, item: String?, language: String): String? {
        if (item == null) return null
        val size = item.count { it == ' ' } + 1
        for (turn in turns) {
            if (!turn.mine) continue
            val message = if (language == "el") Greeklish.reading(turn.text) ?: turn.text else turn.text
            val tokens = phrases.findAll(message).map { it.value }
            for (window in tokens.windowed(size)) {
                val name = window.joinToString(" ")
                if (OrderCounts.itemKey(GreekTextNormalizer.normalize(name)) == item) return name
            }
        }
        // If a term has just scrolled out of memory, do not synthesize a replacement.
        return null
    }

    private fun value(n: Int, language: String, form: String): String {
        if (language != "el") return english.getOrNull(n) ?: n.toString()
        return when {
            n == 1 && form == "ποσεσ" -> "μία"
            n == 1 && form == "ποσοι" -> "έναν"
            n == 3 && form in setOf("ποσεσ", "ποσοι") -> "τρεις"
            n == 4 && form in setOf("ποσεσ", "ποσοι") -> "τέσσερις"
            else -> greek.getOrNull(n) ?: n.toString()
        }
    }

    fun draft(order: OrderCount, context: List<Turn>, language: String, asGroup: Boolean?): OrderDraft? {
        order.missing ?: return null
        val expected = value(checkNotNull(order.expected), language, order.question)
        val received = value(checkNotNull(order.received), language, order.question)
        val noun = noun(context, order.item, language)?.let { " $it" }.orEmpty()
        if (order.item != null && noun.isEmpty()) return null
        val plural = asGroup ?: order.asGroup ?: false
        val greek = language == "el"
        val opening = if (greek) {
            val ordered = if (order.ordered) {
                if (plural) "Παραγγείλαμε" else "Παρήγγειλα"
            } else if (plural) "Περιμέναμε" else "Περίμενα"
            val got = if (plural) "παραλάβαμε" else "παρέλαβα"
            when (order.received) {
                0 -> "$ordered $expected$noun, αλλά δεν $got τίποτα."
                order.expected -> "$ordered $expected$noun και $got $received."
                else -> "$ordered $expected$noun, αλλά $got μόνο $received."
            }
        } else {
            val subject = if (plural) "We" else "I"
            val verb = if (order.ordered) "ordered" else "expected"
            when (order.received) {
                0 -> "$subject $verb $expected$noun but nothing arrived."
                order.expected -> "$subject $verb $expected$noun and received $received."
                else -> "$subject $verb $expected$noun but only received $received."
            }
        }
        return OrderDraft(order, opening, plural, greek)
    }

    private val role = Regex(
        """\b(παρηγγειλα|παραγγειλα|παραγγειλαμε|περιμενα|περιμεναμε|ordered|expected|""" +
            """παρελαβα|παραλαβαμε|ελαβα|λαβαμε|ηρθε|ηρθαν|received|got|""" +
            """λειπουν|λειπει|missing) (?:μονο |τα |only |just |the ){0,2}(\p{L}+|\d+)\b"""
    )
    private val after = Regex("""\b(\p{L}+|\d+) (?:που |that )?(?:λειπει|λειπουν|(?:are |is )?missing)\b""")

    // Abstain on an unexpected count or a known count in the wrong role.
    // This is a conservative check of common constructions, not a proof of meaning.
    private val sentences = Regex("""[.;;?!,\n]+""")
    fun agrees(text: String, order: OrderCount): Boolean = sentences.split(text).all {
        consistent(GreekTextNormalizer.normalize(it), order)
    }

    private fun consistent(words: String, order: OrderCount): Boolean {
        val missing = order.missing ?: return true
        val permitted = setOf(order.expected, order.received, missing)
        if (words.split(' ').mapNotNull(OrderCounts::number).any { it !in permitted }) return false
        for (match in role.findAll(words)) {
            val value = OrderCounts.number(match.groupValues[2]) ?: continue
            val correct = when (match.groupValues[1]) {
                "παρηγγειλα", "παραγγειλα", "παραγγειλαμε", "περιμενα", "περιμεναμε", "ordered", "expected" -> order.expected
                "λειπουν", "λειπει", "missing" -> missing
                else -> order.received
            }
            if (value != correct) return false
        }
        return after.findAll(words).none { match ->
            OrderCounts.number(match.groupValues[1])?.let { it != missing } == true
        }
    }
}

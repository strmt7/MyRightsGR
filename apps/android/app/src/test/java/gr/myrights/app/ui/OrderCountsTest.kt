package gr.myrights.app.ui

import org.junit.Assert.*
import org.junit.Test

class OrderCountsTest {
    private fun user(text: String) = Turn(text, mine = true)
    private fun model(text: String) = Turn(text, generatedBy = ModelPack.Gemma)
    private fun read(text: String, vararg prior: Turn): OrderCount {
        val history = prior.toList()
        val language = replyLanguage(history + user(text), "el")
        return requireNotNull(OrderCounts.respond(history, text, language)) { text }
    }

    private fun reply(order: OrderCount) = Turn(order.answer("el"), standalone = true, orderCount = order)

    @Test fun wholeItemDifferencesUseTheTypedOperandsAcrossTheRange() {
        for (total in listOf(1, 2, 4, 5, 6, 9, 12, 31, 99, 100, 301, 9999)) {
            for (arrived in listOf(0, 1, total / 3, total / 2, total - 1, total).distinct()) {
                for (text in listOf(
                    "Παρήγγειλα $total τεμάχια και παρέλαβα $arrived. Πόσα λείπουν;",
                    "I expected $total items but only $arrived arrived. How many are missing?",
                    "Παρέλαβα $arrived πλακάκια. Περίμενα $total. Πόσα πλακάκια λείπουν;",
                    "I ordered $total lamps and received $arrived. How many lamps are missing?"
                )) {
                    val counts = read(text)
                    assertEquals(text, total - arrived, counts.missing)
                    assertTrue(text, counts.answer("en").endsWith("$total − $arrived = " + (total - arrived)))
                }
            }
        }
    }

    @Test fun grammarAndNumberFollowTheQuestion() {
        val examples = mapOf(
            "Παρήγγειλα πέντε λάμπες και μου ήρθαν τέσσερις. Πόσες λείπουν;" to "Λείπει μία.",
            "Περίμενα επτά φακέλους. Μου έφεραν μόνο έξι. Πόσοι φάκελοι λείπουν;" to "Λείπει ένας.",
            "Περιμέναμε δώδεκα τετράδια και παραλάβαμε εννέα. Πόσα λείπουν;" to "Λείπουν τρία.",
            "Παρήγγειλα τρεις καρέκλες. Δεν παρέλαβα τίποτα. Πόσες μου λείπουν;" to "Λείπουν τρεις.",
            "Παρήγγειλα δέκα καρέκλες. Ήρθαν έξι. Πόσες λείπουν;" to "Λείπουν τέσσερις.",
            "Eixa paraggeilei dyo karekles kai irthe mono mia. Poses mou leipoun?" to "Λείπει μία."
        )
        for ((message, expected) in examples)
            assertEquals(message, expected, read(message).answer("el").substringBefore('\n'))
    }

    @Test fun missingQuantitiesPromptOnlyForWhatIsUnknown() {
        val initial = user("Περίμενα επτά φακέλους. Μου έφεραν μόνο μερικούς. Πόσοι λείπουν;")
        val unclear = read(initial.text)
        assertNull(unclear.missing)
        assertEquals("Πόσους παραλάβατε;", unclear.answer("el"))
        assertEquals(2, read("Πέντε", initial, reply(unclear)).missing)
        val first = user("I received three plates. How many are missing?")
        val follow = read(first.text)
        assertNull(follow.missing)
        assertEquals("How many were you expecting?", follow.answer("en"))
        assertEquals(4, read("Seven.", first, reply(follow)).missing)
    }

    @Test fun correctionsCanReplaceOneOrBothQuantitiesAndIgnoreFalseModelClaims() {
        val start = user("Eixa paraggeilei dyo karekles kai irthe mono mia. Grapse ena syntomo minima sto katastima.")
        val changed = user("Lathos. Eixa paraggeilei treis kai irthan dyo. Grapse to se proto eniko.")
        val answer = read("Poses karekles mou leipoun telika?", start, model("Παραγγείλατε είκοσι."), changed, model("Ήρθαν πέντε."))
        assertEquals(3, answer.expected)
        assertEquals(2, answer.received)
        assertEquals(1, answer.missing)
        val later = read("Διόρθωση. Παρέλαβα μία.", reply(answer))
        assertEquals(2, later.missing)
        val asked = user("I ordered 12 pens and received 9. How many are missing?")
        val another = read("Actually, I received ten.", asked, reply(read(asked.text)))
        assertEquals(2, another.missing)
        assertEquals(3, read("I received 8 cups. I ordered 11 cups. How many are missing?", reply(another)).missing)
    }

    @Test fun orderFactsKeepSpeakerAndQuantityRolesSeparate() {
        val first = user("Παρήγγειλα έξι φλιτζάνια και παρέλαβα τέσσερα. Πόσα λείπουν;")
        val one = read(first.text)
        val change = user("Λάθος. Παρέλαβα πέντε.")
        val two = read(change.text, first, reply(one))
        val draft = user("Γράψε ένα σύντομο μήνυμα, να μου στείλουν ό,τι λείπει.")
        val turns = listOf(first, reply(one), change, reply(two), draft)
        val input = dialogue(turns, "el", null)
        assertEquals(two, input.order?.count)
        assertEquals(listOf(first.text, change.text, draft.text), input.userTurns)
        assertEquals("Παρήγγειλα έξι φλιτζάνια, αλλά παρέλαβα μόνο πέντε.", input.order?.opening)
        assertFalse("τέσσερα" in input.message)
        val correct = "Παραγγείλα έξι φλιτζάνια και παρέλαβα πέντε. Μπορείτε να μου στείλετε το ένα που λείπει;"
        assertEquals(correct.replace("Παραγγείλα", "Παρήγγειλα"), conversationText(correct, input.copy(order = null)))
        val closing = "Μπορείτε να μου στείλετε και το τελευταίο;"
        assertEquals(input.order?.opening + " " + closing, conversationText(closing, input))
        for (error in listOf(
            "Παραγγείλα έξι και παρέλαβα τέσσερα. Θα μου στείλετε τα δύο που λείπουν;",
            "Παρήγγειλα πέντε και παρέλαβα έξι.", "Παρέλαβα ένα.", "Λείπουν πέντε.",
            "I ordered five and received six.", "I received four.", "Five are missing."
        )) assertNull(error, conversationText(error, input))
        assertTrue(OrderFacts.agrees("Παρέλαβα πέντε. Λείπει ένα.", two))
        assertTrue(OrderFacts.agrees("I expected six and got five. One is missing.", two))
        val reply = Turn(requireNotNull(input.order).opening + " " + closing, isDraft = true,
            generatedBy = ModelPack.Gemma, draftOrder = input.order)
        val later = read("Πόσα λείπουν;", *(turns + reply.copy(text = "Παρέλαβα οκτώ.")).toTypedArray())
        assertEquals(6, later.expected)
        assertEquals(5, later.received)
        val editing = dialogue(turns + reply + user("Σε πρώτο πληθυντικό."), "el", null)
        assertEquals("Παραγγείλαμε έξι φλιτζάνια, αλλά παραλάβαμε μόνο πέντε.", editing.order?.opening)
        assertEquals(listOf(Exchange(draft.text, closing)), editing.previous)
        val other = dialogue(turns + reply + user("Τι είπα;"), "el", null)
        assertFalse(other.previous.any { "τέσσερα" in it.user })
        val another = dialogue(turns.dropLast(1) + user("Παρήγγειλα επτά βιβλία. Γράψε μήνυμα."), "el", null)
        assertNull(another.order)
        assertFalse("φλιτζάνια" in another.message)
        assertTrue("φλιτζάνια" in input.message)
        assertFalse("φλιτζάνια" in input.system)
    }

    @Test fun conversationalLeadInsAskForTheResultWithoutBecomingACorrection() {
        val fact = reply(OrderCount(9, 6, "τετραδια", "ποσα"))
        for (text in listOf(
            "Τελικά πόσα λείπουν;", "Άρα, πόσα λείπουν;", "Οπότε τελικά πόσα λείπουν;",
            "Telika posa leipoun?", "So, how many are actually missing?", "How many are missing in total?"
        )) assertEquals(text, 3, read(text, fact).missing)
        assertEquals(1, read("Τελικά παρέλαβα οκτώ. Πόσα λείπουν;", fact).missing)
        assertNull(read("Διόρθωση. Πόσα λείπουν;", fact).missing)
        assertNull(read("Άλλη παραγγελία. Πόσα λείπουν;", fact).missing)
    }

    @Test fun previousOrderCannotChangeTheSpeakerVerbOrItemOfANewOne() {
        val unrelated = user("We ordered ten plates and received five. How many are missing?")
        val first = reply(read(unrelated.text))
        val current = user("I expected seven cups, but only four arrived. How many are missing?")
        val second = reply(read(current.text, unrelated, first))
        val request = user("Write a message asking why.")
        val input = dialogue(listOf(unrelated, first, current, second, request), "en", null)
        assertEquals("I expected seven cups but only received four.", input.order?.opening)
        assertEquals(listOf(current.text, request.text), input.userTurns)
        assertNull(read("We ordered five plates but I received two. How many are missing?").missing)
    }

    @Test fun closingMustRespectTheRequestedActionWithoutRepeatingFacts() {
        val lead = "I ordered ten plates but only received six."
        val draft = OrderDraft(OrderCount(10, 6), lead, false, false)
        val request = "Please ask them to ship the rest."
        val valid = "Please send the remaining items."
        assertEquals(valid, draft.closing(valid, request))
        assertEquals(valid, draft.closing("$lead $valid", request))
        assertEquals(valid, draft.closing("Some items are missing. $valid", request))
        assertNull(draft.closing("Could you explain and refund me?", "Ask them to explain without asking for a refund."))
        assertNull(draft.closing("Please cancel it.", "Please ask for a refund."))
        for (invalid in listOf("$lead $lead $valid", "Could you please issue a refund?",
            "What should I do?", "I ordered six. Please send more.", "I sent it.")) {
            assertNull(invalid, draft.closing(invalid, request))
        }
        assertNull(draft.closing("Please send the rest.", "Ask what happened."))
        assertNull(draft.closing("Please send the remaining six plates.", request))
        assertNull(draft.closing(valid, "Please do not ask them to ship the rest."))
        assertNull(draft.copy(count = OrderCount(4, 4)).closing(valid, request))
        assertNull(draft.copy(plural = true).closing("Will you send me the rest?", request))
    }

    @Test fun nonEnglishVerbsOrderAndNumeralsRemainLocal() {
        for ((language, prompt) in listOf(
            "sq" to "Porosita gjashtë gota dhe mora dy. Sa gota mungojnë?",
            "ro" to "Am comandat șase pahare, dar am primit doar două. Câte lipsesc?",
            "bg" to "Поръчах шест чаши, но получих две. Колко чаши липсват?",
            "sr" to "Наручила сам шест чаша, а добила сам две. Колико недостаје?",
            "tr" to "Altı tabak sipariş ettim, iki tabak geldi. Kaç tabak eksik?"
        )) {
            val value = OrderCounts.respond(emptyList(), prompt, language)
            assertEquals(prompt, 4, value?.missing)
        }
        for ((language, correction) in listOf(
            "sq" to "Në fakt, mora pesë.", "ro" to "De fapt, am primit cinci.",
            "bg" to "Всъщност получих пет.", "sr" to "Исправка, добила сам пет.",
            "tr" to "Aslında beş geldi."
        )) {
            val prior = listOf(reply(OrderCount(6, 2, null, "how many")))
            assertEquals(correction, 1, OrderCounts.respond(prior, correction, language)?.missing)
        }
    }

    @Test fun keepMathOutOfUnrelatedQuestionsAndRejectScaleAndConditionWords() {
        for (text in listOf("How many people are missing?", "How many are missing?", "Πόσοι λείπουν;",
            "How many names are missing?", "Πόσα κεφάλαια λείπουν;"))
            assertNull(text, OrderCounts.respond(emptyList(), text, "en"))
        for (text in listOf(
            "Παρήγγειλα εκατό βάζα και παρέλαβα ένα σπασμένο. Πόσα λείπουν;",
            "I ordered 12 pens and got one damaged. How many are missing?",
            "I ordered one hundred and received one. How many are missing?",
            "I ordered 9 to 11 and received 4. How many are missing?",
            "I ordered 12 and received half. How many are missing?"
        )) assertNull(text, OrderCounts.respond(emptyList(), text, "en")?.missing)
    }

    @Test fun neverCombineDifferentOrdersOrGuessWhenSomeoneIsUnsure() {
        for (text in listOf(
            "I ordered 12 red cups and 10 blue cups. Only eight arrived. How many are missing?",
            "I ordered 4 plates and received 3 glasses. How many are missing?",
            "Παρήγγειλα οκτώ μπουκάλια και έλαβα επτά. Πόσα ποτήρια λείπουν;",
            "Παρήγγειλα πέντε. Ήρθαν δύο. Ήρθε άλλο ένα. Πόσα λείπουν;",
            "Περίμενα εννέα, αλλά μάλλον παρέλαβα έξι. Πόσα λείπουν;",
            "Περίμενα δέκα. Παρέλαβα μέρος της παραγγελίας μου. Πόσα λείπουν;",
            "I ordered 6 mugs and got one or two. How many are missing?",
            "I ordered 20 pens and received 2 more. How many are missing?",
            "I ordered 14.5 and received 10. How many are missing?",
            "If I ordered 12 and received 10, how many are missing?",
            "I ordered 16 and received -2. How many are missing?",
            "I ordered 18 and received 30. How many are missing?",
            "I ordered 27 and received 3/4. How many are missing?",
            "I ordered 2000000 and received 1. How many are missing?",
            "I never ordered 12 but received 9. How many are missing?",
            "I ordered 8. I never received 3. How many are missing?"
        )) assertNull(text, read(text).missing)
    }

    @Test fun cancelledEntriesAndGuideRepliesCannotSupplyQuantities() {
        val amounts = "I ordered ten cups and received five."
        val prompt = "How many cups are missing?"
        fun read(prompt: String, vararg prior: Turn) = OrderCounts.respond(prior.toList(), prompt, "en")
        assertNull(read(prompt, user(amounts), Turn("Stopped"))?.missing)
        assertNull(read(prompt, user("I ordered some cups."), model(amounts))?.missing)
        assertNull(read(prompt, user("Other."), Turn(amounts, procedureId = "guide"))?.missing)
        assertNull(read(prompt, user(amounts), model("Yes"), user("I am asking about another order."), model("OK"))?.missing)
        assertNull(read(prompt, user(amounts), model("Yes"), user("Correction."), model("OK"))?.missing)
        val chat = ConversationState()
        chat.submit(amounts)
        chat.add("OK", generatedBy = ModelPack.Gemma)
        chat.clear()
        assertNull(OrderCounts.respond(chat.turns, prompt, "en")?.missing)
    }

    @Test fun doesNotOverrideDraftingTimingOrOrdinaryConversation() {
        for (text in listOf("How many days are missing?", "How many euros are missing?",
            "Γράψε μου ένα μήνυμα. Πόσα λείπουν;", "Τι θα χρειαστώ;", "How many did I order?",
            "How many plates were cracked?", "Παρέλαβα το δέμα.", "Πόσες μέρες λείπουν;"))
            assertNull(text, OrderCounts.respond(emptyList(), text, "en"))
        assertNull(OrderCounts.respond(emptyList(), "How many are missing?", "sq"))
    }
}

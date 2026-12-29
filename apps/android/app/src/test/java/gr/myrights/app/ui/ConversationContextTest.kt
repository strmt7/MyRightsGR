package gr.myrights.app.ui

import org.junit.Assert.*
import org.junit.Test

class ConversationContextTest {
    private val pack = ModelPack.GemmaLarge
    private fun user(text: String) = Turn(text, mine = true)
    private fun generated(text: String, draft: Boolean = false) =
        Turn(text, generatedBy = pack, isDraft = draft)

    @Test fun explicitNewStoriesSeparateContextAndCanBeUndoneBeforeAnswering() {
        val chat = ConversationState()
        val previous = chat.intake
        previous.choose(sectors.first { it.key == "courier" })
        previous.answer("prior_company_contact", "true")
        val facts = previous.facts()
        chat.submit("Το δέμα δεν έχει φτάσει.")
        chat.add("Τι θα θέλατε να γίνει;", generatedBy = pack)
        val newStory = "Νέα υπόθεση. Δεν λειτουργεί η θέρμανση."
        chat.submit(newStory)
        val pending = chat.turns.last()
        assertTrue(chat.intake.facts().isEmpty())
        assertEquals(3, chat.turns.size)
        val input = dialogue(chat.turns, "el", null)
        assertTrue(input.previous.isEmpty())
        assertEquals(listOf(newStory), input.userTurns)
        assertFalse("δέμα" in input.system || "δέμα" in input.message)
        assertTrue(chat.rewind(pending))
        assertSame(previous, chat.intake)
        assertEquals(facts, chat.intake.facts())
        assertEquals(2, chat.turns.size)
    }

    @Test fun onlyAnExplicitNewCaseFromTheUserCanResetTheContext() {
        listOf("Άλλο θέμα τώρα.", "alli ipothesi", "A different issue.", "Temë tjetër",
            "Altă problemă", "Нова тема", "Други проблем", "Başka bir konu").forEach {
            assertTrue(it, startsNewCase(it))
        }
        listOf("This is not a new problem.", "Μου είπαν «άλλη υπόθεση»", "«Άλλο θέμα» είπε.",
            "One more question", "A new document", "Ο λογαριασμός ήρθε").forEach {
            assertFalse(it, startsNewCase(it))
        }
        val transcript = listOf(user("The tickets were damaged."), generated("Different topic."), user("Which items?"))
        assertEquals(transcript, activeCaseTurns(transcript))
    }

    @Test fun draftsUseReportsAndCorrectionsWithoutReplayingQuestionsOrModelSpeculation() {
        val history = listOf(
            user("I booked a morning visit. Did I agree to a fee?"),
            generated("An invented extra detail."),
            user("My mistake. It was an afternoon visit. When was it?"),
            generated("A misleading guess."),
            user("Please write a note asking for confirmation.")
        )
        val input = dialogue(history, "en", null)
        assertTrue(input.isDraft)
        assertTrue(input.previous.isEmpty())
        assertTrue(input.message.contains("morning visit"))
        assertTrue(input.message.contains("afternoon visit"))
        assertFalse(input.message.contains("My mistake"))
        assertFalse(input.message.contains("fee"))
        assertFalse(input.message.contains("misleading") || input.message.contains("invented"))
        assertEquals(history.filter { it.mine }.map { it.text }, input.userTurns)
        assertEquals(history.last().text, input.account)
        assertTrue(input.message.endsWith(input.account))
        assertFalse(input.system.contains("visit"))
    }

    @Test fun editingTheToneDoesNotTurnADraftIntoAnOrdinaryReply() {
        for ((language, message) in listOf("en" to "Simpler, please.", "el" to "Πιο απλά και χωρίς εισαγωγή.")) {
            val edit = user(message)
            val history = listOf(user("Γράψε μήνυμα."), generated("Θα ήθελα μια απάντηση.", true), edit)
            assertTrue(dialogue(history, language, null).isDraft)
            assertFalse(dialogue(listOf(edit), language, null).isDraft)
        }
    }

    @Test fun pastDocumentQuestionsStayInConversationButRequirementsStillNeedEvidence() {
        for (text in listOf(
            "Δεν μου είπαν αν παρέλαβαν τα χαρτιά μου. Τα παρέλαβαν;",
            "Pira tilefono sto grafeio. Den mou eipan an parelavan ta xartia mou. Ta parelavan?",
            "Τι έγγραφα έστειλα;", "Which documents did I send?",
            "They asked about the paperwork. Did they receive it?",
            "I kept the documents. Did I say I sent them?"
        )) {
            assertEquals(text, Request.Evidence, requestFor(text))
            assertFalse(text, needsGuide(text, requestFor(text)))
        }
        for (text in listOf(
            "Τι χαρτιά πρέπει να στείλω;", "Τι έγγραφα χρειάζομαι; Τα παρέλαβαν;",
            "Απαιτούνται έγγραφα. Ποια έστειλα;", "Τι χαρτιά χρειάζομαι κι ας τα έστειλα;",
            "Which documents should I send?", "Are the documents valid?", "Which documents are required. Did I send them?",
            "What documents did I need?", "I need legal help about the documents. Did I send them?"
        )) assertTrue(text, needsGuide(text, requestFor(text)))
    }

    @Test fun correctionsCanRestateTheQuestionSubjectOrReferBackToAnotherDetail() {
        val past = listOf(user("Το γραφείο έφτασε χθες. Το τραπέζι δεν ήρθε."), generated("Λείπει το τραπέζι."))
        val restated = user("Λάθος μου. Το τραπέζι ήρθε σπασμένο. Τι έπαθε το τραπέζι;")
        val input = dialogue(past + restated, "el", null)
        assertTrue(input.previous.isEmpty())
        assertEquals(listOf(restated.text), input.userTurns)
        val before = user("Λάθος. Το τραπέζι έφτασε. Τι είχα πει αρχικά για το τραπέζι;")
        assertTrue(dialogue(past + before, "el", null).previous.isNotEmpty())
        val history = listOf(user("The letter never arrived."), generated("What would you like to do?"))
        val earlier = user("Correction. The letter was delivered. What did I say about the letter before?")
        assertTrue(dialogue(history + earlier, "en", null).previous.isNotEmpty())
        val changed = user("Λάθος μου. Ήρθε και το γραφείο. Τι έλειπε από την παραγγελία;")
        assertTrue(dialogue(past + changed, "el", null).previous.isNotEmpty())
    }
}

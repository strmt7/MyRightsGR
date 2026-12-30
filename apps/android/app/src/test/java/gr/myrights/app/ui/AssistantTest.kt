package gr.myrights.app.ui

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class AssistantTest {
    private val pack = ModelPack.Gemma
    private fun answer(text: String) = Turn(text, generatedBy = pack)
    private fun ask(text: String) = Turn(text, mine = true)

    @Test fun summariesQuestionsAndLettersHaveDifferentReaders() {
        val history = listOf(ask("Έφτασα στο ξενοδοχείο. Ποιος έχει το κλειδί;"), answer("Η ρεσεψιόν έχει κλειδί."))
        val query = dialogue(history + ask("Περιμένω ακόμη. Κάνε μια σύντομη περίληψη."), "el", null)
        assertFalse(query.isDraft)
        assertTrue(query.previous.isEmpty())
        assertEquals("Έφτασα στο ξενοδοχείο.\nΠεριμένω ακόμη.", query.message)
        assertFalse("ρεσεψιόν" in query.message)
        assertFalse(dialogue(history + ask("Γράψε μου μια περίληψη."), "el", null).isDraft)
        assertFalse(dialogue(history + ask("Κάνε μου μια ερώτηση."), "el", null).isDraft)
        assertEquals(Recap.Story, recapRequest(Greeklish.reading("Kane mou mia mikri perilipsi.")!!))
        assertEquals(Recap.Pending, recapRequest("Τι απομένει να γίνει;"))
        assertEquals(Recap.Pending, recapRequest("What’s still pending?"))
        assertTrue(dialogue(history + ask("Γράψε στο ξενοδοχείο τι εκκρεμεί."), "el", null).isDraft)
        assertTrue(dialogue(history + ask("Ρώτα αν μπορώ να περάσω."), "el", null).isDraft)
        assertFalse(dialogue(history + ask("Ρώτησε ο υπάλληλος αν έφτασα;"), "el", null).isDraft)
        assertEquals("Ο τεχνικός ήρθε", reportedEvents("Ο τεχνικός ήρθε, κάνε μια περίληψη."))
        assertNull(recapRequest("Ο υπάλληλος είπε «κάνε μου μια περίληψη»."))
        assertNull(recapRequest("They sent a summary in one sentence."))
        assertFalse(dialogue(history + ask("Του έστειλες κάτι;"), "el", null).isDraft)
        assertEquals(ContactBoundary.Status, contactBoundary("Του έστειλες κάτι;", emptyList()))
    }

    @Test fun aRecapDoesNotTreatARequestToWriteAsAnEvent() {
        val history = listOf(ask("Έφτασε το δέμα."), answer("Το παραλάβατε."),
            ask("Γράψε στο κατάστημα."), answer("Τι μου στείλατε;").copy(isDraft = true))
        val summary = dialogue(history + ask("Περίληψη"), "el", null)
        assertEquals("Έφτασε το δέμα.", summary.message)
        assertFalse(asksForDraft("Απάντησε «γράψε μου ξανά». Ποιος το είπε;", "el"))
        assertTrue(asksForDraft("Γράψε «Θα ήθελα περισσότερες πληροφορίες».", "el"))
        assertFalse(asksForDraft("She replied “write it again”.", "en"))
        assertTrue(summary.fitsContext())
        assertFalse(summary.copy(message = "€".repeat(1500)).fitsContext())
        assertFalse(summary.copy(previous = List(7) { Exchange("a", "b") }).fitsContext())
    }

    @Test fun cancellingOneReportDoesNotWithdrawEveryPreviousFact() {
        val first = "Μου ήρθε χρέωση."
        val history = listOf(first, "Το ποσό ήταν λάθος.", "Άκυρο, η ημερομηνία ήταν λάθος.")
        assertEquals(listOf(first, "η ημερομηνία ήταν λάθος."), currentReports(history))
        assertEquals(listOf(first, "Άκυρο εισιτήριο εμφανίζεται στην οθόνη."),
            currentReports(listOf(first, "Άκυρο εισιτήριο εμφανίζεται στην οθόνη.")))
        assertEquals(listOf(first), currentReports(listOf(first, "Another charge.", "Scratch that!")))
        val chat = history.flatMap { listOf(ask(it), answer("Λάθος ποσό.")) }
        val draft = dialogue(chat + ask("Γράψε μήνυμα για διόρθωση."), "el", null)
        assertTrue(draft.isDraft)
        assertTrue(draft.previous.isEmpty())
        assertFalse("ποσό" in draft.message)
        assertTrue("ημερομηνία" in draft.message)
    }

    @Test fun translationUsesAnActualDraftAndSpeakerContext() {
        val text = "Could you keep our booking?"
        val changes = listOf(
            ask("We booked a table. What did I tell you?"), answer("Not an event."),
            ask("Write them a note."), answer(text).copy(isDraft = true)
        )
        val el = dialogue(changes + ask("Πώς θα το έλεγες στα ελληνικά;"), "en", null)
        assertTrue(el.isDraft)
        assertTrue(el.previous.isEmpty())
        assertTrue(el.message.endsWith(text))
        assertTrue("We booked a table." in el.message)
        assertFalse("Not an event." in el.message)
        assertFalse("What did I tell you" in el.message)
        assertFalse(dialogue(changes + ask("What is a booking in Greek?"), "en", null).isDraft)
        assertFalse(dialogue(changes + answer("Other text") + ask("Στα ελληνικά, παρακαλώ."), "en", null).isDraft)
        val context = listOf(ask("x".repeat(900)), answer("new."), ask("y".repeat(900)), answer("fine."))
        val large = dialogue(context + changes.drop(2) + ask("in Greek"), "en", null)
        assertTrue(large.message.toByteArray().size + large.system.toByteArray().size <= 3900)
        assertNull(conversationText("I sent the note.", el))
        val revised = listOf(ask("I left my coat at the airport."), answer("A coat."),
            ask("Scratch that, I left my bag at the station."), answer("At the station."),
            ask("Write a message for me."), answer("Has anyone seen my bag?").copy(isDraft = true))
        val translation = dialogue(revised + ask("In Greek."), "en", null)
        assertFalse("airport" in translation.message)
        assertTrue("station" in translation.message)
    }

    @Test fun aShortEnglishRequestKeepsTheSenderAndUsesWholeWords() {
        fun system(text: String) = dialogue(listOf(ask(text)), "en", null).system
        assertTrue("Use we or our" in system("Write a message asking if we can reschedule."))
        assertTrue("Use I or my" in system("Write a note asking whether my parcel has arrived."))
        val neutral = system("Draft a message asking if the museum is open.")
        assertFalse("Use we or our" in neutral || "Use I or my" in neutral)
    }

    @Test fun rememberedConversationPreservesRolesButNeverTreatsGuidanceAsUserFacts() {
        val history = listOf(ask("I ordered a lamp"), answer("What happened?"),
            ask("It was a chair, sorry."), answer("What is wrong with the chair?"),
            ask("interrupted"), Turn("Guide text", procedureId = "guide"), ask("Its leg is broken."))
        val input = dialogue(history, "en", "This is a guide excerpt.")
        assertEquals(listOf(Exchange("I ordered a lamp", "What happened?"),
            Exchange("It was a chair, sorry.", "What is wrong with the chair?")), input.previous)
        assertTrue("This is a guide excerpt." in input.system)
        assertEquals("Its leg is broken.", input.message)
        assertFalse("Guide text" in input.system)
    }

    @Test fun userAccountSurvivesAVisitToTheGuideWithoutBorrowingItsWords() {
        val chat = ConversationState()
        val account = "Παρέλαβα το βάζο σπασμένο. Τι δικαιώματα έχω;"
        chat.submit(account, guideContext = true)
        chat.add("άσχετο κείμενο", id = "guide")
        chat.add("επιλογή", mine = true)
        chat.submit("OK")
        val first = dialogue(chat.turns, "en", null)
        assertTrue(first.system.startsWith("Απάντησε"))
        assertTrue(first.previous.isEmpty())
        assertTrue(account in first.message && first.message.endsWith("OK"))
        assertFalse(account in first.system || "άσχετο" in first.message || "επιλογή" in first.message)
        chat.add("απάντηση", generatedBy = pack)
        chat.submit("Λάθος, ήταν ποτήρι.")
        val next = dialogue(chat.turns, "el", null)
        assertEquals(first.message, next.previous.single().user)
        assertEquals("Λάθος, ήταν ποτήρι.", next.message)
        chat.clear()
        chat.submit("επείγον")
        chat.submit("α".repeat(2000), guideContext = true)
        chat.submit("Μπορείς να βοηθήσεις;")
        assertEquals("Μπορείς να βοηθήσεις;", dialogue(chat.turns, "el", null).message)
    }

    @Test fun historyDropsOldestCompletePairsAndClearInvalidatesPendingOutput() {
        val chat = ConversationState()
        repeat(30) {
            chat.add("event $it", true)
            chat.add("response $it", generatedBy = pack)
        }
        chat.add("summarize", true)
        val before = chat.generation
        val summary = dialogue(chat.turns, "en", null)
        assertTrue(summary.previous.isEmpty())
        assertEquals((24..29).joinToString("\n") { "event $it" }, summary.message)
        assertFalse(summary.isDraft)
        val history = dialogue(chat.turns.dropLast(1) + ask("What was your last reply?"), "en", null).previous
        assertEquals(6, history.size)
        assertEquals(Exchange("event 29", "response 29"), history.last())
        chat.clear()
        assertNotEquals(before, chat.generation)
        chat.add("what was it?", true)
        assertTrue(dialogue(chat.turns, "en", null).previous.isEmpty())
        val long = "α".repeat(1000)
        val input = dialogue(listOf(ask(long), answer(long), ask(long)), "el", null)
        assertEquals(long, input.message)
        assertTrue(input.previous.isEmpty())
    }

    @Test fun replacementAndInterruptNeverReplaySupersededDetails() {
        val chat = ConversationState()
        chat.submit("first")
        chat.add("first answer", generatedBy = pack)
        chat.topicText = "previous topic"
        chat.proposals = sectors.take(2)
        chat.submit("wrong")
        chat.topicText = "incorrect"
        chat.proposals = emptyList()
        chat.add("incorrect answer", generatedBy = pack)
        val old = checkNotNull(chat.editable)
        assertFalse(chat.rewind(old.copy()))
        assertTrue(chat.rewind(old))
        assertEquals("previous topic", chat.topicText)
        assertEquals(sectors.take(2), chat.proposals)
        chat.submit("correct")
        assertFalse(chat.rewind(old))
        val input = dialogue(chat.turns, "en", null)
        assertEquals("correct", input.message)
        assertEquals(listOf(Exchange("first", "first answer")), input.previous)
        val before = chat.generation
        chat.interrupt()
        assertNotEquals(before, chat.generation)
        assertEquals("correct", chat.draft)
        assertEquals(2, chat.turns.size)
        chat.clear()
        assertNull(chat.editable)
        assertEquals("", chat.draft)
        assertTrue(chat.composer.text.isEmpty())
    }

    @Test fun editingIsLimitedToTypedMessagesAndCannotEraseASeparateDraftOrConfirmedAnswer() {
        val chat = ConversationState()
        chat.submit("hello")
        val typed = checkNotNull(chat.editable)
        chat.draft = "something else"
        assertNull(chat.editable)
        assertFalse(chat.rewind(typed))
        chat.draft = ""
        chat.add("yes", mine = true)
        assertNull(chat.editable)
        assertFalse(chat.rewind(typed))
        chat.submit("urgent")
        chat.urgent = true
        assertNull(chat.editable)
        chat.clear()
        assertFalse(chat.rewind(typed))
    }

    @Test fun shortFollowUpsUseConversationLanguageAndRespectExplicitSwitches() {
        fun system(text: String, locale: String = "el") =
            dialogue(listOf(ask("I bought a chair."), answer("What happened?"), ask(text)), locale, null).system
        assertTrue(system("Blue.").contains("Respond in English"))
        assertTrue(system("Πες το στα αγγλικά.").contains("Respond in English"))
        assertTrue(system("In Greek please.", "en").startsWith("Απάντησε"))
        assertTrue(system("Pio syntoma", "en").startsWith("Απάντησε"))
        assertTrue(system("Pio syntoma", "ro").contains("Respond in Romanian"))
        assertEquals("πιο σύντομα", Greeklish.reading("pio syntoma"))
    }

    @Test fun memoryPromptNeedsAnActualExchangeThatFitsAndLeavesTheTranscriptAlone() {
        val q = ask("Τι έλειπε από τη συσκευασία;")
        val first = ask("Η συσκευασία δεν είχε οδηγίες.")
        val reply = answer("Μπορείτε να ζητήσετε τις οδηγίες από το κατάστημα.")
        fun request(vararg turns: Turn) = dialogue(turns.toList() + q, "el", null)
        assertEquals(q.text, request().message)
        assertEquals(q.text, request(first, Turn("Λεπτομέρειες", procedureId = "guide")).message)
        assertEquals(q.text, request(ask("α".repeat(2200)), reply).message)
        val input = request(first, reply)
        assertTrue(input.message.endsWith(q.text) && input.message != q.text)
        assertEquals("Τι έλειπε από τη συσκευασία;", q.text)
        assertEquals(listOf(Exchange(first.text, reply.text)), input.previous)
        val edit = ask("Γράψε το πιο σύντομα.")
        assertEquals(edit.text, dialogue(listOf(first, reply, edit), "el", null).message)
    }

    @Test fun phoneticReadingIsOptionalAndDoesNotRewriteTheUserBubble() {
        val message = "Den mou esteilan to email. Ti na kano?"
        val turn = ask(message)
        val read = dialogue(listOf(turn), "el", null).message
        assertTrue(read, "μου" in read && "email" in read && "τι να" in read)
        assertEquals(message, turn.text)
        assertNull(Greeklish.reading("I want to change my order."))
        assertNull(Greeklish.reading("Can I use a courier in Athens?"))
        assertEquals(message, dialogue(listOf(turn), "ro", null).message)
        assertEquals("Ευχαριστώ", dialogue(listOf(ask("Ευχαριστώ")), "el", null).message)
    }

    @Test fun legalRequestsStayWithSourcesButWritingAndFollowUpsStillWork() {
        for (text in listOf("Δικαιούμαι επιστροφή;", "Πόσες ημέρες έχω;", "ti prothesmia exo",
            "Ποια είναι τα δικαιώματά μου;", "Πόσο περιθώριο έχω;", "Μπορώ να κάνω ένσταση;",
            "Can I appeal?", "Which article applies?", "Başvuru süresi nedir?", "is this legal?", "μέχρι πότε λήγει;", "Which law?", "Which authority?", "do I qualify for compensation?")) {
            assertTrue(text, needsGuide(text, requestFor(text)))
        }
        for (text in listOf("What colour was it?", "Help me write a message", "When did I say I called?",
            "Πήγα στο κατάστημα αλλά ήταν κλειστό.", "Are you sure?", "Μπορείς να το πεις πιο απλά;")) assertFalse(text, needsGuide(text, requestFor(text)))
    }

    @Test fun proceduralFollowUpsUseSourcesAndNarrativesStillReachTheAssistant() {
        for (text in listOf("Και μετά;", "Τι κάνω τώρα;", "Πώς να προχωρήσω;", "Πού απευθύνομαι;",
            "ti na kanw?", "Ti prepei na kano tora?", "kai twra?", "How do I file this?", "What’s next?",
            "What should I do about that?", "Çfarë të bëj?", "Cum procedez?", "Какво да направя?",
            "Шта да радим?", "Şimdi ne yapmalıyım?")) {
            assertEquals(text, Request.Next, requestFor(text))
            assertTrue(text, needsGuide(text, requestFor(text)))
        }
        for (text in listOf("Μου έγραψαν μετά το μεσημέρι.", "Meta mou eipan oti tha me paroun.",
            "They called the next day.", "I tried again and then gave up.", "Sonra geri döndüm.")) {
            assertEquals(text, Request.Topic, requestFor(text))
            assertFalse(text, needsGuide(text, requestFor(text)))
        }
    }

    @Test fun distinguishFilingWindowsFromDescriptionsAndConversationHistory() {
        for (text in listOf("Πόσο χρόνο έχω για να απαντήσω;", "Προλαβαίνω να κάνω αίτηση;",
            "Δεν ξέρω πότε μπορώ να κάνω αίτηση.", "Δεν παρέλαβα το δέμα. Πότε μπορώ να υποβάλω αίτηση;",
            "Ποτέ δεν έλαβα απάντηση. Μέχρι πότε μπορώ να περιμένω;",
            "poses meres exo?", "When can I file?", "How long do I have to file?",
            "Sa kohë kam?", "Câte zile am la dispoziție?", "Колко дни имам?",
            "До када могу да се пријавим?", "Kaç günüm var?", "Ne kadar sürem var?")) {
            assertEquals(text, Request.Deadline, requestFor(text))
            assertTrue(text, needsGuide(text, requestFor(text)))
        }
        for (text in listOf("Πριν τρεις ημέρες τηλεφώνησα στη μεταφορική.", "Η μεταφορική με κάλεσε.",
            "Δεν το παρέλαβα ποτέ.", "Ποτέ δεν με κάλεσαν.", "To dema mou den eftase pote me courier",
            "Δεν έλαβα ποτε απάντηση", "I emailed them two days ago.", "Are you sure?", "When did I say I called?",
            "Πότε σου είπα ότι τηλεφώνησα;", "I was waiting when I got a text.")) {
            assertEquals(text, Request.Topic, requestFor(text))
            assertFalse(text, needsGuide(text, requestFor(text)))
        }
        assertEquals(Request.Next, requestFor("Και μετά;"))
    }

    @Test fun politeAddressAndTheNumberOfSendersAreIndependent() {
        val single = ask("Grapse to se proto eniko.")
        val prior = listOf(ask("Παραγγείλαμε ένα φωτιστικό. Γράψε μήνυμα."), answer("Θα θέλαμε μια ενημέρωση."))
        assertTrue("πρώτο πληθυντικό" in dialogue(prior.take(1), "el", null).system)
        assertTrue("πρώτο ενικό" in dialogue(prior + single, "el", null).system)
        assertTrue("πρώτο πληθυντικό" in dialogue(prior + ask("Σε πρώτο πληθυντικό."), "el", null).system)
        assertTrue("πρώτο ενικό" in dialogue(listOf(ask("Γράψε μήνυμα. Μίλα τους στον πληθυντικό.")), "el", null).system)
        assertEquals("Grapse to se proto eniko.", single.text)
        val paid = listOf(ask("Πλήρωσα."), answer("Πλήρωσα και έστειλα μήνυμα."))
        val edit = dialogue(paid + ask("Σε πρώτο πληθυντικό."), "el", null)
        assertTrue("πληρώσαμε" in edit.message)
        assertFalse("στείλαμε" in edit.message)
        assertEquals("Πλήρωσα και έστειλα μήνυμα.", edit.previous.single().reply)
        val interrupted = dialogue(paid + ask("Άκυρο") + ask("Σε πρώτο πληθυντικό."), "el", null)
        assertFalse("πληρώσαμε" in interrupted.message)
    }

    @Test fun aQuestionAndADraftDoNotShareTheSameSpeaker() {
        val question = dialogue(listOf(ask("Μου τηλεφώνησαν. Πώς με ειδοποίησαν;")), "el", null)
        val draft = dialogue(listOf(ask("Τι να γράψω στο κατάστημα;")), "el", null)
        assertFalse("πρώτο ενικό" in question.system)
        val recall = dialogue(listOf(ask("Πού κατέθεσα την αίτηση;")), "el", null)
        assertTrue("καταθέσατε" in recall.message)
        assertEquals("Πού κατέθεσα την αίτηση;", recall.account)
        assertNull(conversationText("Που κατέθεσα την αίτηση?", recall))
        assertNull(conversationText(recall.message, recall))
        assertFalse("καταθέσατε" in draft.system)
        assertTrue("πρώτο ενικό" in draft.system)
        assertFalse("πρώτο ενικό" in dialogue(listOf(ask("Τι ζήτησε η εταιρεία;")), "el", null).system)
        assertTrue("πρώτο ενικό" in dialogue(listOf(ask("Λάθος. Ζήτησε επισκευή.")), "el", null).system)
        assertNull(conversationText("«Πώς με ειδοποίησαν;»", question))
        assertNull(conversationText("Μου τηλεφώνησαν! Πώς με ειδοποίησαν?", question))
        assertEquals("Σας τηλεφώνησαν.", conversationText("Σας τηλεφώνησαν.", question))
        assertEquals("Μπορείτε να με βοηθήσετε;", conversationText("“Μπορείτε να με βοηθήσετε;”", draft))
        assertNull(conversationText("«»", draft))
        assertEquals("Γεια σας, έχω μια ερώτηση.", conversationText("Καλημέρα / Καλησπέρα σας, έχω μια ερώτηση.", draft))
        assertEquals("Καλησπέρα σας.", conversationText("Καλησπέρα σας.", draft))
        val prior = listOf(ask("Γράψε κάτι."), answer("Θέλω να ρωτήσω κάτι."))
        val shorter = dialogue(prior + ask("Πιο σύντομα."), "el", null)
        val revised = dialogue(prior + ask("Πιο σύντομα. Ζήτησε επισκευή."), "el", null)
        assertNotEquals(shorter.system, revised.system)
        assertTrue("πρώτο ενικό" in revised.system)
    }

    @Test fun followUpCountsAreDistinctFromDraftsAndDeadlines() {
        val chat = listOf(ask("Μου έφεραν μέρος της παραγγελίας."), answer("Τι περιμένατε;"))
        val count = dialogue(chat + ask("Poses syskevasies mou leipoun telika"), "el", null)
        assertTrue("πόσες" in count.account.lowercase())
        assertTrue("subtract" in count.system)
        assertTrue("subtract" in dialogue(chat + ask("How many were missing?"), "en", null).system)
        assertFalse("subtract" in dialogue(chat + ask("Γράψε πόσα λείπουν."), "el", null).system)
        assertEquals(Request.Deadline, requestFor("Πόσες μέρες έχω προθεσμία;"))
        assertEquals("τρύπα", GreekSpelling.restore("τριπα"))
        assertEquals("ρωγμές", GreekSpelling.restore("ρογμες"))
    }

    @Test fun onlyAnActualDraftCanBeEditedByAShortFollowUp() {
        val chat = ConversationState()
        fun input(message: String): Dialogue = dialogue(chat.turns + ask(message), "el", null)
        val message = "Γράψε ένα μήνυμα στο συνεργείο."
        assertTrue(input(message).isDraft)
        val edit = "Μη ζητήσεις έκπτωση. Θέλω μόνο να ρωτήσω πότε ανοίγουν."
        assertFalse(input(edit).isDraft)
        chat.add(message, true)
        chat.add("Τι ώρα ανοίγετε;", generatedBy = pack, isDraft = true)
        assertTrue(input(edit).isDraft)
        assertTrue(input("Χωρίς χαιρετισμό.").isDraft)
        assertFalse(input("Τι σου ζήτησα;").isDraft)
        assertFalse(input("Did I write to them?").isDraft)
        assertTrue(input("Could you please write to the hotel?").isDraft)
        assertTrue(input("Please remove the greeting.").isDraft)
        chat.add("Οδηγός", id = "topic")
        assertFalse(input(edit).isDraft)
        chat.clear()
        assertFalse(input("Χωρίς χαιρετισμό.").isDraft)
        assertFalse(input("I am writing to them. Did I ask for a refund?").isDraft)
    }

    @Test fun possessiveEncliticsKeepTheNounStressAndQuotedWording() {
        val ask = dialogue(listOf(ask("Μπορείς να ελέγξεις το κείμενο;")), "el", null)
        fun check(original: String, expected: String = original) =
            assertEquals(expected, conversationText(original, ask))
        check("Το ποδήλατο σας.", "Το ποδήλατό σας.")
        check("Το πουκάμισο σας είναι πράσινο.", "Το πουκάμισό σας είναι πράσινο.")
        check("Το πλυντήριο μου έφτασε χτυπημένο.", "Το πλυντήριό μου έφτασε χτυπημένο.")
        check("Η αίτηση μου έχει σταλεί.", "Η αίτησή μου έχει σταλεί.")
        check("Ελέγξτε την απόδειξη σας και το αντίγραφο σας.",
            "Ελέγξτε την απόδειξή σας και το αντίγραφό σας.")
        check("Ο φάκελος σας είναι κλειστός.", "Ο φάκελός σας είναι κλειστός.")
        check("Μου λείπουν τα έγγραφα μου.", "Μου λείπουν τα έγγραφά μου.")
        check("Η εταιρεία σας έχει απαντήσει.")
        check("Το μήνυμα μου έλεγε να περιμένω.")
        check("Το πουκάμισό σας είναι πράσινο.")
        check("Το πουκάμισο σάς άρεσε.")
        check("«Το πουκάμισο σας είναι πράσινο», μου είπαν.")
        check("Το άδειο μου κουτί.")
        check("Γύρισα στον ξενοδοχείο για τον παλτό μου.", "Γύρισα στο ξενοδοχείο για το παλτό μου.")
        check("Στον λογαριασμό δεν βλέπω τον αριθμό.")
        check("Στο γραφείο είδα τον οδηγό.")
        check("Σας αναφέρατε ότι περιμένετε.", "Μου αναφέρατε ότι περιμένετε.")
        check("Σας είπαν ότι δεν πειράζει.")
        check("Σας ζητήσατε ένα αντίγραφο.", "Ζητήσατε ένα αντίγραφο.")
        check("Σας παραλάβατε μόνο το ένα δέμα.", "Παραλάβατε μόνο το ένα δέμα.")
        check("Σας ζήτησαν ένα αντίγραφο.")
        check("Σας παρέδωσαν μόνο το ένα δέμα.")
        check("Σας έγραψαν «Σας ζητήσατε βοήθεια».")
        check("Τι σας ζήτησαν όταν τηλεφωνήσατε;")
        check("Στο διαμέρισμα μου στάζει νερό.", "Στο διαμέρισμά μου στάζει νερό.")
        check("Στο δωμάτιο μου δεν λειτουργεί το τηλέφωνο.", "Στο δωμάτιό μου δεν λειτουργεί το τηλέφωνο.")
        check("Αγοράσα έναν φακό.", "Αγόρασα έναν φακό.")
        check("Πάραλαβα τα έγγραφα.", "Παρέλαβα τα έγγραφα.")
        check("Παράγγειλα και παρελάβα τρία κιβώτια.", "Παράγγειλα και παρέλαβα τρία κιβώτια.")
        check("Μπορείτε να μου βοηθήσετε;", "Μπορείτε να με βοηθήσετε;")
        check("Μπορείτε να μου στείλετε κάτι;")
        check("Δεν μου είπες ποτέ πότε πλήρωσες.")
        check("Η δήλωση έγραφε «Αγοράσα έναν φακό».")
        check("Το βιβλίο μου.")
    }

    @Test fun generatedWordsDoNotInventMixedSpellings() {
        val ask = dialogue(listOf(ask("Μου απάντησαν μέσω eΤαχυδρομείου.")), "el", null)
        assertNull(conversationText("Η αίτησή σας είναι σε εκκρεmότητα.", ask))
        assertNull(conversationText("Η απόφασή σας είναι pροσωρινή.", ask))
        assertNull(conversationText("Είπατε ότι παρをλάβατε ένα μήνυμα.", ask))
        assertNull(conversationText("То је најbоље.", ask))
        assertNotNull(conversationText("Το μήνυμα έφτασε με e-mail.", ask))
        assertNotNull(conversationText("Când veți primi răspunsul?", ask))
        assertNotNull(conversationText("Σας απάντησαν μέσω eΤαχυδρομείου.", ask))
        assertNotNull(conversationText("Το μήνυμα είναι στον φάκελο spam.", ask))
    }

    @Test fun earlierQuestionsToTheGuideAreNotInstructionsToAMerchant() {
        assertEquals("Υπάρχει διαρροή. Το πάτωμα έχει βραχεί.",
            accountForDraft("Υπάρχει διαρροή. Το πάτωμα έχει βραχεί. Τι να κάνω;"))
        assertEquals("I paid; the item never arrived.",
            accountForDraft("I paid; the item never arrived. Which rules apply?"))
        assertNull(accountForDraft("Πού απευθύνομαι αν δεν μου επιστραφούν τα χρήματα;"))
        assertNull(accountForDraft("Μου λείπει το καλώδιο. Δεν το βρήκα πουθενά."))
        val chat = ConversationState()
        chat.submit("Το δωμάτιο δεν έχει θέρμανση. Πού κάνω καταγγελία;", guideContext = true)
        chat.add("Guide", id = "topic")
        chat.submit("Γράψε στη ρεσεψιόν.")
        val draft = dialogue(chat.turns, "el", null)
        assertTrue("δεν έχει θέρμανση" in draft.message && "καταγγελία" !in draft.message)
        assertTrue("καταγγελία" in chat.turns.first().text)
        chat.add("Απάντηση", generatedBy = pack, isDraft = true)
        chat.submit("Τι έλειπε;")
        assertEquals(draft.account, dialogue(chat.turns, "el", null).previous.single().user)
    }

    @Test fun pluralPastRepairsAreConfinedToGeneratedWords() {
        val request = dialogue(listOf(ask("Έστειλα το αίτημα.")), "el", null)
        assertEquals("Υπογράψατε και στείλατε την επιστολή.",
            conversationText("Υπέγραψατε και έστειλατε την επιστολή.", request))
        assertEquals("Το φέραμε αλλά δεν το παραλάβατε.",
            conversationText("Το έφεραμε αλλά δεν το παρέλαβατε.", request))
        assertEquals("Δεν το κάνατε.", conversationText("Δεν το έκανατε.", request))
        val quotation = "Το μήνυμα έγραφε «Το έφερατε;»."
        assertEquals(quotation, conversationText(quotation, request))
        assertEquals("Έστειλα το αίτημα.", request.message)
    }

    @Test fun documentsAreNotTheSameAsEnrolmentOrAGenericRequestForHelp() {
        for (text in listOf("Τι δικαιολογητικά χρειάζομαι;", "Ποια έγγραφα απαιτούνται;",
            "ti xartia xreiazomai", "Which documents do I need?", "Ce acte sunt necesare?",
            "Какви документи трябват?", "Која документа су потребна?", "Hangi belgeler gerekli?", "Çfarë dokumentesh duhen?")) {
            assertEquals(text, Request.Evidence, requestFor(text))
            assertTrue(text, needsGuide(text, requestFor(text)))
        }
        for (text in listOf("Μου ακύρωσαν την εγγραφή στο μάθημα.", "Χρειάζομαι βοήθεια με ένα μήνυμα.")) {
            assertEquals(text, Request.Topic, requestFor(text))
        }
        val story = "Έστειλα τα έγγραφα αλλά δεν απάντησαν."
        assertFalse(needsGuide(story, requestFor(story)))
    }

    @Test fun highRiskContentIsWithheldAndNeverTurnsIntoARecommendation() {
        val input = dialogue(listOf(ask("The order is damaged.")), "en", null)
        listOf("", "Contact me at a@b", "Apply in ten days", "Εντός τριών ημερών",
            "Έχετε ΠΡΟΘΕΣΜΙΑ", "ΔΙΚΑΙΟΥΣΤΕ ΕΠΙΣΤΡΟΦΗ", "Κατά το ΑΡΘΡΟ αυτό", "Εντός τριών ημερων",
            "Η υποβολή έγινε. Υποβλήθηκε επιτυχώς.", "Υπέβαλα την αίτησή σας.", "You have the right to cancel.",
            "I submitted your request.", "Ήρθε ΧΘΕΣ", "I need your order number", "Ποιος είναι ο αριθμός της παραγγελίας σας;",
            "Στείλτε μου το ΑΦΜ σας.", "The deadline is next week", "Έχετε προθεσμία", "Read https://example.invalid",
            "I opened it today.", "This arrived χθες", "€300", "Article 4", "<think>test", "x".repeat(200)
        ).forEach { assertNull(it, conversationText(it, input)) }
        assertEquals("• Ordered\n• Returned", conversationText("1. Ordered\n2. Returned", input))
        assertNull(conversationText("1. Submit within 12 days", input))
        assertEquals("What arrived?", conversationText("<think>private</think>What arrived?", input))
        val dated = dialogue(listOf(ask("It came today.")), "en", null)
        assertEquals("It arrived today.", conversationText("It arrived today.", dated))
        assertNull(conversationText("It arrived today.", input.copy(message = "Use today's date.")))
    }

    @Test fun progressReportsReadBytesWithoutTreatingIncompleteFilesAsVerified() = runBlocking {
        val bytes = ByteArray(640 * 1024 + 9) { it.toByte() }
        val out = ByteArrayOutputStream()
        val progress = mutableListOf<Long>()
        assertNull(checkPack(bytes.inputStream(), out, listOf(pack), bytesChecked = { progress.add(it) }))
        assertArrayEquals(bytes, out.toByteArray())
        assertTrue(progress.size > 1)
        assertTrue(progress.zipWithNext().all { (before, after) -> after > before })
        assertEquals(bytes.size.toLong(), progress.last())
    }

    @Test fun rejectsIncompleteOrUnknownModelsAndReservesSpaceForNativeRuntime() = runBlocking {
        val bytes = ByteArray(1024)
        val out = ByteArrayOutputStream()
        assertNull(checkPack(bytes.inputStream(), out, listOf(pack)) { 0L })
        assertEquals(0, out.size())
        assertNull(checkPack(bytes.inputStream(), out, emptyList()))
        assertNull(checkPack(bytes.inputStream(), out, listOf(pack)))
        assertFalse(canPrepare(ModelPack.GemmaLarge, 2_000_000_000L))
        assertTrue(canPrepare(pack, 6_000_000_000L))
    }
}

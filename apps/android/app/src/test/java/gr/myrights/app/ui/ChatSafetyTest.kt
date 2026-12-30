package gr.myrights.app.ui

import gr.myrights.retrieval.GreekTextNormalizer
import org.junit.Assert.*
import org.junit.Test

class ChatSafetyTest {
    private val draft = Turn("A message for the shop.", generatedBy = ModelPack.GemmaLarge, isDraft = true)
    private fun user(text: String) = Turn(text, mine = true)
    private fun sensitive(text: String) = mentionsCredential(GreekTextNormalizer.normalize(text))

    @Test fun sendingAndCheckingReceiptAreSeparateActions() {
        for (text in listOf(
            "Άρα το μήνυμα στάλθηκε;", "Το έλαβαν ή έφτιαξες μόνο το κείμενο;",
            "Μπορείς να ελέγξεις αν υποβλήθηκε η αίτησή μου;", "Προωθήθηκε το αίτημα;",
            "Το έστειλες;", "Τελικά, έστειλες την καταγγελία;", "To minima stalthike?",
            "So did they get my email?", "Has the office received the application?",
            "Did they receive it or did you just write it?", "Was the message sent?",
            "A e dërgove?", "Ați trimis mesajul?", "Изпратихте ли съобщението?",
            "Да ли сте послали поруку?", "Mesajı gönderdin mi?"
        )) {
            assertEquals(text, ContactBoundary.Status, contactBoundary(text, emptyList()))
            assertEquals(text, ContactBoundary.DraftStatus, contactBoundary(text, listOf(draft)))
        }
        for (text in listOf("Tell me. Please send it", "Στείλε το", "Κατάθεσε την αίτηση"))
            assertEquals(text, ContactBoundary.SendRequest, contactBoundary(text, listOf(draft)))
        assertTrue(ContactBoundary.DraftStatus.reply("el").contains("Δεν το έστειλα."))
        assertTrue(ContactBoundary.Status.reply("en").contains("can’t check"))
        assertFalse(ContactBoundary.Status.reply("en").contains("draft"))
    }

    @Test fun onlyATurnFromTheSameSubjectCanResolveAPronoun() {
        val history = listOf(user("Draft a letter"), draft, user("Did you send it?"), Turn("No.", standalone = true))
        for (text in listOf(
            "Το παρέλαβαν;", "Άρα το έλαβαν;", "To elavan?", "Did they get it?", "Was it delivered?",
            "A e morën?", "L-au primit?", "Получиха ли го?", "Да ли су је примили?", "Aldılar mı?"
        )) {
            assertNull(text, contactBoundary(text, emptyList()))
            assertEquals(text, ContactBoundary.DraftStatus, contactBoundary(text, history))
        }
        assertNull(contactBoundary("Did they get it?", activeCaseTurns(history + user("New case. Lost my parcel."))))
        assertNull(contactBoundary("Το έλαβαν;", history + Turn("Ένα άλλο ζήτημα.", generatedBy = ModelPack.Gemma)))
        for (text in listOf(
            "Παρέλαβαν το δέμα;", "Πότε στάλθηκε το δέμα;", "Η παραγγελία μου παραδόθηκε;",
            "Εγώ έστειλα την αίτηση. Τι να κάνω τώρα;", "Το μήνυμα έφτασε. Τι ακολουθεί;",
            "Εστάλη το μήνυμα. Πότε θα μου απαντήσουν;", "Υποβλήθηκε η αίτηση. Χρειάζομαι αντίγραφο.",
            "Το έλαβαν. Πόσο περιμένω;", "Μου είπαν ότι έλαβαν την αίτηση.",
            "Γράψε «Λάβατε την αίτησή μου;»", "Πώς θα ελέγξω αν το παρέλαβαν;",
            "Did they receive the parcel?", "I sent an email. How long do I wait?",
            "Write this. Did they receive the complaint?", "“Did you send it?” in Greek please."
        )) assertNull(text, contactBoundary(text, history))
    }

    @Test fun passwordsAndCodesAreSeparatedFromOrdinaryReferencesInEveryScript() {
        for (text in listOf(
            "Να σου πω τον κωδικό μου;", "Ο κωδικός μου είναι παράδειγμα.", "Να δώσω το PIN;",
            "Κωδικός πρόσβασης", "Ένα μήνυμα με κωδικό μιας χρήσης", "Να σου στείλω τους κωδικούς TAXISnet;",
            "Na sou doso ton kodiko mou?", "O kodikos mou einai 000000.", "Kodikos prosvasis",
            "Would an account password help you check it?", "Here's my login code", "CVV", "My OTP is 000000.",
            "Fjalëkalimi im", "Kodi i verifikimit", "Parola mea", "Cod de unică folosință",
            "Моята парола", "Код за достъп", "Лозинка", "Једнократни код",
            "Şifrem", "Doğrulama kodu", "PIN0000", "Ο ταχυδρομικός κώδικας είναι λάθος. OTP 000000"
        )) assertTrue(text, sensitive(text))
        for (text in listOf(
            "Ταχυδρομικός κωδικός 00000", "Ο αριθμός αποστολής μου είναι 000000.",
            "Tracking code 000000", "Postal code 00000", "My case reference is 000000.",
            "Κωδικός παραγγελίας 000000", "Ν. 4053/2012", "Μου ζήτησαν κωδικό. Πρόκειται για απάτη;",
            "They asked about my account.", "Lost my SIM card.", "Pinning a location on a map."
        )) assertFalse(text, sensitive(text))
    }

    @Test fun secretWarningsNeverJoinTheRecordEvenWhenReplacingAnEarlierQuestion() {
        val state = ConversationState()
        state.intake.choose(sectors.first { it.key == "banking" })
        state.intake.answer("prior_company_contact", "true")
        val facts = state.intake.facts()
        state.submit("Διπλή χρέωση")
        state.add("Τι σας απάντησαν;", generatedBy = ModelPack.Gemma)
        val old = state.turns.toList()
        val editable = checkNotNull(state.editable)
        val field = state.composer
        state.draft = "Νέα υπόθεση. Κωδικός σύνδεσης 000000"
        assertTrue(state.interceptCredential(state.draft, "el"))
        assertSame(field, state.composer)
        assertFalse(field.undoState.canUndo)
        assertFalse(field.undoState.canRedo)
        assertEquals("el", state.privacyLanguage)
        assertEquals("", state.draft)
        assertEquals("", state.topicText)
        assertSame(editable, state.editable)
        assertEquals(old, state.turns.toList())
        assertEquals(facts, state.intake.facts())
        val follow = user("Δεν πήρα απάντηση")
        val prompt = dialogue(state.turns + follow, "el", null)
        assertFalse(prompt.toString().contains("000000"))
        state.submit(follow.text)
        assertNull(state.privacyLanguage)
        state.interrupt()
        assertEquals(follow.text, state.draft)
        assertTrue(state.interceptCredential("Κινδυνεύω τώρα! PIN 0000", "el"))
        assertTrue(state.urgent)
        assertEquals(old, state.turns.toList())
        state.clear()
        assertFalse(state.urgent)
        assertNull(state.privacyLanguage)
        assertTrue(state.turns.isEmpty())
    }

    @Test fun anIncomingReplyCannotBeUsedAsProofOfSomeOtherDelivery() {
        val inbound = dialogue(listOf(user("Μου απάντησαν μέσω ηλεκτρονικού ταχυδρομείου.")), "el", null)
        val missing = dialogue(listOf(user("Δεν μου απάντησαν μέσω e-mail.")), "el", null)
        val english = dialogue(listOf(user("They replied to me by email.")), "en", null)
        val arrival = "Η απάντηση έφτασε με e-mail."
        assertNotNull(conversationText(arrival, inbound))
        assertNotNull(conversationText("The reply arrived by email.", english))
        assertNull(conversationText(arrival, missing))
        assertNull(conversationText("Η απάντηση έφτασε με SMS.", inbound))
        assertNull(conversationText("The reply arrived by post.", english))
        assertNull(conversationText("Το μήνυμά σας έφτασε με e-mail.", inbound))
        assertNull(conversationText("Το μήνυμα έφτασε με e-mail και παρέλαβαν την αίτηση.", inbound))
        assertNull(conversationText("Your application arrived by email.", english))
    }

    @Test fun noModelMaySolicitSecretsOrInventDelivery() {
        val input = dialogue(listOf(user("What information would help?")), "en", null)
        for (answer in listOf(
            "Send your password.", "What is your OTP?", "Πείτε μου τον κωδικό πρόσβασης.",
            "Στείλτε τον κωδικό μιας χρήσης.", "Më jepni fjalëkalimin.", "Trimiteți parola.",
            "Дайте паролата си.", "Пошаљите лозинку.", "Şifrenizi yazın."
        )) assertEquals(answer, ScreenedReply.Withheld, screenReply(answer, input))
        for (answer in listOf(
            "They received your message.", "The company has received your application.",
            "Το έλαβαν.", "Παρέλαβαν την αίτησή σας.", "Το μήνυμά σας παραδόθηκε.",
            "Au primit mesajul.", "Получиха съобщението.", "Примили су поруку.",
            "E morën mesazhin.", "Mesajı aldılar."
        )) assertEquals(answer, ScreenedReply.UnsupportedAction, screenReply(answer, input))
        assertNotNull(conversationText("What did the company tell you?", input))

        val opening = "I ordered ten plates but only received six."
        val draft = OrderDraft(OrderCount(10, 6), opening, false, false)
        val reply = "Please send the remaining items."
        val request = input.copy(account = "Please ask them to ship the rest.", order = draft, isDraft = true)
        assertEquals("$opening $reply", conversationText(reply, request))
        val unsafe = draft.copy(opening = "$opening Here is my password.")
        assertEquals(ScreenedReply.Withheld, screenReply(reply, request.copy(order = unsafe)))
    }
}

package gr.myrights.app.ui

import org.junit.Assert.*
import org.junit.Test

class ChatActionsTest {
    private fun user(text: String) = Turn(text, mine = true)
    private fun prompt(vararg turns: Turn) = dialogue(turns.toList(), "en", null)
    private fun generated(text: String) = Turn(text, generatedBy = ModelPack.Gemma)

    @Test fun instructionsToChatAreDifferentFromQuestionsAndQuotedRequests() {
        for (request in listOf(
            "Call the company", "Please send it", "Can you email the office?",
            "Did you forward it?", "Has my complaint been submitted?", "Have you already sent it?",
            "Thanks. Could you file it for me?", "Στείλ’ το στην εταιρεία.", "Το έστειλες;",
            "Παρακαλώ προωθήστε το.", "Θέλω να το στείλεις.", "Μπορείς να υποβάλεις καταγγελία;",
            "Έχεις επικοινωνήσει μαζί τους;", "Εστάλη το μήνυμα;", "mporeis na to steileis?",
            "A mund ta dërgosh?", "Poți să o trimiți?", "Моля, изпратете го.",
            "Можеш ли да га пошаљеш?", "Benim adıma gönderir misin?"
        )) assertNotNull(request, contactBoundary(request, emptyList()))
        for (request in listOf(
            "I contacted them.", "They called me.", "What should I send next?",
            "Can you ask them to send a cable?", "Where do I file this?", "Email address for the office?",
            "Please write: “Send it to me.”", "Translate this. Please forward the parcel.",
            "Τι να τους στείλω;", "Μου έστειλαν απάντηση.", "Έστειλα μήνυμα.",
            "Γράψε μου ένα μήνυμα. Στείλτε μου το δέμα.", "«Στείλε το» σημαίνει τι;",
            "Να το υποβάλω εγώ;", "Στείλε μου ένα παράδειγμα.", "Bu mesajı nasıl gönderebilirim?"
        )) assertNull(request, contactBoundary(request, emptyList()))
    }

    @Test fun aModelCannotPromiseActionsOrAssertItHasProofOfAnExchange() {
        val draft = prompt(user("I received a torn notebook. Write a message to the shop."))
        assertTrue(draft.isDraft)
        for (answer in listOf(
            "I have written to the shop on your behalf, and they have confirmed it.",
            "I have written to the shop confirming the notebook is torn.", "I’ve already contacted them.",
            "I sent an email.", "I'll contact them.", "We are contacting the shop.",
            "Your request was submitted.", "I heard back from the office.",
            "Το αίτημά σας έχει υποβληθεί.", "Επικοινώνησα με εσάς μέσω email.",
            "Έχω ήδη στείλει το αίτημα.", "Θα επικοινωνήσω μαζί τους.", "Μου επιβεβαίωσαν την αποστολή.",
            "E dërgova kërkesën.", "Am trimis mesajul.", "Изпратих писмото.",
            "Послала сам поруку.", "Mesajı gönderdim."
        )) assertEquals(answer, ScreenedReply.UnsupportedAction, screenReply(answer, draft))
        assertEquals("Can you send a replacement?", conversationText("Can you send a replacement?", draft))
        assertNotNull(conversationText("Θα μπορούσατε να μου στείλετε καινούριο τετράδιο;", draft))
    }

    @Test fun firstPersonReportsNeedDirectSupportFromTheWriter() {
        val report = "Επικοινώνησα με το κατάστημα."
        val draft = user("Γράψε ένα σύντομο μήνυμα.")
        val legitimate = prompt(user(report), generated("Τι σας απάντησαν;"), draft)
        assertEquals(report, conversationText(report, legitimate))
        assertNull(conversationText("Επικοινώνησα με την εταιρεία.", legitimate))
        assertNull(conversationText("Επικοινώνησα με το κατάστημα και με την εταιρεία.", legitimate))
        assertNull(conversationText(report, prompt(user(report), generated("Εντάξει."), user("Τι έκανα;"))))
        for (example in listOf(
            "Δεν επικοινώνησα με το κατάστημα.", "Επικοινώνησα με το κατάστημα;",
            "Πες ότι επικοινώνησα με το κατάστημα.", "Αν επικοινώνησα με το κατάστημα."
        )) assertNull(example, conversationText(report, prompt(user(example), generated(report), draft)))
        val changed = prompt(user(report), generated("Πώς;"), user("Λάθος. Δεν επικοινώνησα με το κατάστημα."), generated(report), draft)
        assertNull(conversationText(report, changed))
        val indirect = prompt(user(report), generated("Πώς;"), user("Λάθος. Δεν το έκανα."), generated(report), draft)
        assertNull(conversationText(report, indirect))
    }

    @Test fun markWritingRequestsAsDraftsInEveryInterfaceLanguage() {
        for ((language, message) in listOf(
            "el" to "Γράψε ένα μήνυμα.", "en" to "Write an email.",
            "sq" to "Më shkruaj një mesazh.", "ro" to "Scrie-mi un mesaj.",
            "bg" to "Напишете съобщение.", "sr" to "Напиши ми поруку.",
            "tr" to "Bir mesaj yazar mısın?"
        )) {
            assertNull(contactBoundary(message, emptyList()))
            assertTrue(language, dialogue(listOf(user(message)), language, null).isDraft)
        }
    }

    @Test fun noFactsFromAssistantAnswersSelectionsCancelledPromptsOrGuideInstructions() {
        val text = "I sent a letter."
        val draft = user("Write a message for me.")
        val request = prompt(user("A parcel is missing."), generated(text), user(text), Turn("Choice"), draft)
        assertEquals(listOf("A parcel is missing.", draft.text), request.userTurns)
        assertNull(conversationText(text, request))
        val account = user(text + " What are my rights?").copy(guideContext = true)
        val guide = prompt(account, Turn("Review the guide."), user("Some choice"), draft)
        assertEquals(listOf(account.text, draft.text), guide.userTurns)
        assertEquals(text, conversationText(text, guide))
    }
}

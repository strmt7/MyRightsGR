package gr.myrights.app.ui

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class AssistantTest {
    private val pack = ModelPack.Gemma
    private fun answer(text: String) = Turn(text, generatedBy = pack)
    private fun ask(text: String) = Turn(text, mine = true)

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

    @Test fun historyDropsOldestCompletePairsAndClearInvalidatesPendingOutput() {
        val chat = ConversationState()
        repeat(30) {
            chat.add("event $it", true)
            chat.add("response $it", generatedBy = pack)
        }
        chat.add("summarize", true)
        val before = chat.generation
        val history = dialogue(chat.turns, "en", null).previous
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
            "is this legal?", "μέχρι πότε λήγει;", "Which law?", "Which authority?", "do I qualify for compensation?")) {
            assertTrue(text, needsGuide(text, requestFor(text)))
        }
        for (text in listOf("What colour was it?", "Help me write a message", "When did I say I called?",
            "Μπορείς να το πεις πιο απλά;")) assertFalse(text, needsGuide(text, requestFor(text)))
    }

    @Test fun highRiskContentIsWithheldAndNeverTurnsIntoARecommendation() {
        val input = dialogue(listOf(ask("The order is damaged.")), "en", null)
        listOf("", "Contact me at a@b", "Apply in ten days", "Εντός τριών ημερών",
            "The deadline is next week", "Έχετε προθεσμία", "Read https://example.invalid",
            "I opened it today.", "This arrived χθες", "€300", "Article 4", "<think>test", "x".repeat(200)
        ).forEach { assertNull(it, conversationText(it, input)) }
        assertEquals("• Ordered\n• Returned", conversationText("1. Ordered\n2. Returned", input))
        assertNull(conversationText("1. Submit within 12 days", input))
        assertEquals("What arrived?", conversationText("<think>private</think>What arrived?", input))
        assertEquals("It arrived today.", conversationText("It arrived today.", input.copy(message = "It came today.")))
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

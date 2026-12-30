package gr.myrights.app.ui

import gr.myrights.app.data.CatalogVerifier
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class GuideAnswerTest {
    private val facts = mapOf("sector" to "courier")
    private val contact = questions.first { it.key == "prior_company_contact" }
    private val whenItHappened = questions.first { it.key == "event_date" }

    @Test fun wholeAnswersNeverCommitFactsOrGuessFromANarrative() {
        for ((expected, messages) in listOf(
            "true" to listOf("Ναι!", "nai", "YES", "Po", "Da", "Да", "Evet"),
            "false" to listOf("Όχι", "oxi", "No", "Jo", "Nu", "Не", "Hayır"),
            "" to listOf("Δεν ξέρω", "den kserw", "I’m not sure", "Nuk e di", "Nu știu", "Не знам", "Bilmiyorum")
        )) {
            for (text in messages) {
                val answer = requireNotNull(contact.suggestAnswer(text, facts))
                assertEquals(text, expected, answer.value)
                assertFalse(answer.matches(whenItHappened, facts))
                assertFalse(answer.matches(contact, facts + ("sector" to "bank")))
            }
        }
        assertNull(requireNotNull(contact.suggestAnswer("ne", facts)).value)
        for (text in listOf("δεν είπα ναι", "όχι;", "Ναι, αλλά όχι στην εταιρεία", "not now", "no idea",
            "yes please send", "όχι για το δέμα", "Όχι! Κινδυνεύω τώρα", "неделя", "ναι και όχι")) {
            assertNull(text, contact.suggestAnswer(text, facts))
        }
        val chat = ConversationState()
        chat.submit("nai", answer = contact.suggestAnswer("nai", facts))
        assertTrue(chat.intake.facts().isEmpty())
        assertFalse(chat.turns.single().guideContext)
        chat.submit("oxi", answer = contact.suggestAnswer("oxi", facts))
        assertTrue(chat.rewind(chat.turns.last()))
        assertEquals("true", chat.suggested?.value)
        chat.showChoices()
        assertNull(chat.suggested?.value)
        chat.clear()
        assertNull(chat.suggested)
    }

    @Test fun exactLabelsAreScopedToTheVisibleQuestionAndAmbiguitiesAreLeftOpen() {
        for (question in questions.filter { it.options.isNotEmpty() }) {
            for (option in question.options) {
                for (text in listOf(option.el, option.en)) {
                    assertEquals(question.key + " " + text, option.id, question.suggestAnswer(text, facts)?.value)
                }
                val translated = "Επιλογή " + option.id
                assertEquals(option.id, question.suggestAnswer(translated, facts) {
                    if (it == option.en) translated else it
                }?.value)
            }
            assertNull(requireNotNull(question.suggestAnswer("ναι", facts)).value)
            assertEquals("", question.suggestAnswer("Δεν γνωρίζω", facts)?.value)
            assertNull(requireNotNull(question.suggestAnswer("same", facts) { "same" }).value)
        }
    }

    @Test fun translatedChoiceLabelsWorkAsAnswersButQuestionsNeverDo() {
        for (language in Translations.languages) {
            val pack = CatalogVerifier.json.decodeFromString<Map<String, String>>(
                File("src/main/assets/languages/$language.json").readText()
            )
            for (question in questions) {
                for (option in question.options) {
                    val label = pack.getValue(option.en)
                    val answer = question.suggestAnswer(label, facts, pack::getValue)
                    assertEquals("$language ${question.key} $label", option.id, answer?.value)
                    assertNull(question.suggestAnswer("$label?", facts, pack::getValue))
                    assertNull(question.suggestAnswer("$label;", facts, pack::getValue))
                }
            }
        }
    }

    @Test fun dateEditorCanCorrectImpossibleInputAndCannotBeFilledWithSomethingElse() {
        for (candidate in listOf("21/3/2026", "2026-03-21", "31/2/2026", "21/03/20260")) {
            val answer = whenItHappened.suggestAnswer(candidate, facts)
            assertEquals(candidate, answer?.value)
            assertNull(contact.suggestAnswer(candidate, facts))
        }
        for (text in listOf("χθες", "21/3", "Ν. 1234/2022", "ίσως 21/3/2026", "ναι", "12/3/2026 και 2/4/2026"))
            assertNull(text, whenItHappened.suggestAnswer(text, facts))
        val region = questions.first { it.key == "region" }
        assertNull(region.suggestAnswer("Ναι", facts))
    }
}

package gr.myrights.app.ui

import gr.myrights.app.data.CatalogVerifier
import gr.myrights.domain.CatalogPackage
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ConversationStepTest {
    private val catalog = CatalogVerifier.json.decodeFromString<CatalogPackage>(
        File("src/main/assets/catalog.json").readText()
    )
    private val instant = java.time.Instant.parse(catalog.createdAt).plusSeconds(120)
    private val facts = mapOf("sector" to "courier", "prior_company_contact" to "false")
    private val parcel = requireNotNull(catalog.procedureById("proc_courier_company_step1"))
    private val series = requireNotNull(guideSequence(parcel, catalog, facts, instant))

    @Test fun exactQuestionsDoNotTurnAStoryIntoACommand() {
        listOf("Και μετά;", "ΚΑΙ ΈΠΕΙΤΑ;", "ti kanw meta;", "What’s next?", "Hapi tjetër?",
            "Ce urmează?", "Какво следва?", "Šta dalje?", "Шта даље?", "Sonraki adım?").forEach {
            assertEquals(it, StepMove.Next, stepCommand(it))
        }
        listOf("Βήμα 2", "Vima 2!", "step 2", "Hapi 2", "Pasul 2", "Стъпка 2", "Корак 2", "Adım 2").forEach {
            assertEquals(it, StepMove.Number(2), stepCommand(it))
        }
        for (text in listOf("και μετά με κάλεσαν", "το επόμενο βήμα έγινε χθες", "next week",
            "the deadline for step 2", "make a submission", "Επόμενο βήμα, κινδυνεύω τώρα",
            "първата стъпка е готова", "step -2", "step 3.5", "step 2 or step 3", "2")) {
            assertNull(text, stepCommand(text))
        }
        assertEquals(Request.Urgent, requestFor("Επόμενο βήμα, κινδυνεύω τώρα"))
        assertEquals(Request.Deadline, requestFor("Ποια είναι η προθεσμία για το επόμενο βήμα;"))
    }

    @Test fun stepsAreBoundToThisGuideAndEditionOnly() {
        for (procedure in catalog.procedures) {
            val walk = currentWalkthrough(procedure, catalog, instant)
            val sequence = guideSequence(procedure, catalog, facts, instant)
            if (walk == null || walk.alternatives) {
                assertNull(procedure.id, sequence)
                continue
            }
            requireNotNull(sequence)
            var cursor: StepPosition? = null
            walk.items.forEachIndexed { index, item ->
                val position = sequence.move(cursor, StepMove.Next)
                assertEquals(index, position.index)
                assertNull(position.boundary)
                assertTrue(sequence.reply(position, true).endsWith(item.textEl))
                assertTrue(sequence.reply(position, false).endsWith(item.textEn))
                assertTrue(item.sourceIds.all { id -> id in procedure.sourceIds && catalog.sourceById(id) != null })
                cursor = position
            }
            val last = sequence.move(null, StepMove.Last)
            assertEquals(last, cursor)
            assertEquals(StepBoundary.End, sequence.move(last, StepMove.Next).boundary)
            assertEquals(last.index - 1, sequence.move(last, StepMove.Back).index)
            assertEquals(StepBoundary.Start, sequence.move(null, StepMove.Back).boundary)
            for (n in listOf(0, 999)) {
                val outside = sequence.move(last, StepMove.Number(n))
                assertEquals(StepBoundary.Missing, outside.boundary)
                assertEquals(last.index, outside.index)
            }
            val all = sequence.move(last, StepMove.All)
            assertEquals(walk.asReply(true), sequence.reply(all, true))
            for (changed in listOf(last.key.copy(facts = emptyMap()), last.key.copy(edition = "another"),
                last.key.copy(procedureId = "other_route"))) {
                assertNull(sequence.current(last.copy(key = changed)))
                assertEquals(0, sequence.move(last.copy(key = changed), StepMove.Next).index)
            }
        }
        assertNull(guideSequence(parcel, catalog, facts, java.time.Instant.parse(catalog.expiresAt)))
        val invalid = parcel.copy(sourceIds = emptyList())
        assertNull(guideSequence(invalid, catalog, facts, instant))
    }

    @Test fun aCorrectionReplaysFromThePriorStepAndClearingReallyClearsIt() {
        val chat = ConversationState()
        chat.navigate(series, null, StepMove.Next)
        val start = chat.position
        chat.submit("και μετά;")
        val prompt = chat.turns.last()
        assertFalse(prompt.guideContext)
        chat.navigate(series, start, StepMove.Next)
        assertEquals(1, chat.position?.index)
        assertTrue(chat.rewind(prompt))
        assertEquals(start, chat.position)
        chat.submit("βήμα 3")
        chat.navigate(series, chat.position, StepMove.Number(3))
        assertEquals(2, chat.position?.index)
        assertFalse(chat.rewind(prompt))
        assertTrue(chat.intake.facts().isEmpty())
        chat.clear()
        assertNull(chat.position)
        assertNull(chat.editable)
    }
}

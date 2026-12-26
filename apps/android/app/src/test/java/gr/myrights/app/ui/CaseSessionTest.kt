package gr.myrights.app.ui

import gr.myrights.domain.CaseRecord
import gr.myrights.domain.CaseState
import gr.myrights.domain.EvidenceItem
import org.junit.Assert.*
import org.junit.Test

class CaseSessionTest {
    private val image = EvidenceItem("photo", "sample.png", "image/png", "original.enc", "a".repeat(64), addedAtIso = "")
    private val record = CaseRecord("sample", "Sample", "", "route", "authority", "test",
        evidence = listOf(image), createdAtIso = "", updatedAtIso = "")

    @Test fun changingOrClosingACaseClearsAllOfItsPrivateDrafts() {
        for (next in listOf("second", null)) {
            val session = Session()
            session.caseId = record.id
            session.editing = "Unsaved"
            session.preparation = PreparationDraft(record.id, "Checklist", emptyList())
            session.redaction.open(record.id, image)
            val edit = requireNotNull(session.redaction.active)
            edit.areas.add(RedactionArea.centered(640, 480))

            session.caseId = record.id
            assertEquals("Unsaved", session.editing)
            assertEquals("Checklist", session.preparation?.label)
            assertSame(edit, session.redaction.active)
            assertEquals(1, edit.areas.size)

            session.caseId = next
            assertNull(session.editing)
            assertNull(session.preparation)
            assertNull(session.redaction.active)
        }
    }

    @Test fun aLateDismissalCannotClearANewEditOfTheSameImage() {
        val session = RedactionSession()
        session.open(record.id, image)
        val old = requireNotNull(session.active)
        old.areas.add(RedactionArea.full(320, 480))
        session.open(record.id, image)
        val current = requireNotNull(session.active)
        session.clear(old)
        assertSame(current, session.active)
        assertTrue(current.areas.isEmpty())
        session.clear(current)
        assertNull(session.active)
    }

    @Test fun aMaskCannotMoveToAnotherCaseOrReplacementFile() {
        val edit = RedactionSelection(record.id, image)
        assertEquals(image, edit.source(record, true))
        assertNull(edit.source(record, false))
        assertNull(edit.source(record.copy(state = CaseState.CLOSED), true))
        assertNull(edit.source(record.copy(id = "another"), true))
        for (evidence in listOf(
            emptyList(), listOf(image, image), listOf(image.copy(sha256 = "b".repeat(64))),
            listOf(image.copy(encryptedFileName = "replacement.enc")),
            listOf(image.copy(mimeType = "application/pdf")), listOf(image.copy(id = "other")),
        )) {
            assertNull(edit.source(record.copy(evidence = evidence), true))
        }
    }
}

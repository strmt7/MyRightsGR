package gr.myrights.app.ui

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.text.TextRange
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
            session.editing = CaseDraft("Unsaved")
            session.preparation = PreparationDraft(record.id, "Checklist", emptyList())
            session.redaction.open(record.id, image)
            val edit = requireNotNull(session.redaction.active)
            edit.areas.add(RedactionArea.centered(640, 480))

            session.caseId = record.id
            assertEquals("Unsaved", session.editing?.field?.text.toString())
            assertEquals("Checklist", session.preparation?.label)
            assertSame(edit, session.redaction.active)
            assertEquals(1, edit.areas.size)

            session.caseId = next
            assertNull(session.editing)
            assertNull(session.preparation)
            assertNull(session.redaction.active)
        }
    }

    @Test fun draftSelectionCountsOnlyThePassageAndNeverTruncatesTheLetter() {
        val raw = "A\r\nΈνα 🟢\nΩ"
        val draft = CaseDraft(raw)
        assertEquals(10, summaryLength(raw))
        draft.field.edit { selection = TextRange(9, 3) }
        assertEquals("Ένα 🟢", draft.field.copyRange(true))
        assertEquals(6, summaryLength(raw, 3, 9))
        assertEquals(raw, draft.field.copyRange(false))
        assertEquals(raw, draft.field.text.toString())
        draft.field.edit { selection = TextRange(2) }
        assertEquals(raw, draft.field.copyRange(true))
    }

    @Test fun savedEditsRetainTheCursorAndUnsavedEditsSurviveTemplateChanges() {
        val initial = CaseDraft("Προς την εταιρεία")
        val english = initial.withOriginal("To the company")
        assertEquals("To the company", english.field.text.toString())
        english.field.setTextAndPlaceCursorAtEnd("Personal edit")
        english.field.edit { selection = TextRange(4, 8) }
        val switched = english.withOriginal("Προς την εταιρεία")
        assertSame(english.field, switched.field)
        assertEquals("Personal edit", switched.field.text.toString())
        val saved = switched.withOriginal("Personal edit")
        assertSame(switched.field, saved.field)
        assertEquals(TextRange(4, 8), saved.field.selection)
        assertEquals("Personal edit", saved.initial)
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

package gr.myrights.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import gr.myrights.domain.CaseRecord
import gr.myrights.domain.CaseState
import gr.myrights.domain.EvidenceItem

/** Activity memory only. Reopening even the same file starts a new edit. */
internal class RedactionSession {
    var active by mutableStateOf<RedactionSelection?>(null)
        private set

    fun open(caseId: String, image: EvidenceItem) {
        active = RedactionSelection(caseId, image)
    }

    fun clear(expected: RedactionSelection? = active) {
        if (active === expected) active = null
    }
}

internal class RedactionSelection(private val caseId: String, image: EvidenceItem) {
    private val id = image.id
    private val file = image.encryptedFileName
    private val digest = image.sha256
    val areas = mutableStateListOf<RedactionArea>()

    fun source(record: CaseRecord, pro: Boolean): EvidenceItem? {
        if (!pro || record.id != caseId || record.state == CaseState.CLOSED) return null
        return record.evidence.singleOrNull { it.id == id }?.takeIf {
            it.encryptedFileName == file && it.sha256 == digest && it.mimeType.startsWith("image/")
        }
    }
}

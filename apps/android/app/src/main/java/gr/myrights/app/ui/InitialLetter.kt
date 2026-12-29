package gr.myrights.app.ui

import gr.myrights.adapters.DraftFields
import gr.myrights.domain.CaseRecord
import gr.myrights.domain.DraftField
import gr.myrights.domain.FactProvenance
import gr.myrights.domain.LetterTemplate
import gr.myrights.domain.validatedFields
import gr.myrights.inference.DeterministicFallbackEngine
import java.time.LocalDate

/** Only pass a template admitted by ReviewPolicy for this exact case and catalogue. */
internal fun initialLetter(
    record: CaseRecord,
    reviewed: LetterTemplate?,
    language: String,
    today: LocalDate = LocalDate.now(),
    translate: (String) -> String = { tr(it) }
): String {
    record.savedDraft?.let { return it }
    val fields = reviewed?.validatedFields() ?: return record.description
    val greek = language == "el"
    val body = when (language) {
        "el" -> reviewed.bodyEl
        "en" -> reviewed.bodyEn
        else -> translatedLines(reviewed.bodyEn, translate)
    }
    // A translated line must neither drop a fact nor introduce a different one.
    if (!greek && DraftField.parse(body)?.groupingBy { it }?.eachCount() !=
        DraftField.parse(reviewed.bodyEn)?.groupingBy { it }?.eachCount()) return record.description

    val values = fields.associate { field ->
        val confirmed = record.facts[field.key]?.takeIf {
            it.key == field.key && it.provenance == FactProvenance.USER_CONFIRMED
        }?.value?.takeIf { it.isNotBlank() }
        val value = when (field) {
            DraftField.TODAY -> displayDate(today.toString(), greek)
            DraftField.SUMMARY -> record.description
            DraftField.EVENT_DATE -> confirmed?.let(::canonicalDate)?.let { displayDate(it, greek) }
            // A typed recipient must be checked against the actual destination.
            DraftField.RECIPIENT_NAME -> null
            else -> confirmed
        }
        field.key to (value ?: checkNotNull(DraftFields.prompt(field, language)))
    }
    return DeterministicFallbackEngine().draftFromTemplate(body, values)
}

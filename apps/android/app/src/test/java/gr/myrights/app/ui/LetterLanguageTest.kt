package gr.myrights.app.ui

import gr.myrights.adapters.DraftFields
import gr.myrights.app.data.CatalogVerifier
import gr.myrights.domain.*
import gr.myrights.inference.DeterministicFallbackEngine
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class LetterLanguageTest {
    private val sample = CaseRecord("sample", "Synthetic", "Only my words", "test", "test", "sample",
        createdAtIso = "2026-01-02T00:00:00Z", updatedAtIso = "2026-01-02T00:00:00Z")

    @Test fun bookingAndFlightNumbersCannotReplaceEachOtherOrOverrideMyEdits() {
        val catalog = CatalogVerifier.json.decodeFromString<CatalogPackage>(File("src/main/assets/catalog.json").readText())
        val flight = catalog.templates.single { it.id == "tpl_hcaa_eu261_escalation" }
        val booking = catalog.templates.single { it.id == "tpl_flight_eu261" }
        val record = sample.copy(facts = mapOf(
            "booking_ref" to UserFact("booking_ref", "MY-BOOKING"),
            "flight_number" to UserFact("flight_number", "INFERRED", FactProvenance.AI_EXTRACTED_UNCONFIRMED),
            "order_ref" to UserFact("order_ref", "OLD-FIELD")
        ))
        assertTrue("MY-BOOKING" in initialLetter(record, booking, "el"))
        val text = initialLetter(record, flight, "el")
        assertTrue("[ΑΡΙΘΜΟΣ ΠΤΗΣΗΣ]" in text)
        assertFalse("MY-BOOKING" in text || "INFERRED" in text || "OLD-FIELD" in text)
        val mismatch = record.copy(facts = mapOf("flight_number" to UserFact("booking_ref", "MISMATCH")))
        assertFalse("MISMATCH" in initialLetter(mismatch, flight, "en"))
        assertEquals("My edit", initialLetter(record.copy(savedDraft = "My edit"), flight, "tr"))
        assertEquals(record.description, initialLetter(record, null, "el"))
        assertEquals(record.description, initialLetter(record, flight, "ro") { it.replace("flight_number", "booking_ref") })
        assertEquals(record.description, initialLetter(record, flight, "sr") { it + "{{sender_name}}" })
    }

    @Test fun everyShippedLetterKeepsItsFieldsAndRendersWithoutUnfilledMarkers() {
        val assets = File("src/main/assets")
        val json = CatalogVerifier.json
        val catalog = json.decodeFromString<CatalogPackage>(File(assets, "catalog.json").readText())
        val engine = DeterministicFallbackEngine()
        val field = DraftField.placeholder
        fun keys(body: String) = field.findAll(body).map { it.groupValues[1] }.sorted().toList()
        val packs = Translations.languages.associateWith {
            json.decodeFromString<Map<String, String>>(File(assets, "languages/$it.json").readText())
        }
        assertTrue(catalog.templates.isNotEmpty())
        for (template in catalog.templates) {
            val fields = checkNotNull(template.validatedFields()) { template.id }
            val reference = keys(template.bodyEl)
            assertTrue(template.id, reference.containsAll(template.requiredFacts))
            val bodies = mapOf("el" to template.bodyEl, "en" to template.bodyEn) + packs.mapValues { (_, pack) ->
                translatedLines(template.bodyEn) { line ->
                    if (line.isBlank() || field.matches(line)) line else pack.getValue(line)
                }
            }
            val values = reference.associateWith { "⟨$it⟩" }
            for ((language, body) in bodies) {
                val label = "$language / " + template.id
                assertEquals(label, reference, keys(body))
                val prompted = initialLetter(sample, template, language) { packs[language]?.get(it) ?: it }
                for (fieldKey in fields) {
                    val marker = DraftFields.prompt(fieldKey, language) ?: continue
                    assertTrue("$label / $fieldKey", marker in prompted)
                    assertFalse("$label / $fieldKey", DraftFields.readyForEmail(prompted))
                }
                val filled = engine.draftFromTemplate(body, values)
                assertFalse(label, "{{" in filled || "}}" in filled)
                assertTrue(label, DraftFields.readyForEmail(filled))
                for ((key, value) in values) {
                    assertTrue(label, value in filled)
                    val incomplete = engine.draftFromTemplate(body, values - key)
                    assertFalse("$label / $key", DraftFields.readyForEmail(incomplete))
                }
            }
        }
    }
}

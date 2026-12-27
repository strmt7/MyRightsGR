package gr.myrights.app.ui

import gr.myrights.adapters.DraftFields
import gr.myrights.app.data.CatalogVerifier
import gr.myrights.domain.CatalogPackage
import gr.myrights.inference.DeterministicFallbackEngine
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class LetterLanguageTest {
    @Test fun everyShippedLetterKeepsItsFieldsAndRendersWithoutUnfilledMarkers() {
        val assets = File("src/main/assets")
        val json = CatalogVerifier.json
        val catalog = json.decodeFromString<CatalogPackage>(File(assets, "catalog.json").readText())
        val engine = DeterministicFallbackEngine()
        val field = Regex("""\{\{([a-z_]+)}}""")
        fun keys(body: String) = field.findAll(body).map { it.groupValues[1] }.sorted().toList()
        val packs = Translations.languages.associateWith {
            json.decodeFromString<Map<String, String>>(File(assets, "languages/$it.json").readText())
        }
        assertTrue(catalog.templates.isNotEmpty())
        for (template in catalog.templates) {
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

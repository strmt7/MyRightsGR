package gr.myrights.retrieval

import gr.myrights.domain.CatalogPackage
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class LocalRetrievalTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun loadRealCatalog(): CatalogPackage {
        val file = listOf(
            File("../../apps/android/app/src/main/assets/catalog.json"),
            File("apps/android/app/src/main/assets/catalog.json")
        ).first { it.exists() }
        return json.decodeFromString(CatalogPackage.serializer(), file.readText())
    }

    @Test
    fun detectsEmergencyInGreekEnglishAndGreeklish() {
        assertTrue(EmergencyDetector.isEmergency("Υπάρχει άμεσος κίνδυνος και απειλή"))
        assertTrue(EmergencyDetector.isEmergency("Emergency fire in building"))
        assertTrue(EmergencyDetector.isEmergency("epeigon kindynos 112"))
        assertFalse(EmergencyDetector.isEmergency("Θέλω επιστροφή χρημάτων από eshop"))
    }

    @Test
    fun greeklishQueryRetrievesCorrectProcedure() {
        val retriever = LocalBm25Retriever(loadRealCatalog())
        val scores = retriever.search("ypanaxorisi 14 meres eshop")
        assertTrue(scores.containsKey("proc_consumer_withdrawal_14d"))

        val courierScores = retriever.search("dema courier xameno")
        assertTrue(courierScores.containsKey("proc_courier_company_step1"))
    }

    @Test
    fun rrfCombinesRankingsMonotonically() {
        val retriever = LocalBm25Retriever(loadRealCatalog())
        val fused = retriever.reciprocalRankFusion(
            listOf(
                listOf("a", "b", "c"),
                listOf("b", "a", "d")
            )
        )
        assertEquals(fused["a"], fused["b"])
        assertTrue((fused["a"] ?: 0.0) > (fused["c"] ?: 0.0))
    }

    @Test fun warningWorksAcrossAccentsGreeklishAndCase() {
        for (text in listOf("ΚΙΝΔΥΝΟΣ", "κίνδυνος", "κίνδυνοσ", "κινδυνεύω", "ΚΊΝΔΥΝΟΣ",
            "πνίγομαι", "με απειλεί", "kindinos", "kindynevo", "fotia", "112", "καλώ το 112",
            "call 166", "someone is assaulting me")) {
            assertTrue(text, EmergencyDetector.isEmergency(text))
        }
        for (text in listOf("100 €", "€112", "199 ευρώ", "166 EUR", "bill 100", "112 ημέρες",
            "χρέωση 100,00", "άμεσος έλεγχος λογαριασμού", "firewall", "kindynosfoo")) {
            assertFalse(text, EmergencyDetector.isEmergency(text))
        }
    }

    @Test fun wordAliasesAreBoundedAndFolded() {
        assertEquals("λογαριασμοσ", GreekTextNormalizer.tokenize("logariasmos").last())
        assertFalse("νερο" in GreekTextNormalizer.tokenize("generous"))
        val entry = GreekTextNormalizer.normalize("Τράπεζα της Ελλάδος")
        assertTrue(GreekTextNormalizer.matchesDirectory(entry, listOf("trapeza", "ελλαδοσ")))
        assertFalse(GreekTextNormalizer.matchesDirectory(entry, listOf("trapeza", "νερο")))
    }

    @Test fun equivalentInputsDoNotMultiplyEvidence() {
        val retriever = LocalBm25Retriever(loadRealCatalog())
        val expected = retriever.search("νερό")
        assertTrue(expected.containsKey("proc_water_utility_raaey"))
        for (text in listOf("ΝΕΡΟΎ", "νερο\u0301", "nerou", "nero νερό nerou νερού")) {
            assertEquals(text, expected, retriever.search(text))
        }
        for (text in listOf("generous", "neroufoo", "cardinal", "my personal database", "It doesn't work")) {
            assertTrue(text, retriever.search(text).isEmpty())
        }
    }

    @Test fun contextSeparatesAmbiguousTermsWithoutCreatingRules() {
        val catalog = loadRealCatalog()
        val retriever = LocalBm25Retriever(catalog)
        assertTrue(retriever.search("package").isEmpty())
        assertTrue(retriever.search("package lost").keys.all { it.contains("courier") })
        assertTrue(retriever.search("package lost").containsKey("proc_courier_company_step1"))
        assertTrue(retriever.search("holiday package").containsKey("proc_tour_info"))
        assertTrue(retriever.search("διακοπές ρεύματος").containsKey("proc_energy_provider_step1"))
        assertFalse(retriever.search("διακοπές ρεύματος").containsKey("proc_tour_info"))
        assertTrue(retriever.search("personal data").containsKey("proc_gdpr_dsr_controller"))
        assertTrue(retriever.search("data").isEmpty())
        assertTrue(retriever.search("data breach").containsKey("proc_dpa_complaint"))
        assertTrue(retriever.search("Έγινε αυτόματη ανανέωση χωρίς να το ζητήσω").containsKey("proc_terms_renew"))
        val pricing = retriever.search("Παραπλανητική προσφορά και υπερχρέωση σε σούπερ μάρκετ")
        assertTrue(pricing.containsKey("proc_mykataggelies_supervisory"))
        assertFalse(pricing.containsKey("proc_efet_food_safety"))
        val withoutWater = catalog.copy(procedures = catalog.procedures.filterNot { it.id == "proc_water_utility_raaey" })
        assertTrue(LocalBm25Retriever(withoutWater).search("nerou").isEmpty())
    }
}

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
}

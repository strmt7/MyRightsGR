package gr.myrights.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import gr.myrights.app.ui.PhoneModel
import gr.myrights.app.ui.sectors
import gr.myrights.app.ui.LocalModels
import gr.myrights.app.ui.ModelPack
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModelDeviceTest {
    @Test fun memoryPressureAlwaysRetainsTheGuidedFallback() {
        val full = 12_000_000_000L
        fun tiers(total: Long = full, free: Long = full, low: Boolean = false, supported: Boolean = true) =
            LocalModels.candidates(total, free, 300_000_000L, low, supported)
        assertTrue(tiers(low = true).isEmpty())
        assertTrue(tiers(supported = false).isEmpty())
        assertTrue(tiers(free = 1_000_000_000L).isEmpty())
        assertEquals(listOf(ModelPack.Qwen), tiers(total = 3_000_000_000L, free = 1_500_000_000L))
        assertFalse(ModelPack.GemmaLarge in tiers(total = 8_000_000_000L))
        assertEquals(ModelPack.entries.toList(), tiers())

        // The standard suite never loads weights. Run only on an isolated QA installation.
        if (InstrumentationRegistry.getArguments().getString("syntheticModelTrial") != "true") return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".debug"))
        check(PhoneModel.weightsAvailable(context)) { "No eligible local model" }
        val holdout = InstrumentationRegistry.getArguments().getString("secondSet") == "true"
        val examples = evaluation(holdout)
        val started = android.os.SystemClock.elapsedRealtime()
        val results = runBlocking {
            checkNotNull(PhoneModel.classify(context, examples.map { it.text }, sectors))
        }
        val elapsed = android.os.SystemClock.elapsedRealtime() - started
        score(if (holdout) "weights-holdout" else "weights", examples, results)
        android.util.Log.i("SyntheticTopics", "batchMs=$elapsed")
    }

    @Test fun supervisedModelUsesSeparateExamplesAndKeepsEmergencyRoutingIndependent() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val rows = context.assets.open("topic-training.txt").bufferedReader().use { it.readLines() }
        val phrases = rows.flatMap { it.split('|').drop(2) }.map { gr.myrights.retrieval.GreekTextNormalizer.normalize(it) }
        assertEquals(phrases.size, phrases.distinct().size)
        assertEquals(sectors.map { it.key }.sorted(), rows.map { it.substringBefore('|') }.distinct().sorted())
        val examples = evaluation()
        assertTrue(examples.none { gr.myrights.retrieval.GreekTextNormalizer.normalize(it.text) in phrases })
        val results = runBlocking {
            for (message in listOf("", "κινδυνεύω τώρα στο τρένο", "fire emergency at the hospital", "valitsa ".repeat(80))) {
                assertNull(PhoneModel.topic(context, listOf(message), sectors))
            }
            examples.map { PhoneModel.topic(context, listOf(it.text), sectors) }
        }
        score("trained", examples, results)
        assertTrue(examples.zip(results).none { (example, key) -> key != null && key != example.expected })
        val other = evaluation(holdout = true)
        val seen = (phrases + examples.map { gr.myrights.retrieval.GreekTextNormalizer.normalize(it.text) }).toSet()
        assertTrue(other.none { gr.myrights.retrieval.GreekTextNormalizer.normalize(it.text) in seen })
        val second = runBlocking { other.map { PhoneModel.topic(context, listOf(it.text), sectors) } }
        score("holdout", other, second)
    }

    @Test fun measureWordingChangesAndVerifyMenuOrderDoesNotInfluenceTheModel() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val samples = evaluation() + evaluation(holdout = true)
        val reversed = sectors.reversed()
        val random = kotlin.random.Random(472)
        runBlocking {
            var changed = 0
            var lost = 0
            var added = 0
            var wrong = 0
            var swapped = 0
            for (sample in samples) {
                val text = sample.text
                val result = PhoneModel.topic(context, listOf(text), sectors)
                // No retrieval from earlier conversations, guessed facts or hidden labels.
                val noisy = "…  " + text.uppercase().replace(" ", "   ") + "?!"
                assertEquals(result, PhoneModel.topic(context, listOf("earlier", noisy), reversed))
                assertNull(PhoneModel.topic(context, listOf(text), sectors.filterNot { it.key == result }))
                val words = text.split(' ')
                val longest = words.maxBy { it.length }
                val typo = text.replaceFirst(longest, longest.removeRange(longest.length / 2, longest.length / 2 + 1))
                val prefix = when (sample.language) {
                    "el" -> "Θα ήθελα να ρωτήσω κάτι. "
                    "en" -> "Could you help me with this? "
                    else -> "Na rotiso kati? "
                }
                // These are measurements, not required labels. Missing or
                // misspelled words can remove decisive evidence.
                for (variant in listOf(prefix + text, typo, words.shuffled(random).drop(1).joinToString(" "))) {
                    val next = PhoneModel.topic(context, listOf(variant), sectors)
                    assertTrue(next == null || sectors.any { it.key == next })
                    if (next != result) {
                        changed++
                        if (next == null) lost++ else if (result == null) added++ else swapped++
                    }
                    if (next != null && next != sample.expected) wrong++
                }
            }
            android.util.Log.i("SyntheticTopics", "variations=${samples.size * 3} changed=$changed " +
                "lost=$lost added=$added swapped=$swapped differentFromOriginalLabel=$wrong")
        }
    }

    private data class Example(val expected: String?, val language: String, val text: String)

    private fun evaluation(holdout: Boolean = false): List<Example> {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        return assets.open(if (holdout) "topic-holdout.txt" else "topic-evaluation.txt").bufferedReader().useLines { lines ->
            lines.flatMap { row ->
                val fields = row.split('|')
                require(fields.size == 4)
                val label = fields.first().takeUnless { it == "-" }
                listOf("el", "greeklish", "en").mapIndexed { i, lang -> Example(label, lang, fields[i + 1]) }
            }.toList()
        }
    }

    private fun score(name: String, examples: List<Example>, results: List<String?>) {
        assertEquals(examples.size, results.size)
        val valid = sectors.map { it.key }.toSet()
        assertTrue(results.all { it == null || it in valid })
        examples.zip(results).groupBy { it.first.language }.forEach { (lang, rows) ->
            val known = rows.filter { it.first.expected != null }
            assertEquals(valid, known.map { it.first.expected }.toSet())
            val correct = known.count { it.first.expected == it.second }
            val missed = known.count { it.second == null }
            val wrong = known.size - correct - missed
            val falseAlarms = rows.count { it.first.expected == null && it.second != null }
            // Apply the same sanity check to both sets. Report coverage and
            // errors independently. These counts do not certify release quality.
            if (name == "trained" || name == "holdout") {
                assertTrue("Wrong suggestions outnumber correct ones or no correct answers", correct > wrong)
                assertEquals("Unrelated question received a topic", 0, falseAlarms)
            }
            android.util.Log.i("SyntheticTopics",
                "$name $lang correct=$correct abstained=$missed wrong=$wrong unrelatedHits=$falseAlarms")
        }
    }
}

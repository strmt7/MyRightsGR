package gr.myrights.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import gr.myrights.app.ui.PhoneModel
import gr.myrights.app.ui.sectors
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModelDeviceTest {
    @Test fun memoryPressureAlwaysRetainsTheGuidedFallback() {
        val full = 8_000_000_000L
        fun tiers(total: Long = full, free: Long = full, low: Boolean = false, supported: Boolean = true) =
            PhoneModel.candidates(total, free, 300_000_000L, low, supported)
        assertTrue(tiers(low = true).isEmpty())
        assertTrue(tiers(supported = false).isEmpty())
        assertTrue(tiers(free = 1_000_000_000L).isEmpty())
        assertEquals(listOf(PhoneModel.Model.Qwen), tiers(total = 3_000_000_000L, free = 1_500_000_000L))
        assertEquals(PhoneModel.Model.entries.toList(), tiers())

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
        val phrases = rows.flatMap { it.split('|').drop(1) }.map { gr.myrights.retrieval.GreekTextNormalizer.normalize(it) }
        assertEquals(phrases.size, phrases.distinct().size)
        assertEquals(sectors.map { it.key }.sorted(), rows.map { it.substringBefore('|') }.sorted())
        val examples = evaluation()
        assertTrue(examples.none { gr.myrights.retrieval.GreekTextNormalizer.normalize(it.text) in phrases })
        val results = runBlocking {
            for (message in listOf("", "κινδυνεύω τώρα στο τρένο", "fire emergency at the hospital", "valitsa ".repeat(80))) {
                assertNull(PhoneModel.topic(context, listOf(message), sectors))
            }
            examples.map { PhoneModel.topic(context, listOf(it.text), sectors) }
        }
        score("trained", examples, results)
        assertTrue(examples.zip(results).none { it.first.expected == null && it.second != null })
        val other = evaluation(holdout = true)
        val seen = (phrases + examples.map { gr.myrights.retrieval.GreekTextNormalizer.normalize(it.text) }).toSet()
        assertTrue(other.none { gr.myrights.retrieval.GreekTextNormalizer.normalize(it.text) in seen })
        val second = runBlocking { other.map { PhoneModel.topic(context, listOf(it.text), sectors) } }
        score("holdout", other, second)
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
            if (name == "trained") {
                assertTrue("Correct topic coverage slipped", correct >= 14)
                assertTrue("Too many wrong suggestions", wrong == 0)
            }
            android.util.Log.i("SyntheticTopics",
                "$name $lang correct=$correct abstained=$missed wrong=$wrong unrelatedHits=$falseAlarms")
        }
    }
}

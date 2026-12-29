package gr.myrights.app.ui

import gr.myrights.retrieval.GreekTextNormalizer
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** Synthetic classes deliberately unrelated to the app vocabulary or evaluation sets. */
class TopicClassifierPropertiesTest {
    @Test fun trainingAndIndependentSamplesCoverEveryTopicWithoutSharingPhrases() {
        val expected = sectors.map { it.key }.toSet()
        val seen = mutableSetOf<String>()
        fun addSample(phrase: String) {
            val text = GreekTextNormalizer.normalize(phrase)
            assertTrue(phrase, text.isNotBlank() && seen.add(text))
        }

        val training = File("src/debug/assets/topic-training.txt").readLines().map { it.split('|') }
        val languages = setOf("el", "el-Latn", "en")
        assertEquals(languages, training.map { it[1] }.toSet())
        for (language in languages) {
            assertEquals(language, expected, training.filter { it[1] == language }.map { it.first() }.toSet())
        }
        training.forEach { row ->
            assertTrue(row.size > 2)
            row.drop(2).forEach(::addSample)
        }
        for (sample in listOf("evaluation", "holdout")) {
            val rows = File("src/androidTest/assets/topic-$sample.txt").readLines().map { it.split('|') }
            assertEquals(sample, expected + "-", rows.map { it.first() }.toSet())
            rows.forEach { row ->
                assertEquals(4, row.size)
                row.drop(1).forEach(::addSample)
            }
        }
    }

    private val random = Random(52347)
    private fun word(alphabet: String) = buildString {
        repeat(11) { append(alphabet.random(random)) }
    }

    @Test fun unseenLabelsAndUnevenLanguageCoverageAreIndependentOfRecordOrder() {
        val alphabets = listOf("abcdefghijklmnpqrstuvwxyz", "αβγδεζηθικλμνξοπρστυφχψω", "абвгдежзиклмнопрстуфхцчш")
        repeat(12) {
            val rows = mutableListOf<String>()
            val probes = mutableListOf<Pair<String, String>>()
            repeat(random.nextInt(2, 14)) { label ->
                val key = "category_$label"
                for ((variant, alphabet) in alphabets.shuffled(random).take(random.nextInt(1, 4)).withIndex()) {
                    val anchor = word(alphabet)
                    val context = word(alphabet)
                    val examples = List(random.nextInt(1, 6)) { anchor + " " + word(alphabet) }
                    rows.add(listOf(key, "script_$variant", "$anchor $context").joinToString("|"))
                    rows.add(listOf(key, "script_$variant", examples.joinToString("|")).joinToString("|"))
                    probes.add(key to "$context $anchor")
                }
            }
            val model = TopicClassifier.train(rows)
            val shuffled = TopicClassifier.train((rows + rows.random(random)).shuffled(random))
            for ((key, input) in probes) {
                val words = input.split(' ')
                val variants = listOf(input, "  " + input.uppercase() + "?!", words.reversed().joinToString("  "),
                    words.joinToString("…"), "$input $input")
                for (variant in variants) {
                    assertEquals(key, model.suggest(variant))
                    assertEquals(key, shuffled.suggest(variant))
                }
            }
        }
    }

    @Test fun noDecisionFromMissingEvidenceTiesOrUrgentPrompts() {
        repeat(80) {
            val first = word("abcdefghijk")
            val second = word("mnopqrstuvwxyz")
            val records = listOf("left|a|$first", "right|b|$second")
            val model = TopicClassifier.train(records.shuffled(random))
            assertEquals("left", model.suggest(first))
            assertEquals("right", model.suggest(second))
            for (uncertain in listOf("", "…", " ; ?? ", "$first $second", "$second $first",
                    "κινδυνεύω $first", "fire emergency $second", word("ζηθικλμνξοπρστυφ"))) {
                assertNull(model.suggest(uncertain))
            }
        }
    }

    @Test fun examplesFromAnotherScriptCanBeAddedWithoutRelabellingTheOthers() {
        val base = listOf("east|el|θάλασσα", "west|el|βουνό")
        val extended = TopicClassifier.train(base + "east|sr|море")
        assertNull(TopicClassifier.train(base).suggest("море"))
        assertEquals("east", extended.suggest("моРе"))
        assertEquals("east", extended.suggest("ΘΑΛΑΣΣΑ"))
        assertEquals("west", extended.suggest("βουνο"))
    }

    @Test fun incompleteTrainingIsRejectedBeforePrediction() {
        for (invalid in listOf("other", "|el|word", "other||word", "other|en|", "other|en|!!!")) {
            assertThrows(IllegalArgumentException::class.java) {
                TopicClassifier.train(listOf("alpha|en|first", "beta|en|second", invalid))
            }
        }
        assertThrows(IllegalArgumentException::class.java) { TopicClassifier.train(listOf("only|a|alone")) }
    }
}

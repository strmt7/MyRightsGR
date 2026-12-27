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
        check(PhoneModel.available(context)) { "No eligible local model" }
        val examples = listOf(
            "Δεν μου έφεραν το δέμα" to "courier",
            "exasa ti valitsa mou stin ptisi" to "flight",
            "My employer has withheld my wages" to "labour",
            "Η τράπεζα με χρέωσε δύο φορές" to "banking",
            "mou ekopsan to revma" to "energy",
            "The ferry was cancelled" to "ferry"
        )
        for ((i, example) in examples.withIndex()) {
            val start = android.os.SystemClock.elapsedRealtime()
            val key = runBlocking { PhoneModel.topic(context, listOf(example.first), sectors) }
            val elapsed = android.os.SystemClock.elapsedRealtime() - start
            assertTrue(key == null || sectors.any { it.key == key })
            android.util.Log.i("SyntheticTopics", "sample=$i key=$key match=${key == example.second} ms=$elapsed")
        }
    }
}

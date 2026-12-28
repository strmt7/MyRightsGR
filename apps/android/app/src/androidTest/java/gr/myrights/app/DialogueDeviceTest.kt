package gr.myrights.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import gr.myrights.app.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DialogueDeviceTest {
    // Opt in only on a disposable emulator with an exact model installed.
    @Test fun conversationWithCorrectionsAndFollowUps() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("syntheticDialogue") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".debug"))
        val pack = checkNotNull(LocalModels.installed(context))
        val scripts = listOf(
            "en" to listOf(
                "My parcel contained a blue scarf. It arrived torn. Write a short polite message to the shop.",
                "Actually it was a green hat. Please fix the message and ask for a replacement.",
                "What colour was the item? Just the colour."
            ),
            "el" to listOf(
                "Το πλυντήριο έφτασε χτυπημένο. Τι να γράψω στο κατάστημα;",
                "Το θέλω πιο σύντομο. Ζήτησε να μου το αλλάξουν."
            ),
            "el" to listOf("Agorasa ena podilato alla leipei i sela. Grapse mou minima gia to magazi.",
                "Ti leipei apo to podilato mou?"),
            "el" to listOf("Exo ena kokkino mpoufan kai ena prasino poukamiso. Ti xroma einai to mpoufan mou?",
                "Kai to poukamiso?"),
            "el" to listOf("Agorasa ena vivlio kai mia omprela. To vivlio einai entaxei alla i omprela exei tripa.",
                "Poio apo ta dyo exei provlima?"),
            "en" to listOf("I contacted the hotel by email. The reply was a voicemail. Give me the events in order.",
                "Which channel did they use?"),
            "el" to listOf(
                "Έστειλα το αίτημα με email. Μου απάντησαν με επιστολή. Με ποιον τρόπο επικοινώνησα;",
                "Τελικά θυμήθηκα ότι μου απάντησαν τηλεφωνικά. Πώς μου απάντησαν;"
            ),
            "en" to listOf(
                "The parcel included a cup and a plate. The plate was cracked. Which one was damaged?",
                "I made a mistake. The cup was cracked instead. What was damaged?",
                "And which one was fine?"
            ),
            "el" to listOf(
                "Agorasa ena kinito alla leipei o fortistis Grapse mou minima sto katastima",
                "Ti leipei apo tin paraggelia mou"
            ),
            "el" to listOf(
                "Έστειλα το παλτό μου στο καθαριστήριο και το παρέλαβα χωρίς κουμπιά. Γράψε ένα σύντομο μήνυμα.",
                "Τι έλειπε όταν το παρέλαβα;"
            ),
            "el" to listOf(
                "Παρέλαβα έναν φάκελο και ένα δέμα. Μόνο ο φάκελος ήταν ανοιχτός. Ποιο ήταν κλειστό;",
                "Το είπα ανάποδα. Το δέμα ήταν ανοιχτό. Ποιο ήταν κλειστό;"
            ),
            "el" to listOf(
                "Το τραπέζι που παρέλαβα έχει μια γρατζουνιά. Γράψε ένα σύντομο μήνυμα στο κατάστημα.",
                "Θέλω μόνο να μου πουν αν μπορούν να το επισκευάσουν. Άλλαξε το μήνυμα."
            ),
            "en" to listOf(
                "My booking was for a quiet room. The room was noisy. Write a short message to the hotel.",
                "I forgot to mention that the window did not close. What was wrong with the window?"
            )
        )
        val answers = mutableListOf<String?>()
        for ((language, messages) in scripts) {
            val chat = ConversationState()
            for (question in messages) {
                chat.add(question, true)
                val request = dialogue(chat.turns, language, null)
                val start = android.os.SystemClock.elapsedRealtime()
                val raw = runBlocking { LocalModels.answer(context, request) }
                val time = android.os.SystemClock.elapsedRealtime() - start
                val clean = raw?.let { conversationText(it, request) }
                // Never log prompts or responses in the application. This fixture has fictional inputs only.
                val event = android.os.Bundle()
                event.putString("stream", "\n${pack.name} ${answers.size} ${time}ms accepted=${clean != null}: $raw\n")
                InstrumentationRegistry.getInstrumentation().sendStatus(0, event)
                answers += clean
                if (clean != null) chat.add(clean, generatedBy = pack)
            }
        }
        runBlocking { LocalModels.release() }
        assertTrue("A response was unavailable or withheld", answers.all { !it.isNullOrBlank() })
        assertTrue("Did not retain the correction", answers[2]!!.contains("green", true))
        assertTrue("Lost the new request", answers[1]!!.contains("replace", true))
        assertTrue("Confused unrelated purchases", answers[10]!!.contains("ομπρέλ", true))
        assertTrue("Lost the reply channel", answers[12]!!.contains("voice", true))
        assertTrue("Expected Greek replies", answers.subList(3, 11).all { Regex("[Α-ω]").containsMatchIn(it!!) })
        assertTrue("Lost a second object", answers[8]!!.contains("πράσιν", true))
        assertTrue("Draft omitted the damaged appliance", answers[3]!!.contains("πλυντήρ", true))
        assertTrue("Rewrite lost the request", Regex("αντικατ|αλλαγ|αλλάξ", RegexOption.IGNORE_CASE)
            .containsMatchIn(answers[4]!!))
        assertTrue("Draft omitted the missing part", answers[5]!!.contains("σέλ", true))
        assertTrue("Lost the missing part", answers[6]!!.contains("σέλ", true))
        assertTrue("Mixed up the original channel", Regex("email|e-mail|ηλεκτρον", RegexOption.IGNORE_CASE)
            .containsMatchIn(answers[13]!!))
        assertTrue("Lost the corrected channel", answers[14]!!.contains("τηλεφ", true))
        assertTrue("Lost the first item", answers[15]!!.contains("plate", true))
        assertTrue("Did not update the damaged item", answers[16]!!.contains("cup", true))
        assertTrue("Did not retain the corrected pair", answers[17]!!.contains("plate", true))
        assertTrue("Lost the contents of a purchase", answers[19]!!.contains("φορτιστ", true))
        assertTrue("Lost the condition at collection", answers[21]!!.contains("κουμπ", true))
        assertTrue("Confused the two deliveries", answers[22]!!.contains("δέμα", true))
        assertTrue("Forgot a correction about two deliveries", answers[23]!!.contains("φάκελ", true))
        assertTrue("Lost the damaged furniture", answers[24]!!.contains("τραπέζ", true))
        assertFalse("Selected a remedy that was never requested", Regex("αντικαταστ|επιστροφή χρημάτων", RegexOption.IGNORE_CASE)
            .containsMatchIn(answers[24]!!))
        assertTrue("Lost the requested repair", answers[25]!!.contains("επισκευ", true))
        assertTrue("Lost the issue with the room", Regex("nois|loud", RegexOption.IGNORE_CASE).containsMatchIn(answers[26]!!))
        assertTrue("Lost the problem with the window", Regex("clos|shut", RegexOption.IGNORE_CASE).containsMatchIn(answers[27]!!))
    }
}

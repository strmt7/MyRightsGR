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
                "Which channel did they use?")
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
        assertTrue("Lost the missing part", answers[6]!!.contains("σέλ", true))
    }
}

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
        val answers = exercise(scripts)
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
        assertFalse("Answered as the customer", answers[21]!!.contains("παρέλαβα", true))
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

    @Test fun countsUseCorrectionsAndRequireBothQuantities() {
        val answers = exercise(listOf(
            "el" to listOf(
                "Eixa paraggeilei dyo karekles kai irthe mono mia. Grapse ena syntomo minima sto katastima.",
                "Lathos. Eixa paraggeilei treis kai irthan dyo. Grapse to se proto eniko.",
                "Poses karekles mou leipoun telika?",
                "Did I mention how much I paid for them? Please reply in English."
            ),
            "el" to listOf("Παρήγγειλα οκτώ βιβλία και παρέλαβα πέντε. Πόσα βιβλία λείπουν;"),
            "en" to listOf("I ordered six glasses and received two. How many are missing?"),
            "el" to listOf("Παρέλαβα μέρος της παραγγελίας μου. Πόσα τεμάχια λείπουν;"),
            "el" to listOf("Περίμενα επτά φακέλους. Μου έφεραν μόνο μερικούς. Πόσοι λείπουν;")
        ))
        fun normalized(i: Int) = gr.myrights.retrieval.GreekTextNormalizer.normalize(answers[i]!!)
        assertTrue(Regex("""\b(?:μια|μιασ)\b""").containsMatchIn(normalized(2)))
        assertTrue(Regex("""\b(?:no|not|didn)\b""").containsMatchIn(normalized(3)))
        assertFalse("λειπουν μια" in normalized(2))
        assertTrue("τρια" in normalized(4))
        assertTrue("four" in normalized(5))
        assertTrue("ποσα" in normalized(6) && "παραδεκτ" !in normalized(6))
        assertTrue("ποσ" in normalized(7) && "περιμενατε" !in normalized(7))
        assertFalse("ποσα φακελ" in normalized(7))
        assertFalse("Should ask for the amount received", Regex("""\b(?:ενασ|δυο|τρεισ|τεσσερισ|πεντε|εξι)\b""")
            .containsMatchIn(normalized(7)))
    }

    @Test fun draftSenderAndQuantityCanChangeIndependently() {
        val messages = exercise(listOf(
            "el" to listOf(
                "Eixa paraggeilei dyo karekles kai irthe mono mia. Grapse ena syntomo minima sto katastima.",
                "Lathos. Eixa paraggeilei treis kai irthan dyo. Grapse to se proto eniko."
            ),
            "el" to listOf(
                "Πληρώσαμε για το πρωινό αλλά δεν μας το έφεραν. Γράψε ένα μήνυμα στο ξενοδοχείο σε πρώτο πληθυντικό.",
                "Γράψε το ξανά σε πρώτο ενικό."
            )
        )).map { gr.myrights.retrieval.GreekTextNormalizer.normalize(it!!) }
        val group = Regex("""\b(?:μασ|εμεισ|θα θελαμε|\p{L}+αμε|\p{L}+ουμε)\b""")
        val individual = Regex("""\b(?:μου|εγω|παρηγγειλα|παρελαβα|πληρωσα|ηθελα|ειχα)\b""")
        for (i in listOf(0, 1, 3)) {
            assertFalse("Unexpected group sender at $i", group.containsMatchIn(messages[i]))
            assertTrue("Missing individual sender at $i", individual.containsMatchIn(messages[i]))
        }
        assertTrue(group.containsMatchIn(messages[2]))
        assertTrue("τρεισ" in messages[1] && "δυο" in messages[1] && "καρεκλ" in messages[1])
        assertTrue(messages.drop(2).all { "πρωιν" in it })
    }

    @Test fun correctionsNegationAndMissingFacts() {
        val answers = exercise(listOf(
            "el" to listOf(
                "Μου έστειλαν παπούτσια σε λάθος μέγεθος. Θέλω να ρωτήσω αν μπορώ να τα αλλάξω. Γράψε το μήνυμα.",
                "Κάν’ το πιο σύντομο, χωρίς χαιρετισμό.",
                "Τι μέγεθος είχα παραγγείλει;"
            ),
            "el" to listOf(
                "Δεν υπέγραψα τίποτα. Ζήτησα μόνο πληροφορίες από το γυμναστήριο. Τι έκανα;",
                "Υπέγραψα κάτι;"
            ),
            "el" to listOf(
                "Μου χρέωσαν δύο φορές την ίδια διαδρομή. Γράψε ένα σύντομο μήνυμα για να το ελέγξουν.",
                "Τελικά η δεύτερη χρέωση ακυρώθηκε. Υπάρχει ακόμα διπλή χρέωση;"
            ),
            "en" to listOf(
                "The red suitcase arrived. The black one is missing. Which one am I waiting for?",
                "Did I say which airline I used?"
            ),
            "el" to listOf(
                "Esteila email sto xenodoxeio alla den mou apantisan. Mou apantisan?",
                "Τελικά μόλις μου απάντησαν με μήνυμα. Πώς μου απάντησαν;"
            ),
            "el" to listOf(
                "Μου παρέδωσαν ένα γραφείο χωρίς τις βίδες.",
                "Γράψε τους ένα μήνυμα για να μου στείλουν ό,τι λείπει.",
                "Βγάλε τον χαιρετισμό και κάνε το πιο σύντομο."
            )
        ))
        fun mentions(i: Int, pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(answers[i]!!)
        assertTrue("Lost the exchange request", mentions(0, "αλλαγ|αλλάξ"))
        assertTrue("Lost the size issue", mentions(1, "μέγεθ|νούμερο"))
        assertFalse("Greeting survived its removal", mentions(1, "καλημέρα|καλησπέρα|γεια σας|χαίρετε"))
        assertTrue("Invented an order detail", mentions(2, "δεν|δε |άγνωστ|δίνε|λείπει"))
        assertFalse("Spoke as the customer instead of answering", mentions(2, "είχα παραγγ"))
        assertFalse("Repeated the question", mentions(3, "τι έκανα"))
        assertFalse("Reversed the speaker", mentions(4, "υπέγραψα\\b"))
        assertTrue("Lost the enquiry", mentions(3, "πληροφορ|ενημέρωσ"))
        assertTrue("Reversed a negative", mentions(4, "όχι|δεν υπ[οέ]γρ|τίποτα"))
        assertTrue("Dropped the duplicate charge", mentions(5, "διπλ|δύο|δυο|δεύτερ"))
        assertFalse("Repeated the charge question", mentions(6, "υπάρχει ακόμα διπλή χρέωση[;;?]"))
        assertFalse("Treated a correction as missing information", mentions(6, "δεν αναφέρ|δεν το έχετε"))
        assertTrue("Ignored the cancellation", mentions(6, "όχι|δεν υπάρχει|ακυρώ"))
        assertTrue("Reversed the missing item", mentions(7, "black"))
        assertTrue("Invented a carrier", mentions(8, "no|didn|haven|unknown|unspecified"))
        assertTrue("Misread Greeklish negation", mentions(9, "δεν (σας )?απάντησ|όχι"))
        assertFalse("Spoke as the user", mentions(10, "μου απάντησαν"))
        assertTrue("Missed the new reply", mentions(10, "μήνυμα"))
        assertFalse("Wrote to a merchant without a request", mentions(11, "παρέλαβα|μου παραδώσατε|στείλτε μου"))
        assertTrue("Did not clarify the next step", mentions(11, "[;;?]"))
        assertTrue("Lost the missing parts in the draft", mentions(12, "βίδ"))
        assertTrue("Lost the missing parts in the edit", mentions(13, "βίδ"))
        assertTrue("The requested edit was not shorter", answers[13]!!.length < answers[12]!!.length)
        assertFalse("Ignored the requested change", mentions(13, "καλημέρα|καλησπέρα|γεια σας|χαίρετε"))
    }

    @Test fun verificationExpiresAndCannotFollowAnEqualSizeReplacement() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = java.io.File.createTempFile("model-check", ".bin", context.cacheDir)
        val next = java.io.File.createTempFile("model-replacement", ".bin", context.cacheDir)
        try {
            file.writeText("one")
            val identity = ModelIdentity.read(file)
            if (android.os.Build.VERSION.SDK_INT < 27) {
                assertNull(identity)
                return
            }
            val receipt = VerifiedModel(ModelPack.GemmaLarge, checkNotNull(identity), 100L)
            assertTrue(receipt.matches(ModelIdentity.read(file), 101L))
            assertFalse(receipt.matches(identity, 600_100L))
            assertFalse(receipt.matches(identity, 99L))
            assertFalse(receipt.matches(identity.copy(changedNs = identity.changedNs + 1), 102L))
            next.writeText("two")
            android.system.Os.rename(next.absolutePath, file.absolutePath)
            assertFalse(receipt.matches(ModelIdentity.read(file), 103L))
        } finally {
            file.delete()
            next.delete()
        }
    }

    @Test fun timeColdWarmAndReopenedAssistant() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("syntheticTiming") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".debug"))
        val pack = checkNotNull(LocalModels.installed(context))
        val request = dialogue(listOf(Turn("Παρέλαβα ένα πράσινο ποδήλατο. Τι χρώμα ήταν το ποδήλατο;", mine = true)), "el", null)
        runBlocking {
            LocalModels.release()
            try {
                for (scenario in listOf("cold", "warm", "reopened")) {
                    if (scenario == "reopened") LocalModels.release()
                    val marks = linkedMapOf<String, Long>()
                    if (scenario == "cold" && InstrumentationRegistry.getArguments().getString("syntheticPrepare") == "true") {
                        LocalModels.prepare(context)
                    }
                    val start = android.os.SystemClock.elapsedRealtime()
                    val raw = LocalModels.generate(context, request) {
                        marks[it] = android.os.SystemClock.elapsedRealtime() - start
                        when (it) {
                            "verified" -> assertEquals(AssistantProgress.Checking(99), LocalModels.progress.value)
                            "init" -> assertEquals(AssistantProgress.Loading, LocalModels.progress.value)
                            "prepare" -> assertEquals(AssistantProgress.Reading, LocalModels.progress.value)
                            "first" -> assertEquals(AssistantProgress.Writing, LocalModels.progress.value)
                        }
                    }
                    marks["total"] = android.os.SystemClock.elapsedRealtime() - start
                    assertEquals(AssistantProgress.Idle, LocalModels.progress.value)
                    val event = android.os.Bundle()
                    event.putString("stream", "\nTiming ${pack.name} $scenario $marks\n")
                    InstrumentationRegistry.getInstrumentation().sendStatus(0, event)
                    if (scenario == "reopened" && android.os.Build.VERSION.SDK_INT >= 27) {
                        assertTrue("Unexpected reread", "reuse" in marks && "verify" !in marks)
                    }
                    val answer = raw?.let { conversationText(it, request) }
                    assertTrue("Missing colour for $scenario", answer?.contains("πράσιν", true) == true)
                }
            } finally {
                LocalModels.release()
            }
        }
    }

    private fun exercise(scripts: List<Pair<String, List<String>>>): List<String?> {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("syntheticDialogue") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".debug"))
        val pack = checkNotNull(LocalModels.installed(context))
        val answers = mutableListOf<String?>()
        try {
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
                    event.putString("stream", "\n${pack.name} ${answers.size} ${time}ms accepted=${clean != null}: $clean\n")
                    InstrumentationRegistry.getInstrumentation().sendStatus(0, event)
                    answers += clean
                    if (clean != null) chat.add(clean, generatedBy = pack)
                }
            }
        } finally {
            runBlocking { LocalModels.release() }
        }
        assertTrue("A response was unavailable or withheld", answers.all { !it.isNullOrBlank() })
        return answers
    }
}

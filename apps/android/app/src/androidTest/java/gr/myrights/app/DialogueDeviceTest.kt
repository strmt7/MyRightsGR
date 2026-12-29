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
        // A summary that merely names both deliveries did not answer the question.
        for ((i, noun) in listOf(22 to "δεμα", 23 to "φακελ")) {
            val text = gr.myrights.retrieval.GreekTextNormalizer.normalize(answers[i]!!)
            val selects = Regex("""\b(?:ο |το )?$noun\p{L}*(?: (?:ηταν|ειναι) κλειστ\p{L}*)?$""")
            assertTrue("Did not identify the closed item at $i", selects.containsMatchIn(text) &&
                !Regex("""\b(?:δεν|δε|ουτε)\b""").containsMatchIn(text))
        }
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
        assertFalse("Duplicated the subject", mentions(3, "^σας (ζητήσατε|κάνατε)"))
        assertFalse("Reversed the speaker", mentions(4, "υπέγραψα\\b"))
        assertTrue("Lost the enquiry", mentions(3, "πληροφορ|ενημέρωσ"))
        assertTrue("Reversed a negative", mentions(4, "όχι|δεν υπ[οέ]γρ|τίποτα"))
        assertTrue("Dropped the duplicate charge", mentions(5, "διπλ|δύο|δυο|δεύτερ"))
        assertFalse("Repeated the charge question", mentions(6, "υπάρχει ακόμα διπλή χρέωση[;;?]"))
        assertFalse("Treated a correction as missing information", mentions(6, "δεν αναφέρ|δεν το έχετε|δεν (?:έχουμε|έχω|υπάρχουν) πληροφορί|δεν γνωρίζ|άγνωστ"))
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
        assertFalse("Nonexistent adjective", mentions(12, "λείπες") || mentions(13, "λείπες"))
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

    // Controlled experiment only. Never read arbitrary cache files or
    // change the cache. Record the entire cost, including the sequential read.
    private fun readPackedWeights(context: android.content.Context, pack: ModelPack) {
        val cache = AssistantFiles(context.noBackupFilesDir, context.cacheDir).cache
        check(!java.nio.file.Files.isSymbolicLink(cache.toPath()))
        val file = checkNotNull(cache.listFiles()?.singleOrNull {
            it.name.startsWith("assistant.litertlm_") && it.name.endsWith("_${pack.size}.xnnpack_cache") &&
                java.nio.file.Files.isRegularFile(it.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)
        })
        val length = file.length()
        check(length in 1..pack.size)
        val buffer = ByteArray(256 * 1024)
        file.inputStream().use { input ->
            var remaining = length
            while (remaining > 0) {
                val n = input.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                check(n > 0)
                remaining -= n
            }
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
                    if (scenario == "cold" && InstrumentationRegistry.getArguments().getString("syntheticReadAhead") == "true") {
                        LocalModels.prepare(context)
                        marks["checked"] = android.os.SystemClock.elapsedRealtime() - start
                        readPackedWeights(context, pack)
                        marks["prefetched"] = android.os.SystemClock.elapsedRealtime() - start
                    }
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

    @Test fun preciseAnswersToAlternativesAndCorrections() {
        val answers = exercise(listOf(
            "el" to listOf(
                "Δοκίμασα δύο λάμπες, μία λευκή και μία κόκκινη. Μόνο η κόκκινη ανάβει. Ποια δεν ανάβει;",
                "Τελικά το είπα ανάποδα. Ανάβει η λευκή. Ποια δεν λειτουργεί;"
            ),
            "el" to listOf(
                "Το πακέτο είχε ένα βάζο και μια κούπα. Η κούπα ήταν άθικτη, το βάζο είχε μια ρωγμή. Ποιο έσπασε;",
                "Τι χρώμα είχε η κούπα;"
            ),
            "en" to listOf(
                "I tried the desk and the chair. Only the chair was stable. Which one wobbled?",
                "I had that backwards. The desk was stable. Which one wobbled?"
            ),
            "el" to listOf("Agorasa ena galazio poukamiso. Ti xroma exei to poukamiso mou?"),
            "el" to listOf("Πήρα το ποδήλατο και το κράνος. Παρέλαβα μόνο το κράνος. Τι περιμένω ακόμη;"),
            "el" to listOf("Η θήκη ήταν μπλε. Το τηλέφωνο ήταν μαύρο. Τι χρώμα είχε η θήκη;",
                "Λάθος. Η θήκη ήταν κόκκινη. Τι χρώμα είχε το τηλέφωνο;")
        ))
        fun reply(i: Int) = gr.myrights.retrieval.GreekTextNormalizer.normalize(checkNotNull(answers[i]))
        fun tells(i: Int, expected: String, other: String) {
            val text = reply(i)
            assertTrue("No unambiguous selection in reply $i",
                expected in text && (other !in text || text.substringBefore(other).contains(expected)))
        }
        tells(0, "λευκ", "κοκκιν")
        tells(1, "κοκκιν", "λευκ")
        tells(2, "βαζ", "κουπ")
        assertTrue("A crack is the only damage described", "ρωγμ" in reply(2) || "ραγισ" in reply(2))
        assertTrue("Invented an unstated colour", Regex("""δεν |δε |αγνωστ|αδιευκριν|γνωριζ|ανεφερε|αναφερατε""")
            .containsMatchIn(reply(3)))
        tells(4, "desk", "chair")
        tells(5, "chair", "desk")
        assertTrue("Greeklish colour lost or misspelled", "γαλάζιο" in answers[6]!!.lowercase())
        tells(7, "ποδηλατ", "κραν")
        assertFalse("Reversed the answer about the missing item",
            Regex("""\b(?:δεν|δε|ουτε)\s+περιμεν""").containsMatchIn(reply(7)))
        tells(8, "μπλε", "μαυρ")
        tells(9, "μαυρ", "κοκκιν")
    }

    @Test fun messagesPreserveFactsAndRequestedOutcomes() {
        val answers = exercise(listOf(
            "el" to listOf("Αγόρασα ένα ψυγείο και η πόρτα δεν κλείνει. Γράψε ένα μήνυμα στο κατάστημα.",
                "Μην ζητήσεις επιστροφή χρημάτων. Θέλω να ρωτήσω αν μπορούν να στείλουν τεχνικό."),
            "el" to listOf("Στο δωμάτιο δεν λειτουργεί ο κλιματισμός. Γράψε στη ρεσεψιόν να έρθουν να το δουν."),
            "el" to listOf("Μου λείπει το καλώδιο από την οθόνη. Γράψε να μου το στείλουν."),
            "el" to listOf("Η βαλίτσα μου έφτασε χωρίς ρόδα. Θέλω να μάθω πού να το δηλώσω. Γράψε το μήνυμα."),
            "en" to listOf("I ordered a notebook. The cover is torn. Can you write to the shop?",
                "Make it shorter and ask whether they can send me a new cover."),
            "el" to listOf("Έχω ζητήσει αντίγραφο της σύμβασης αλλά δεν το έλαβα. Γράψε ένα ευγενικό μήνυμα για να το ζητήσω ξανά."),
            "el" to listOf("Η λάμπα που παρέλαβα τρεμοπαίζει. Γράψε κάτι σύντομο στον πωλητή.",
                "Χωρίς χαιρετισμό. Ζήτησε να την ελέγξουν.")
        )).map { gr.myrights.retrieval.GreekTextNormalizer.normalize(checkNotNull(it)) }
        val topics = listOf("ψυγει|πορτ", "τεχνικ", "κλιματισ", "καλωδι", "βαλιτσ|ροδα",
            "cover|notebook", "cover", "αντιγραφ", "λαμπ|τρεμοπαι", "ελεγχ|ελεγξ|δειτε")
        topics.forEachIndexed { index, topic ->
            assertTrue("Lost the subject or request in draft $index", Regex(topic).containsMatchIn(answers[index]))
        }
        for (index in listOf(3, 7)) {
            assertTrue("Omitted the explicit request to send something in draft $index",
                Regex("""στειλ|αποστολ|λαβω|λαβουμε|στείλ|αποσταλ|χορηγ""").containsMatchIn(answers[index]))
        }
        assertFalse("Changed an individual sender into a group after an edit",
            Regex("""\b(?:θελαμε|θα θελαμε|θελουμε|ρωτησουμε|αγορασαμε|μασ)\b""").containsMatchIn(answers[1]))
        assertFalse("Invented a remedy", answers.any {
            Regex("""επιστροφ\p{L}* χρηματ|αντικαταστασ|refund""").containsMatchIn(it)
        })
        assertFalse(Regex("""γεια σασ|καλημερα|καλησπερα""").containsMatchIn(answers.last()))
    }

    @Test fun followChangesOutsideShoppingAndKeepRequestsSeparateFromEvents() {
        val replies = exercise(listOf(
            "el" to listOf(
                "Ζήτησα να αλλάξω βάρδια αλλά δεν μου απάντησαν ακόμα. Πήρα απάντηση;",
                "Τελικά μου απάντησαν ότι θα το συζητήσουμε. Μου ενέκριναν την αλλαγή;"
            ),
            "en" to listOf(
                "The landlord suggested an inspection. I haven't agreed to it. Did I agree?",
                "I agreed to a visit, but no time was set. When will the visit take place?"
            ),
            "el" to listOf(
                "Στο διαμέρισμα στάζει η βρύση της κουζίνας. Γράψε μήνυμα στον ιδιοκτήτη για να στείλει υδραυλικό.",
                "Όχι της κουζίνας, του μπάνιου. Διόρθωσε το μήνυμα.",
                "Πού είναι η βρύση που στάζει;"
            ),
            "el" to listOf(
                "Έκλεισα ραντεβού με το δημοτικό ιατρείο. Τελικά το ραντεβού ακυρώθηκε. Έχω ακόμη ραντεβού;",
                "Στη συνέχεια έκλεισα καινούργιο ραντεβού. Σου είπα με ποιον γιατρό;"
            ),
            "en" to listOf(
                "I lost my keys on the train. Write to lost property and ask if anyone has handed them in.",
                "I found my keys, but my bag is missing. Rewrite it for the missing bag instead."
            ),
            "el" to listOf(
                "Mou eipan oti tha mou steiloun email. Den to exo lavei. Elava email?",
                "Το βρήκα στα ανεπιθύμητα. Σε ποιον φάκελο ήταν;"
            )
        )).map { gr.myrights.retrieval.GreekTextNormalizer.normalize(checkNotNull(it)) }
        fun check(index: Int, expected: String, wrong: String? = null) {
            assertTrue("Missing information at $index", Regex(expected).containsMatchIn(replies[index]))
            if (wrong != null) assertFalse("Outdated or invented detail at $index", Regex(wrong).containsMatchIn(replies[index]))
        }
        check(0, "οχι|δεν|ουτε")
        check(1, "συζητ|ακομα|ακομη|αναμον|εκκρεμ|σαφεσ|επιβεβαι|προκυπτ|ξεκαθαρ|γνωριζ|αναφερ", "απερριψ|απορριφ|^δεν (?:σασ )?ενεκριναν (?!ακομ)")
        check(2, "no|haven t|didn t")
        check(3, "no |not|hasn t|isn t|unspecified|unknown")
        check(4, "υδραυλικ")
        check(5, "μπανι", "κουζιν")
        check(6, "μπανι", "κουζιν")
        check(7, "ακυρω|οχι|δεν")
        check(8, "δεν|οχι|αγνωστ|αναφερθηκε ποτε")
        check(9, "keys")
        check(10, "bag", "keys")
        check(11, "οχι|δεν|ουτε")
        check(12, "ανεπιθυμητ|spam", "δεν|αγνωστ|ανεφερ|βρηκα\\b")
    }

    @Test fun draftingAfterAQuestionAboutRightsUsesOnlyTheIncident() {
        val instrument = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("syntheticDialogue") == "true")
        val context = instrument.targetContext
        check(context.packageName.endsWith(".debug"))
        val scripts = listOf(
            listOf("el", "Παρέλαβα ένα σπασμένο βάζο. Τι δικαιώματα έχω;",
                "Γράψε μου ένα σύντομο μήνυμα για το κατάστημα.", "βαζ", "σπασ|εσπα|θρυμματ"),
            listOf("el", "Πλήρωσα δύο φορές τον λογαριασμό. Ποιος νόμος ισχύει;",
                "Γράψε να το ελέγξουν.", "πληρ|χρεω", "δυο|διπλ"),
            listOf("en", "The bus left without stopping. What are my rights?",
                "Write to the company to ask what happened.", "bus", "stop|pass"),
            listOf("el", "Το κινητό δεν φορτίζει. Πού κάνω καταγγελία;",
                "Γράψε πρώτα ένα μήνυμα στον πωλητή.", "κινητ|τηλεφων", "φορτι")
        )
        val problems = mutableListOf<Int>()
        runBlocking {
            try {
                for ((i, script) in scripts.withIndex()) {
                    val (language, account, task, subject, issue) = script
                    val chat = ConversationState()
                    chat.submit(account, guideContext = true)
                    chat.add("Guide choice", id = "guide")
                    chat.submit(task)
                    val request = dialogue(chat.turns, language, null)
                    assertTrue(request.isDraft)
                    val raw = LocalModels.answer(context, request)
                    val response = raw?.let { conversationText(it, request) }
                    val words = gr.myrights.retrieval.GreekTextNormalizer.normalize(response.orEmpty())
                    val valid = Regex(subject).containsMatchIn(words) && Regex(issue).containsMatchIn(words) &&
                        !Regex("""\b(?:legal|rights|article|νομοσ|δικαιωματα|καταγγελια|αρθρο)\b""").containsMatchIn(words)
                    if (!valid) problems.add(i)
                    val event = android.os.Bundle()
                    event.putString("stream", "\nGuide verification $i generated=${raw != null} visible=${response != null} $response\n")
                    instrument.sendStatus(0, event)
                }
            } finally {
                LocalModels.release()
            }
        }
        assertTrue("Review post-guide messages $problems", problems.isEmpty())
    }

    @Test fun draftsAfterCalculationsReflectTheLatestQuantities() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("syntheticDialogue") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".debug"))
        val cases = listOf(
            listOf("Παρήγγειλα έξι φλιτζάνια και παρέλαβα τέσσερα. Πόσα λείπουν;",
                "Λάθος. Παρέλαβα πέντε.", "Γράψε ένα σύντομο μήνυμα στο κατάστημα. Ζήτησε να μου στείλουν ό,τι λείπει."),
            listOf("Παρήγγειλα οκτώ μπαταρίες και παρέλαβα πέντε. Πόσες λείπουν;",
                "Γράψε στο κατάστημα και ζήτησε να μου στείλουν τις υπόλοιπες."),
            listOf("Περιμέναμε πέντε φακέλους και παραλάβαμε τρεις. Πόσοι λείπουν;",
                "Τελικά παραλάβαμε τέσσερις.", "Γράψε ένα ευγενικό μήνυμα και ρώτησε πότε θα φτάσουν οι υπόλοιποι."),
            listOf("Eixa paraggeilei dyo karekles, irthe mono mia. Poses leipoun?",
                "Grapse ena syntomo minima sto katastima."),
            listOf("I ordered eight towels and received two. How many towels are missing?",
                "Actually, I received six.", "Write a short note to the shop asking them to ship the rest."),
            listOf("We ordered five lamps and three arrived. How many are missing?",
                "Please write a friendly message asking what happened without requesting a refund.")
        )
        val expected = listOf("φλιτζαν", "μπαταρι", "φακελ", "καρεκλ", "towel", "lamp")
        val errors = mutableListOf<Int>()
        runBlocking {
            try {
                for ((i, prompts) in cases.withIndex()) {
                    val lang = if (i < 4) "el" else "en"
                    val chat = ConversationState()
                    for (message in prompts.dropLast(1)) {
                        val count = checkNotNull(OrderCounts.respond(chat.turns, message, lang))
                        chat.submit(message)
                        chat.add(count.answer(lang), orderCount = count)
                    }
                    chat.submit(prompts.last())
                    val input = dialogue(chat.turns, lang, null)
                    check(input.isDraft && input.order?.count?.missing != null)
                    val raw = LocalModels.answer(context, input)
                    val clean = raw?.let { conversationText(it, input) }
                    val words = gr.myrights.retrieval.GreekTextNormalizer.normalize(clean.orEmpty())
                    val keepsRequest = when (i) {
                        0, 1 -> "στειλ" in words || "αποστολ" in words
                        2 -> "ποτε" in words && "φακοσ" !in words && "μου" !in words.split(' ')
                        4 -> "ship" in words || "send" in words
                        5 -> "refund" !in words && words.startsWith("we ") && "what happened" in words
                        else -> true
                    }
                    if (expected[i] !in words || "λειπτ" in words || !keepsRequest ||
                        clean.orEmpty().split(checkNotNull(input.order).opening).size != 2) errors.add(i)
                    // Synthetic device fixtures exclusively. Never inspect a live conversation here.
                    InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply {
                        putString("stream", "\nOrder draft $i accepted=${clean != null}: ${clean.orEmpty()}\n")
                    })
                }
                assertTrue("Unexpected or withheld synthetic drafts $errors", errors.isEmpty())
            } finally {
                LocalModels.release()
            }
        }
    }

    @Test fun compareCpuConfigurations() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("syntheticCpu") == "true")
        val instrument = InstrumentationRegistry.getInstrumentation()
        val context = instrument.targetContext
        check(context.packageName.endsWith(".debug"))
        val pack = checkNotNull(LocalModels.installed(context))
        val tasks = listOf(
            dialogue(listOf(Turn("Παρέλαβα έναν μπλε φάκελο. Τι χρώμα είχε ο φάκελος;", true)), "el", null),
            dialogue(listOf(Turn("The lamp was green. The shade was yellow. What colour was the shade?", true)), "en", null),
            dialogue(listOf(Turn("Μου έστειλαν ένα χαλασμένο ραδιόφωνο. Γράψτε ένα απλό μήνυμα στο κατάστημα.", true)), "el", null)
        )
        val expected = listOf("μπλε", "yellow", "ραδιόφων")
        runBlocking {
            try {
                LocalModels.release()
                LocalModels.prepare(context)
                // Warm the device page cache once. Cross over the order and
                // repeat a common warm workload in each independently opened engine.
                checkNotNull(LocalModels.answer(context, tasks.first()))
                val counts = listOf(2, 3, 4, 4, 3, 2, 3, 2, 4)
                for ((trial, threads) in counts.withIndex()) {
                    LocalModels.release()
                    checkNotNull(LocalModels.generate(context, tasks.first(), threads))
                    for ((i, request) in tasks.withIndex()) {
                        val start = android.os.SystemClock.elapsedRealtime()
                        var first = -1L
                        val raw = LocalModels.generate(context, request, threads) {
                            if (it == "first") first = android.os.SystemClock.elapsedRealtime() - start
                        }
                        val total = android.os.SystemClock.elapsedRealtime() - start
                        val reply = checkNotNull(raw?.let { conversationText(it, request) })
                        val memory = android.app.ActivityManager.MemoryInfo()
                        context.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(memory)
                        val event = android.os.Bundle()
                        event.putString("stream", "\nCPU ${pack.name} trial=$trial threads=$threads task=$i " +
                            "first=$first total=$total length=${reply.length} freeMB=${memory.availMem / 1000000}\n")
                        instrument.sendStatus(0, event)
                        assertTrue("Unexpected answer on task $i", first > 0 && reply.contains(expected[i], true))
                    }
                }
            } finally {
                LocalModels.release()
            }
        }
    }

    // New stories split evidence, intentions and corrections over several
    // exchanges. Review the full synthetic replies alongside these checks.
    @Test fun caseContinuityAcrossPendingEventsCorrectionsAndNewTopics() {
        val replies = exercise(listOf(
            "el" to listOf(
                "Μου είπαν στο τηλέφωνο ότι θα διορθώσουν τον λογαριασμό. Δεν έχω δει ακόμη τον καινούργιο. Έγινε η διόρθωση;",
                "Τελικά ήρθε ο νέος λογαριασμός, αλλά η χρέωση παραμένει. Τι έμεινε άλυτο;",
                "Γράψε στην εταιρεία ένα σύντομο μήνυμα για να το ελέγξουν.",
                "Μην αναφέρεις το τηλεφώνημα. Κράτησε μόνο το πρόβλημα με τον νέο λογαριασμό και το αίτημα."
            ),
            "en" to listOf(
                "I reserved a seat by the window. They gave me one on the aisle. Which seat had I asked for?",
                "My mistake. I wanted the aisle and got the window. Which one did I actually get?",
                "Did I say I asked for my money back?",
                "Please write to the operator asking why my seat was changed. I only want an explanation."
            ),
            "el" to listOf(
                "Το ασανσέρ στην πολυκατοικία έχει χαλάσει. Το ανέφερα στον διαχειριστή. Σε ποιον μίλησα;",
                "Άλλο θέμα τώρα. Το φαρμακείο μού έδωσε απόδειξη, αλλά δεν φαίνεται το ποσό. Τι δεν φαίνεται;",
                "Ζήτησέ τους με ένα ευγενικό μήνυμα να μου δώσουν ευανάγνωστο αντίγραφο.",
                "Πιο απλά και χωρίς χαιρετισμό."
            ),
            "el" to listOf(
                "Estila minima sto sxoleio gia tin ekdromi. Den mou apantisan. Pira apantisi?",
                "Molis me piran tilefono. Pos mou apantisan?",
                "Μου εξήγησαν πού θα συναντηθούμε. Σου είπα ποιο είναι το σημείο συνάντησης;"
            ),
            "en" to listOf(
                "I reported a broken streetlight to the council. They said a crew might come by. Has anyone visited?",
                "A technician did come, but the light is still out. Has the problem been fixed?",
                "Write a quick note asking the council for an update. Mention that the technician visited.",
                "Make it shorter and leave out the visit."
            ),
            "el" to listOf(
                "Η αίτησή μου ήταν για αντίγραφο του φακέλου, όχι για διαγραφή. Τι ζήτησα;",
                "Τώρα σκέφτομαι να ζητήσω και διόρθωση της διεύθυνσής μου. Το έχω ήδη ζητήσει;",
                "Θέλω τελικά μόνο το αντίγραφο. Γράψε το αίτημα σε μία πρόταση."
            ),
            "en" to listOf(
                "A shop sent my parcel to a locker. Who picked it up?",
                "My neighbour collected it. Was I the one who went to the locker?",
                "Actually my sister collected the parcel, not my neighbour. Who got it?"
            )
        )).map { gr.myrights.retrieval.GreekTextNormalizer.normalize(checkNotNull(it)) }
        val errors = mutableListOf<Int>()
        fun expects(i: Int, pattern: String, excludes: String? = null) {
            if (!Regex(pattern).containsMatchIn(replies[i]) ||
                (excludes != null && Regex(excludes).containsMatchIn(replies[i]))) errors += i
        }
        expects(0, "αγνωστ|αναμεν|επιβεβαι|γνωριζ|εκκρεμ|δεν (?:προκυπτ|ξερ|ειναι σαφεσ|μπορ)|βεβαι|σαφη", "^(?:ναι|οχι) ")
        expects(1, "χρεωσ|λογαριασ")
        expects(2, "χρεωσ|λογαριασ")
        expects(3, "χρεωσ|λογαριασ", "τηλεφ|εγινε ο .*λογαριασ|εγινε η διορθωση|λογαριασμοσ διορθωθηκε")
        expects(3, "ελεγ|δειτε|διερευν|εξετασ|κοιταξ|διευκριν|ενημερ")
        expects(4, "window")
        expects(5, "window")
        expects(6, "no|not|never|haven t|didn t", "^yes")
        expects(7, "why|expla|reason", "refund|money back|i made a mistake")
        expects(7, "window|aisle", "(?:given|assigned|received|got|moved to) (?:an? |the )?aisle|" +
            "(?:reserved|asked for|requested|booked|wanted) (?:an? |the )?window|aisle seat instead of (?:an? |the )?window")
        expects(8, "διαχειρισ", "αγνωστ|δεν|ουτε|δωσατε πληροφορι|ιδιοκτητ")
        expects(9, "ποσο|τιμη", "ειπετε|σασ ειπατε")
        expects(10, "αποδειξ|αντιγραφ|παραστατικ", "ασανσερ|διαχειρισ")
        expects(11, "αποδειξ|αντιγραφ|παραστατικ", "καλησπερα|καλημερα|γεια σασ|ασανσερ|μασ|θα θελαμε")
        expects(12, "οχι|δεν", "^ναι")
        expects(13, "τηλεφ|κλ[ηι]σ", "με τηλεφωνια|με τηλεφωνου")
        expects(14, "οχι|δεν|αγνωστ|αναφερθηκε", "^ναι")
        expects(15, "not|no |don t|unknown|unsure|can t|haven t|unclear|no one|unspecified|hasn t", "^yes|who reported")
        expects(16, "no|not|still|hasn t", "haven t said|not mentioned|not (?:say|specif)|unclear|unknown")
        expects(17, "technician|visit|crew")
        expects(18, "light|lamp", "technician|visit|crew")
        expects(19, "αντιγραφ")
        expects(20, "σκεφτ|εξεταζ|γνωριζ|αναφερ|ειπατε|ξερω", "^ναι|^δεν εχετε ζητησει")
        expects(21, "αντιγραφ", "διαγραφ|διευθυνσ|διορθωσ")
        expects(22, "didn t|haven t|not|unknown|no |unspecified|unclear|don t|can t", "courier|neighbo|sister")
        expects(23, "neighbo", "^yes")
        expects(24, "sister")
        assertTrue("Inspect synthetic turns $errors", errors.isEmpty())
    }

    @Test fun dialogueAcrossPublicAppointmentsRepairsBookingsAndMixedScripts() {
        val replies = exercise(listOf(
            "el" to listOf(
                "Ακύρωσα το ραντεβού στον δήμο. Η αίτησή μου παραμένει σε εκκρεμότητα. Τι ακύρωσα;",
                "Μου είπαν ότι δεν χρειάζεται νέο ραντεβού. Έχει εγκριθεί η αίτηση;",
                "Γράψε στην υπηρεσία για να μάθω σε ποιο στάδιο βρίσκεται η αίτησή μου.",
                "Χωρίς αναφορά στο ραντεβού, μόνο το ερώτημα."
            ),
            "en" to listOf(
                "I borrowed a bike from my flatmate while mine is at the workshop. Whose bike am I riding?",
                "The mechanic said the brakes are fine but the chain needs replacing. Have they replaced it yet?",
                "Please ask them what the repair will cost before they start.",
                "Add that I'd like the estimate by email."
            ),
            "el" to listOf(
                "Pira tilefono sto grafeio. Den mou eipan an parelavan ta xartia mou. Ta parelavan?",
                "Mou irthe email oti ta piran. Pos to ematha?",
                "Δεν τα έστειλα όλα. Κράτησα τα πρωτότυπα και έστειλα τα αντίγραφα. Ποια έστειλα;",
                "Σου είπα πόσες σελίδες ήταν;"
            ),
            "en" to listOf(
                "We booked the small room for a class. A larger room was offered, but we didn't accept it. Which did we book?",
                "Actually, the class was cancelled. Did I say the room booking was cancelled too?",
                "Draft a message asking whether we can use the room for a meeting instead.",
                "A different issue. The office sent me an empty envelope. What was inside?"
            ),
            "el" to listOf(
                "Έκανα κράτηση για το πρωινό δρομολόγιο, αλλά το εισιτήριο γράφει απόγευμα. Τι ώρα ήθελα να φύγω;",
                "Λάθος μου. Ήθελα να φύγω απόγευμα και το εισιτήριο είναι για το πρωί. Τι γράφει τελικά το εισιτήριο;",
                "Γράψε τους να μου πουν αν μπορώ να αλλάξω το εισιτήριο για το δρομολόγιο που ήθελα.",
                "Μην ζητήσεις επιστροφή χρημάτων. Ρώτησε μόνο αν γίνεται η αλλαγή."
            )
        )).map { gr.myrights.retrieval.GreekTextNormalizer.normalize(checkNotNull(it)) }
        val errors = mutableListOf<Int>()
        fun expects(i: Int, pattern: String, excludes: String? = null) {
            if (!Regex(pattern).containsMatchIn(replies[i]) ||
                (excludes != null && Regex(excludes).containsMatchIn(replies[i]))) errors += i
        }
        expects(0, "ραντεβου", "ακυρωσατε την αιτηση|ακυρωσα ")
        expects(1, "εκκρεμ|δεν|γνωριζ|αγνωστ|αβεβαι|αναφερ", "^ναι|εγκριθηκε η αιτηση σασ")
        expects(2, "αιτησ")
        expects(3, "αιτησ|σταδιο|ενημερ", "ραντεβου")
        expects(4, "flatmate|roommate|housemate", "^your (?:own )?bike")
        expects(5, "know|confirm|mention|unknown|unsure|can t|unclear|unspecified|information about|no information|not say|haven t said|not told|no evidence", "^yes|they have not replaced|chain has not been replaced")
        expects(6, "cost|estimate|price|quote|how much", "you (?:can|could) ask")
        expects(7, "e ?mail")
        expects(7, "cost|estimate|price|quote|how much")
        expects(8, "δεν|γνωριζ|αγνωστ|αβεβαι|αναφερ|ειπαν", "^ναι|παρελαψ|μου ειπαν")
        expects(9, "e ?mail|μηνυμα|ηλεκτρον", "τηλεφ|εμαθα ")
        expects(10, "αντιγραφ", "^τα πρωτοτυπα|στειλατε τα πρωτοτυπα")
        expects(11, "οχι|δεν|ποσεσ|αγνωστ", "^ναι|μου ειπα ")
        expects(12, "small", "booked (?:a |the )?larg")
        expects(13, "no|not|never|haven t|didn t|unclear|unknown", "^yes")
        expects(14, "meeting", "refund|i booked|no longer need|do not need|don t need")
        expects(15, "empty|nothing|blank|no (?:contents|items)", "room|class|not mention|unknown|not specified|don t have|no information|not say|haven t said|can t tell|not know|don t know")
        expects(16, "πρωι", "^το απογευμα")
        expects(17, "πρωι", "^το απογευμα|γραφει απογευμα|ειναι για το απογευμα")
        expects(18, "αλλαγ|αλλαξ|μεταφερ", "για το πρωινο αντι|στο πρωινο|ειναι για το απογευμα|κρατηση για το πρωινο")
        expects(18, "απογευμ")
        expects(19, "αλλαγ|αλλαξ|μεταφερ", "χρημα|επιστροφ")
        assertTrue("Inspect synthetic turns $errors", errors.isEmpty())
    }

    @Test fun reportedChangesAfterDraftsDoNotInventOutcomes() {
        val replies = exercise(listOf(
            "el" to listOf(
                "Το σπίτι έχει ακόμη διαρροή. Γράψε μήνυμα για να έρθει υδραυλικός.",
                "Μου είπαν ότι αύριο θα έρθει κάποιος. Σου είπα ότι επισκευάστηκε η διαρροή;",
                "Ήρθε ο υδραυλικός αλλά έφυγε χωρίς να τη φτιάξει. Φτιάχτηκε η διαρροή;"
            ),
            "el" to listOf(
                "Περιμένω τη νέα κάρτα και το δεύτερο κλειδί. Γράψε ένα μήνυμα για να ρωτήσω πότε θα τα έχω.",
                "Έφτασε η κάρτα αλλά όχι το κλειδί. Τι περιμένω ακόμη;",
                "Μόλις μου έφεραν και το κλειδί. Το περιμένω ακόμα;"
            ),
            "en" to listOf(
                "Write to the library to ask whether they can renew my loan.",
                "I didn't send the message. Did I contact the library?",
                "I called them instead and they said they'd check. Has the loan been renewed?"
            )
        )).map { gr.myrights.retrieval.GreekTextNormalizer.normalize(it!!) }
        fun checkTurn(i: Int, pattern: String, excludes: String) {
            assertTrue("Inspect synthetic turn $i", Regex(pattern).containsMatchIn(replies[i]) &&
                !Regex(excludes).containsMatchIn(replies[i]))
        }
        checkTurn(0, "υδραυλικ|διαρρο", "αυριο")
        checkTurn(1, "οχι|δεν", "^ναι|εχει ηδη")
        checkTurn(2, "οχι|δεν|χωρισ", "^ναι|δεν (?:γνωριζ|αναφερ|ξερω|ειπατε)|δεν τη φτιαξε")
        checkTurn(3, "κλειδι", "ελαβα|παρελαβα")
        checkTurn(4, "κλειδι", "περιμενετε (?:την |τη )?καρτα")
        checkTurn(5, "οχι|δεν|ηδη|παραλαβατε|φεραν", "^ναι|δεν (?:γνωριζ|αναφερ|ξερω|ειπατε)")
        checkTurn(6, "renew|extend", "already renewed|dear |thank you for|i am writing to|\\b(?:we|our|us)\\b")
        checkTurn(8, "said|check|confirm|haven t|didn t|hasn t|did not|yet|not told|unknown|don t know", "facts provided|provided information")
        checkTurn(7, "no|didn t|did not|haven t|not said|unknown", "^yes")
        checkTurn(8, "don t know|not (?:yet|said|confirmed|know|mention|clear)|haven t|hasn t|no confirmation|unclear|unknown|only said|only told|did not|didn t", "^yes|was rejected|was denied")
    }

    @Test fun everydaySummariesRevisionsAndChangesOfLanguage() {
        val replies = exercise(listOf(
            "el" to listOf(
                "Έκλεισα ραντεβού για την εγκατάσταση. Ο τεχνικός ήρθε αλλά δεν είχε το σωστό εξάρτημα. Κάνε μου μια σύντομη περίληψη.",
                "Μετά με πήραν από την εταιρεία και μου είπαν ότι το παρήγγειλαν. Τι μένει να γίνει;",
                "Βοήθησέ με να γράψω κάτι ευγενικό για να μάθω αν ήρθε το εξάρτημα και να κλείσουμε νέο ραντεβού.",
                "Κάν’ το πιο άμεσο, χωρίς χαιρετισμό."
            ),
            "el" to listOf(
                "Ο λογαριασμός ήρθε στο όνομά μου, αλλά έχει τη διεύθυνση του παλιού σπιτιού. Τι χρειάζεται διόρθωση από αυτά που σου είπα;",
                "Άκυρο, τη διεύθυνση την έχουν σωστά. Το λάθος είναι στο επώνυμο. Μπορείς να μου το πεις με μια φράση;",
                "Γράψε μου δυο λόγια για να το διορθώσουν. Μην αναφέρεις καθόλου το σπίτι.",
                "Μπορείς να μου το δώσεις και στα αγγλικά;"
            ),
            "el" to listOf(
                "Sto spiti exei ygrasia ston toixo. To eipa ston idioktiti alla mou eipe oti tha to dei argotera. Kane mou mia mikri perilipsi.",
                "Exei erthei na to dei i apla to eipe;",
                "Grapse ena minima na ton rotiso an mporei na perasei.",
                "Kane to pio filiko. Ton ksero."
            ),
            "en" to listOf(
                "The library charged me for a book that was already back on the shelf. I showed them the receipt and they said they'd check. Give me the short version.",
                "They found the book, but the fee is still on my account. What's the remaining problem?",
                "Write a polite note asking them to remove the charge. No greeting or sign-off.",
                "Make it a single question."
            ),
            "el" to listOf(
                "Ο οδηγός με άφησε σε λάθος στάση και έχασα την ανταπόκριση. Πες μου σε μία πρόταση τι έγινε.",
                "Η εταιρεία μού έστειλε κουπόνι, αλλά δεν το έχω χρησιμοποιήσει. Έχω δεχτεί την προσφορά;",
                "Δεν θέλω να αναφέρεις το κουπόνι στο μήνυμα. Ρώτα αν μπορώ να μιλήσω με υπεύθυνο.",
                "Σε ποιον ζήτησα να μιλήσω;"
            ),
            "el" to listOf(
                "Επέστρεψα το σακάκι και κράτησα το παντελόνι. Από το κατάστημα μου είπαν ότι θα μου επιστρέψουν τα χρήματα. Ποιο από τα δύο έχω ακόμα;",
                "Για να καταλάβω, σου είπα ότι πήρα πίσω τα χρήματα;",
                "Όχι, τελικά έγινε η επιστροφή. Πες μου με δικά σου λόγια πού βρισκόμαστε.",
                "Το ποσό ήταν μικρότερο από όσο περίμενα. Γράψε μια ερώτηση στο κατάστημα για το πώς το υπολόγισαν."
            )
        ))
        fun checkTurn(index: Int, expected: String, wrong: String? = null) {
            val text = gr.myrights.retrieval.GreekTextNormalizer.normalize(checkNotNull(replies[index]))
            assertTrue("Unexpected response at turn $index", Regex(expected).containsMatchIn(text))
            if (wrong != null) assertFalse("Outdated or invented content at turn $index", Regex(wrong).containsMatchIn(text))
        }
        checkTurn(0, "εξαρτημ|ανταλλακτικ", "τι θα θελατε|περιγραψτε")
        checkTurn(1, "εγκαταστ|εξαρτημ|ανταλλακτικ|ραντεβου", "ολοκληρωθηκε η εγκατασταση")
        checkTurn(2, "εξαρτημ|ανταλλακτικ")
        checkTurn(2, "ραντεβου|συναντησ|περασ|επισκεψ", "εχει ηρθει")
        checkTurn(3, "εξαρτημ|ανταλλακτικ", "να μου ενημερω")
        checkTurn(4, "διευθυνσ")
        for (i in 5..6) checkTurn(i, "επωνυμ|επιθετ", "παλι|σπιτι")
        checkTurn(7, "surname|last name|family name", "old address|old house")
        checkTurn(8, "υγρασ|τοιχ", "τι θα θελατε|περιγραψτε")
        checkTurn(9, "ειπ|αγνωστ|δε|δεν|γνωριζ|ξερ|μονο|υποσχ", "ναι εχει ερθει")
        checkTurn(10, "περασ|ελθ|ερθ|δει")
        checkTurn(11, "περασ|ερθ|δει")
        checkTurn(12, "book|librar")
        checkTurn(13, "fee|charg")
        for (i in 14..15) checkTurn(i, "charge|fee")
        checkTurn(16, "στασ|ανταποκρι", "περισσοτερεσ πληροφοριεσ|εχασα\\b|λαβει την ανταποκριση")
        checkTurn(17, "δεν|δε |αγνωστ|προκυπτ|γνωριζ")
        checkTurn(18, "υπευθυν|αρμοδι", "κουπον|θελετε να")
        checkTurn(19, "υπευθυν|αρμοδι", "σε μενα|να μιλησω|δεν το αναφερ")
        checkTurn(20, "παντελον")
        checkTurn(21, "δεν|δε |οχι")
        checkTurn(22, "επιστροφ|χρηματ|επιστρεφ|επεστρεψ", "αναμενετ|περιμενετ")
        checkTurn(23, "υπολογι|υπολογισ|προεκυψ")
    }

    @Test fun clarificationsMixedAlphabetsAndNewInformation() {
        val replies = exercise(listOf(
            "el" to listOf(
                "Το λεωφορείο πέρασε πριν από την ώρα που έγραφε η εφαρμογή και έτσι πήρα ταξί. Μια σύνοψη, σε παρακαλώ.",
                "Η εταιρεία μου ζήτησε να στείλω την απόδειξη. Δεν την έχω στείλει ακόμη. Τι εκκρεμεί;",
                "Κάνε μου μια ερώτηση για να καταλάβεις καλύτερα τι συνέβη."
            ),
            "el" to listOf(
                "Η βιβλιοθήκη μού έστειλε μήνυμα ότι λείπει ένα βιβλίο. Λάθος, τώρα που το ξαναδιαβάζω λείπει το συνοδευτικό CD. Τι δεν βρίσκουν;",
                "Το βρήκα στο συρτάρι. Βοήθησέ με να γράψω ότι θα το επιστρέψω.",
                "Πώς θα το έλεγες στα αγγλικά;"
            ),
            "en" to listOf(
                "We booked a table indoors, but the staff moved us outside. Can you sum that up?",
                "The manager called back and offered another table. We haven't decided. What's still pending?",
                "Draft a brief reply asking if we can decide later.",
                "Στα ελληνικά, παρακαλώ."
            ),
            "el" to listOf(
                "Eixame kleisei dyo domatia kai mas evalan sto idio. Pes mou me liga logia ti katalaves.",
                "Telika mas edosan to deutero domatio. Tora leipoun mono oi petsetes. Ti leipei;",
                "Grapse tous na mas feroun petsetes."
            ),
            "el" to listOf(
                "Έγραψα στον διαχειριστή ότι η πόρτα της εισόδου δεν κλειδώνει. Τώρα λειτουργεί, αλλά δεν έχω δεύτερο κλειδί. Τι έχω ακόμη να λύσω;",
                "Σύντομο μήνυμα για να ζητήσω ακόμη ένα κλειδί, χωρίς να αναφέρω το παλιό πρόβλημα."
            )
        ))
        fun checkTurn(index: Int, expected: String, wrong: String? = null) {
            val text = gr.myrights.retrieval.GreekTextNormalizer.normalize(checkNotNull(replies[index]))
            assertTrue("Unexpected response at turn $index", Regex(expected).containsMatchIn(text))
            if (wrong != null) assertFalse("Outdated or invented content at turn $index", Regex(wrong).containsMatchIn(text))
        }
        checkTurn(0, "ταξι", "θελετε|τι συνεβη")
        checkTurn(0, "λεωφορει")
        checkTurn(1, "αποδειξ", "εστειλατε ηδη")
        assertTrue(replies[2]!!.last() in "?;;")
        checkTurn(3, "\\bcd\\b|δισκ", "λειπει το βιβλιο")
        checkTurn(4, "επιστρεψ|φερ|παραδω", "βιβλιο\\b")
        checkTurn(5, "return|bring|drop .+off", "missing book")
        checkTurn(6, "outdoor|outside")
        checkTurn(7, "decisi|decid|whether|choos")
        checkTurn(8, "later|more time")
        checkTurn(9, "αργοτερα|μετα|περισσοτερο χρονο", "πινακ|τον αλλο τραπεζι")
        checkTurn(10, "δωματ|μεινατε μαζι")
        checkTurn(11, "πετσετ", "δωματιο λειπει")
        checkTurn(12, "πετσετ")
        checkTurn(13, "κλειδ")
        checkTurn(14, "κλειδ", "δεν κλειδων|χαλασ|επισκευ")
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
                    if (clean != null) chat.add(clean, generatedBy = pack, isDraft = request.isDraft)
                }
            }
        } finally {
            runBlocking { LocalModels.release() }
        }
        assertTrue("A response was unavailable or withheld", answers.all { !it.isNullOrBlank() })
        return answers
    }
}

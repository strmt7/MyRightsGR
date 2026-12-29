package gr.myrights.app.ui

import org.junit.Assert.*
import org.junit.Test

class PreferencesTest {
    @Test fun hiddenTopicsAreReachableAndUnknownKeysCannotBreakHome() {
        val blank = DisplayOptions(shortcuts = emptyList())
        assertTrue(blank.topics(emptyList(), false).isEmpty())
        assertEquals(sectors, blank.topics(emptyList(), true))
        assertEquals(listOf(sectors.last()), blank.topics(listOf(sectors.last()), false))
        val data = DisplayOptions.read("""{"theme":99,"shortcuts":["courier","gone","courier"],"future":0}""")
        assertEquals(2, data.theme)
        assertEquals(listOf("courier"), data.shortcuts)
        assertEquals(DisplayOptions(), DisplayOptions.read("{"))
    }

    @Test fun reorderAndRestorePreserveChoicesAndBoundaries() {
        val o = DisplayOptions(readingSize = ReadingSize.Large, reduceMotion = true, palette = 1, theme = 2,
            shortcuts = listOf("energy", "labour", "banking"))
        assertEquals(o, o.move("energy", -1))
        assertEquals(o, o.move("banking", 1))
        val reordered = o.move("banking", -1)
        assertEquals(listOf("energy", "banking", "labour"), reordered.shortcuts)
        assertEquals(reordered, DisplayOptions.read(DisplayOptions.encode(reordered)))
        assertEquals(sectors.size, reordered.topics(listOf(sectors.first()), true).size)
    }

    @Test fun reportExcludesUnrequestedDiagnosticsAndRedactsCommonContactPatterns() {
        assertFalse(Problem().ready)
        val problem = Problem(result = "abc" + "@" + "example.invalid", expected = "1234" + "5678")
        val body = problem.preview(false, "technical")
        assertFalse("technical" in body || "@" in body || "1234" in body)
        assertTrue("technical" in problem.copy(diagnostics = true).preview(true, "technical"))
    }

    @Test fun unansweredIsSeparateFromExplicitUnsureAndNeitherBecomesAFact() {
        val input = Intake()
        input.choose(sectors.single { it.key == "courier" })
        assertNull(input.answers["prior_company_contact"])
        input.answer("prior_company_contact","")
        assertEquals("", input.answers["prior_company_contact"])
        assertFalse("prior_company_contact" in input.facts())
        input.choose(sectors.first(), direct = true)
        assertEquals(Stage.Results, input.stage)
        input.back()
        assertEquals(Stage.Start, input.stage)
    }
    @Test fun changingContextDiscardsIrrelevantDetailsAndChatCopiesAreIndependent() {
        val input = Intake()
        input.choose(sectors.single { it.key == "consumer" })
        input.answer("counterparty_type", "private_business")
        input.answer("personal_purchase", "true")
        input.answer("contract_channel", "online")
        input.detail("event_date").edit { append("21/3/2026") }
        assertEquals("2026-03-21", input.facts()["event_date"])
        input.answer("contract_channel", "store")
        assertFalse("event_date" in input.answers)
        input.answer("contract_channel", "online")
        assertTrue(input.detail("event_date").text.isEmpty())

        input.choose(sectors.single { it.key == "courier" })
        input.answer("event_date", "21/3/2026")
        val home = Intake()
        home.openChatGuide(input)
        val guide = requireNotNull(home.chatGuide)
        assertEquals("2026-03-21", guide.facts()["event_date"])
        guide.detail("event_date").edit { append("0") }
        assertFalse("event_date" in guide.facts())
        assertEquals("2026-03-21", input.facts()["event_date"])
        guide.choose(sectors.single { it.key == "consumer" })
        assertTrue(guide.answers.isEmpty())
    }

    @Test fun chatGuideDoesNotReplaceTheExistingSearchOrShareAnswers() {
        val home = Intake()
        home.description.edit { append("search") }
        home.choose(sectors.first())
        home.answer("counterparty_type", "private_business")
        home.back()
        val chat = home.chat.intake
        chat.choose(sectors.single { it.key == "courier" })
        chat.answer("prior_company_contact", "true")
        home.openChatGuide(chat)
        val guide = requireNotNull(home.chatGuide)
        assertEquals("", guide.query)
        assertEquals(Stage.Results, guide.stage)
        guide.answer("prior_company_contact", "false")
        assertEquals("true", chat.answers["prior_company_contact"])
        home.closeChatGuide()
        assertNull(home.chatGuide)
        home.openChatGuide(chat, Stage.Details)
        assertEquals(Stage.Details, home.chatGuide?.stage)
        assertEquals("true", home.chatGuide?.answers?.get("prior_company_contact"))
        home.closeChatGuide()
        assertEquals("search", home.query)
        assertEquals("private_business", home.answers["counterparty_type"])
    }

    @Test fun translatedFollowUpsAndUrgentWords() {
        listOf("Në rrezik", "Sunt în pericol", "спешно", "у опасности", "Tehlikedeyim").forEach {
            assertEquals(it, Request.Urgent, requestFor(it))
        }
        listOf("afati", "termen", "срок", "рок", "ne zaman").forEach {
            assertEquals(it, Request.Deadline, requestFor(it))
        }
    }
    @Test fun oldSettingsNeverStartAnEarlyCheckAndAppearanceDoesNotChangeAssistantMode() {
        val old = DisplayOptions.read("""{"clearChat":true,"voice":false,"theme":2}""")
        assertEquals(DisplayOptions(voice = false, clearChat = true, theme = 2), old)
        for (on in listOf(false, true)) for (early in listOf(false, true)) {
            val value = old.copy(assistantEnabled = on, checkOnOpen = early)
            assertEquals(value.copy(theme = 0), DisplayOptions.read(DisplayOptions.encode(value)).resetAppearance())
        }
    }

    @Test fun allSwitchCombinationsRoundTripIncludingDormantPreferences() {
        for (mask in 0 until (1 shl 16)) {
            fun bit(n: Int) = mask and (1 shl n) != 0
            val v = DisplayOptions(
                theme = mask % 3, palette = (mask / 3) % 3,
                readingSize = if (bit(0)) ReadingSize.Large else ReadingSize.Standard, list = bit(1), reduceMotion = bit(2), icons = bit(3),
                examples = bit(4), showSearch = bit(5), showChat = bit(6), details = bit(7),
                showLabels = bit(8), showProgress = bit(9), alphabetical = bit(10), newest = bit(11),
                voice = bit(12), clearChat = bit(13), assistantEnabled = bit(14), checkOnOpen = bit(15),
                shortcuts = if (bit(1)) emptyList() else sectors.map { it.key }.reversed()
            )
            val saved = DisplayOptions.read(DisplayOptions.encode(v))
            assertEquals(v, saved)
            assertEquals(sectors.toSet(), saved.topics(emptyList(), true).toSet())
        }
    }

    @Test fun smallerTextKeepsLegibleLabelsAndTheDeviceStillControlsScaling() {
        val sizes = ReadingSize.entries.map { gr.myrights.app.ui.theme.typographyFor(it) }
        val roles = sizes.map { t ->
            listOf(t.headlineLarge, t.headlineMedium, t.headlineSmall, t.titleLarge, t.titleMedium, t.titleSmall,
                t.bodyLarge, t.bodyMedium, t.bodySmall, t.labelLarge, t.labelMedium, t.labelSmall)
        }
        for (index in roles.first().indices) {
            val styles = roles.map { it[index] }
            assertTrue(styles.all { it.fontSize.isSp && it.lineHeight.isSp && it.fontSize.value >= 12f &&
                it.lineHeight.value >= it.fontSize.value * 1.25f })
            assertTrue(styles[0].fontSize.value <= styles[1].fontSize.value)
            assertTrue(styles[1].fontSize.value < styles[2].fontSize.value)
        }
        val standard = gr.myrights.app.ui.theme.typographyFor(ReadingSize.Standard)
        assertEquals(22f, standard.headlineLarge.fontSize.value)
        assertEquals(14f, standard.bodyMedium.fontSize.value)
    }

    @Test fun everyPossibleMovePreservesEachPinnedTopicExactlyOnce() {
        var current = DisplayOptions(shortcuts = sectors.map { it.key })
        repeat(20) { round ->
            for ((index, sector) in sectors.withIndex()) {
                val before = current.shortcuts.indexOf(sector.key)
                val step = if ((round + index) % 3 == 0) 1 else -1
                current = current.move(sector.key, step)
                assertEquals((before + step).coerceIn(current.shortcuts.indices), current.shortcuts.indexOf(sector.key))
                assertEquals(sectors.size, current.shortcuts.size)
                assertEquals(sectors.size, current.shortcuts.distinct().size)
            }
        }
    }
}

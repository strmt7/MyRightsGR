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
        val o = DisplayOptions(large = true, reduceMotion = true, palette = 1, theme = 2,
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
}

package gr.myrights.app.ui

import org.junit.Assert.*
import org.junit.Test

class LicenseTextTest {
    @Test fun reflowDoesNotLosePublisherTextOrSplitLongTokens() {
        val long = "α".repeat(1500) + "📄"
        val lines = listOf("       Apache License", "", "    1. Definitions.", "   First short line",
            " continued here.", "(a) An item", "(b) Another item", long, "", "https://example.org")
        val blocks = licenseBlocks(lines.asSequence())
        assertTrue(blocks[0].heading && blocks[1].heading)
        assertEquals("First short line continued here.", blocks[2].text)
        assertEquals("(a) An item", blocks[3].text)
        assertTrue(blocks.any { long in it.text })
        assertEquals(lines.joinToString("").filterNot(Char::isWhitespace),
            blocks.joinToString("") { it.text }.filterNot(Char::isWhitespace))
    }

    @Test fun wrappingAndPunctuationDoNotTurnAParagraphIntoHeadings() {
        val blocks = licenseBlocks(sequenceOf("Terms are", "subject to the following conditions:", "",
            "AN UPPERCASE PARAGRAPH", "CONTINUES ON THE NEXT LINE.", "", "END OF TERMS AND CONDITIONS"))
        assertEquals(3, blocks.size)
        assertFalse(blocks[0].heading)
        assertFalse(blocks[1].heading)
        assertTrue(blocks.last().heading)
    }

    @Test fun inventorySeparatesArtifactVersionAndTerms() {
        assertNull(parseLicenseComponent("Release libraries"))
        assertEquals(LicenseComponent("example.app", "support", "2.1", "Apache-2.0"),
            parseLicenseComponent("example.app:support:2.1  Apache-2.0"))
    }
}

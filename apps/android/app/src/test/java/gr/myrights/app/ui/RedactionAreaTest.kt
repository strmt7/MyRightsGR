package gr.myrights.app.ui

import org.junit.Assert.*
import org.junit.Test

class RedactionAreaTest {
    @Test fun nonSquareImageUsesIndependentAxesInEitherDirection() {
        val area = RedactionArea(
            requireNotNull(RedactionSpan.fromDrag(240f, 80f, 320, 480)),
            requireNotNull(RedactionSpan.fromDrag(40f, 120f, 160, 240))
        )
        assertEquals(RedactionArea.centered(480, 240), area)
        assertEquals(RedactionSpan(120, 360, 480), area.x)
        assertEquals(RedactionSpan(60, 180, 240), area.y)
        assertEquals(.25f, area.x.startFraction, 0f)
        assertEquals(.75f, area.y.endFraction, 0f)
        assertFalse(area.coversAll)
    }

    @Test fun narrowDragsIncludePartiallySelectedSourcePixels() {
        assertEquals(RedactionSpan(20, 21, 1000), RedactionSpan.fromDrag(10.1f, 10.4f, 500, 1000))
        assertEquals(RedactionSpan(2, 8, 10), RedactionSpan.fromDrag(1f, 3f, 4, 10))
        assertEquals(RedactionSpan(0, 10, 10), RedactionSpan.fromDrag(9f, -4f, 4, 10))
    }

    @Test fun invalidOrEmptyDragsNeverCreateMasks() {
        assertNull(RedactionSpan.fromDrag(1.1f, 1.1f, 5, 10))
        assertNull(RedactionSpan.fromDrag(-1f, -2f, 5, 10))
        assertNull(RedactionSpan.fromDrag(5f, 6f, 5, 10))
        assertNull(RedactionSpan.fromDrag(0f, 1f, 0, 10))
        assertNull(RedactionSpan.fromDrag(Float.NaN, 1f, 5, 10))
        assertNull(RedactionSpan.fromDrag(1f, Float.POSITIVE_INFINITY, 5, 10))
    }

    @Test fun adjustmentsStayInsideImageAndCannotCrossTheOppositeEdge() {
        val span = RedactionSpan(4, 20, 25)
        assertEquals(0..19, span.startRange)
        assertEquals(5..25, span.endRange)
        assertEquals(RedactionSpan(3, 20, 25), span.withStart(3))
        assertEquals(RedactionSpan(4, 21, 25), span.withEnd(21))
        assertEquals(RedactionSpan(19, 20, 25), span.withStart(21))
        assertEquals(RedactionSpan(4, 5, 25), span.withEnd(2))
        assertEquals(RedactionSpan(0, 25, 25), span.withStart(-1).withEnd(26))
    }

    @Test fun fullCoverageIncludesLastPixelAndHandlesSinglePixelImages() {
        val full = RedactionArea.full(17, 403)
        assertTrue(full.coversAll)
        assertEquals(0f, full.y.startFraction, 0f)
        assertEquals(1f, full.x.endFraction, 0f)
        assertEquals(1f, full.y.endFraction, 0f)
        assertFalse(full.copy(y = full.y.withEnd(402)).coversAll)
        val tiny = RedactionArea.centered(1, 1)
        assertEquals(RedactionArea.full(1, 1), tiny)
        assertEquals(tiny.x, tiny.x.withEnd(0).withStart(1))
    }
}

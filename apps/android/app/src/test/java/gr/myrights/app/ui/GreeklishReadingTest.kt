package gr.myrights.app.ui

import gr.myrights.retrieval.GreekTextNormalizer
import org.junit.Assert.*
import org.junit.Test

class GreeklishReadingTest {
    @Test fun searchExpansionIsNeverTheAccountSpokenToTheModel() {
        val phrases = mapOf(
            "me apeilei sto tilefono" to "με απειλεί στο τηλέφωνο",
            "mou esteilan ton logariasmo" to "μου έστειλαν τον λογαριασμό",
            "gia tin timi tou enoikioy" to "για την τιμή του ενοικίου",
            "den exo lefta" to "δεν έχω λεφτά",
            "parelavan ta xartia mou kai to email" to "παρέλαβαν τα χαρτιά μου και το email",
            "thelo avrio to mavro kai to kokkino" to "θέλω αύριο το μαύρο και το κόκκινο",
            "diavasa kai to email mou" to "διάβασα και το email μου"
        )
        for ((words, expected) in phrases) assertEquals(expected, Greeklish.reading(words))
        assertEquals("λογαριασμοσ", GreekTextNormalizer.tokenize("logariasmo").last())
        assertEquals("απειλη", GreekTextNormalizer.tokenize("apeilei").last())
        assertEquals("ενοικιο", GreekTextNormalizer.tokenize("enoikioy").last())
    }

    @Test fun stressDistinguishesAQuestionFromAnAmountAndKeepsNegation() {
        assertEquals("πόσο είναι το ποσό;", Greeklish.reading("poso einai to poso;"))
        assertEquals("πόσα είναι τα ποσά;", Greeklish.reading("posa einai ta posa;"))
        assertEquals("πότε μου έστειλαν email;", Greeklish.reading("pote mou esteilan email;"))
        assertEquals("ποτέ δεν μου έστειλαν email.", Greeklish.reading("pote den mou esteilan email."))
    }

    @Test fun fullCapitalsDoNotMakeEveryWordAnAcronym() {
        assertEquals("μου έστειλαν SMS και PDF", Greeklish.reading("MOU ESTEILAN SMS KAI PDF"))
        assertEquals("μου έστειλαν ABC και SMS", Greeklish.reading("mou esteilan ABC kai SMS"))
        assertEquals("μου έστειλαν PDF και https://example.org/kai?sto=mou", Greeklish.reading("mou esteilan PDF kai https://example.org/kai?sto=mou"))
        assertNull(Greeklish.reading("I have a PDF and an SMS."))
    }
}

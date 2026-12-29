package gr.myrights.app.ui

import gr.myrights.retrieval.GreekTextNormalizer

/** A recap is addressed to the reader. A revised letter is addressed to a third party. */
internal enum class Recap { Story, Pending }

private val requestRecap = Regex(
    """\b(?:κανε|δωσε|πεσ|γραψε|φτιαξε|θελω|χρειαζομαι|μπορεισ να κανεισ|μπορεισ να δωσεισ) """ +
        """(?:μου |μασ |μια |μιαν |το |μιασ |σε |με |ολα |αυτα |αυτο |μια μικρη |συντομη |μικρη |λιγα |δικα σου ){0,6}""" +
        """(?:περιληψη|συνοψη|λογια (?:τι|που|πωσ)|προταση τι|φραση τι)\b|""" +
        """^(?:μια )?(?:συντομη |μικρη )?(?:περιληψη|συνοψη)(?: (?:σε |σασ )?παρακαλω)?$|""" +
        """\b(?:συνοψισε|συνοψιστε|που βρισκομαστε|τι εχει γινει μεχρι τωρα|περιληψη παρακαλω|""" +
        """summari[sz]e|recap|sum (?:it|that|this) up|give me (?:a |the )?(?:short version|quick summary|summary)|""" +
        """tell me (?:in (?:one sentence|your own words)|what happened)|where (?:do we stand|are we now))\b"""
)
private val pending = Regex(
    """\b(?:τι (?:αλλο )?(?:μενει|απομενει) να γινει|τι (?:εχω|εχουμε) (?:ακομ[αη] )?να λυ(?:σω|σουμε)|τι (?:ακομ[αη] )?εκκρεμει|τι (?:μενει|εχει μεινει) (?:ανοιχτο|σε εκκρεμοτητα)|""" +
        """what (?:is|s|remains) (?:still |the )?(?:outstanding|pending|unresolved|remaining problem|left to do))\b"""
)
private val recipient = Regex(
    """\b(?:μηνυμα|επιστολη|αιτημα|γραψε (?:τουσ|στον?|στην?|στουσ|στισ|στα|προσ)|κειμενο για|""" +
        """letter|draft|note to|message to|email to|write to)\b"""
)

internal fun String.substringAfterLastForRequest(): String =
    trimEnd(' ', '.', ';', ';', '?', '!', '\n').substringAfterLast('.').substringAfterLast('!')
        .substringAfterLast(';').substringAfterLast(';').substringAfterLast('?').substringAfterLast('\n')

internal fun recapRequest(text: String): Recap? {
    val words = GreekTextNormalizer.normalize(text)
    if (recipient.containsMatchIn(words) || text.any { it in "«“\"‘" }) return null
    if (pending.containsMatchIn(words)) return Recap.Pending
    if (words in setOf("συνοψη", "περιληψη", "με δυο λογια", "με λιγα λογια", "short version", "summary") ||
        requestRecap.containsMatchIn(words)) return Recap.Story
    return null
}

internal fun Recap.instruction(greek: Boolean): String = when {
    greek && this == Recap.Pending ->
        "Απάντησε με μία μόνο μικρή πρόταση στα ελληνικά. Πες τι μένει να γίνει με βάση την τελευταία ενημέρωση. " +
            "Απευθύνσου στον πληθυντικό. Ξεκίνα με «Μένει να». Χωρίς υποθέσεις, οδηγίες, τίτλο ή ιστορικό."
    greek ->
        "Πες συνοπτικά τι έγινε, όπως θα το εξηγούσες σε κάποιον που δεν ξέρει το περιστατικό. " +
            "Γράψε μια απλή πρόταση στα ελληνικά. Μίλησε σε μένα στον πληθυντικό. " +
            "Κράτησε τα λόγια μου χωρίς να προσθέσεις κάτι. Μόνο η πρόταση."
    this == Recap.Pending ->
        "Name the outstanding issue in one short sentence in English. Use only what I said. " +
            "A promise is not a result. No advice, names or dates."
    else ->
        "Give me a one-sentence summary in plain English. Address me as you. Keep my latest corrections. " +
            "Use only facts I supplied. A promise is not a result. No introduction, advice, names or dates."
}

private val languageEdit = Regex(
    """^(?:(?:και |τωρα |παρακαλω |αν γινεται |μπορεισ να |μου |το |δωσεισ |δωσε |μεταφρασε |πεσ |γραψε |ξανα |πωσ |θα |ελεγεσ |εγραφεσ |""" +
        """please |and |now |can you |could you |how would you |say |translate |put |give |write |do |it |that |this |me |the same |also ){0,8})""" +
        """(?:στα αγγλικα|στα ελληνικα|in english|in greek)(?: please| too| παρακαλω)?$"""
)

// Only an immediately preceding draft is available for this operation. A
// language preference elsewhere in a question does not make it an edit.
internal fun requestsTranslation(words: String): Boolean = languageEdit.matches(words)

internal fun translateDraftInstruction(greek: Boolean): String = if (greek)
    "Μετάφρασε μόνο το μήνυμα σε φυσικά ελληνικά, στο ίδιο πρόσωπο και ύφος. " +
        "Οι προηγούμενες πληροφορίες βοηθούν μόνο στην επιλογή λέξεων. " +
        "Κράτησε ακριβώς το αίτημα και τις πληροφορίες του. Χωρίς νέα στοιχεία ή νομικούς ισχυρισμούς."
else "Translate just the last draft into natural English. Return the message alone. Use the context only to resolve ambiguous words. " +
    "Preserve the sender, recipient and precise request. No new information or legal claims."

private val clarification = Regex(
    """^(?:κανε (?:μου |μασ )?(?:μια |μονο μια )?ερωτηση|ρωτα με (?:κατι|ο τι)|τι αλλο θελεισ να ξερεισ|""" +
        """(?:please )?ask (?:me|us) (?:one |a )?(?:follow up |clarifying )?question|what else do you need to know)\b"""
)

internal fun asksForClarification(text: String): Boolean =
    clarification.containsMatchIn(GreekTextNormalizer.normalize(text.substringAfterLastForRequest()))

internal fun clarifyInstruction(greek: Boolean): String = if (greek)
    "Κάνε μία σύντομη ερώτηση στον πληθυντικό, στα ελληνικά, για ένα σημείο του περιστατικού που δεν είναι σαφές. " +
        "Ρώτησε κάτι συγκεκριμένο που δεν έχω ήδη πει. Μόνο η ερώτηση, χωρίς εισαγωγή ή συμβουλές. Μη ζητήσεις προσωπικά στοιχεία."
else "Ask me one short question in English about something I haven't made clear in my account. " +
    "Be specific. Do not ask for personal information. Only the question, no advice or introduction."

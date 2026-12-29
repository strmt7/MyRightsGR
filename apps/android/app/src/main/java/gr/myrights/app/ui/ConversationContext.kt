package gr.myrights.app.ui

import gr.myrights.retrieval.GreekTextNormalizer

// A new case starts only at the user's explicit direction. Ordinary follow-ups
// and uncertain topic predictions never discard context. Keep the whole
// transcript on screen, even when the previous case is no longer model input.
private val newCaseCue = Regex(
    """^(?:αλλο θεμα|αλλη υποθεση|καινουργια υποθεση|νεα υποθεση|αλλο προβλημα|αλλο ζητημα|""" +
        """allo thema|allo 8ema|alli ypothesi|alli ipothesi|allo provlima|""" +
        """(?:a )?(?:different|new|unrelated|separate) (?:case|matter|topic|problem|issue)|""" +
        """changing the subject|switching topics|on a different note|""" +
        """teme tjeter|ceshtje tjeter|subiect nou|alta problema|друга тема|нов случаи|""" +
        """други проблем|нова тема|yeni konu|baska (?:bir )?(?:sorun|konu))\b"""
)

internal fun startsNewCase(text: String): Boolean {
    val first = text.trimStart()
    if (first.firstOrNull()?.isLetter() != true) return false
    return newCaseCue.containsMatchIn(GreekTextNormalizer.normalize(first).replace('ı', 'i'))
}

internal fun activeCaseTurns(turns: List<Turn>): List<Turn> {
    val from = turns.indexOfLast { it.mine && startsNewCase(it.text) }
    return if (from <= 0) turns else turns.subList(from, turns.size)
}

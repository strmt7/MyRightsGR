package gr.myrights.app.ui

import gr.myrights.retrieval.GreekTextNormalizer

// A typing shortcut for the visible question only. Keep the candidate separate
// from Intake, the model's evidence and case storage until an explicit tap.
internal data class SuggestedAnswer(val question: String, val facts: Map<String, String>, val value: String?) {
    fun matches(field: Question, current: Map<String, String>): Boolean =
        field.key == question && current == facts
}

private val dateEntry = Regex("""(?:[0-9]{1,2}/[0-9]{1,2}/[0-9]{1,5}|[0-9]{4}-[0-9]{1,2}-[0-9]{1,2})""")

private fun binaryInput(text: String): String? = when (text) {
    "ναι", "nai", "yes", "po", "da", "да", "evet" -> "true"
    "οχι", "oxi", "ochi", "no", "jo", "nu", "не", "hayir" -> "false"
    "δεν γνωριζω", "δε γνωριζω", "δεν ξερω", "δε ξερω", "δεν ειμαι σιγουροσ", "δεν ειμαι σιγουρη",
    "den gnorizo", "den gnwrizw", "de ksero", "den ksero", "den kserw", "den xero", "den xerw",
    "not sure", "i m not sure", "i don t know", "i dont know", "i do not know",
    "nuk e di", "nu stiu", "не знам", "ne znam", "bilmiyorum" -> ""
    else -> null
}

internal fun Question.suggestAnswer(
    raw: String, facts: Map<String, String>, translate: (String) -> String = { tr(it) }
): SuggestedAnswer? {
    fun suggestion(value: String?) = SuggestedAnswer(key, facts.toMap(), value)
    val input = raw.trim()
    // Dates, including impossible ones, still go through the ordinary date
    // editor and its strict civil-date validation. Never guess a location.
    if (key == "event_date") return if (dateEntry.matches(input)) suggestion(input) else null
    if (key == "region" || input.lastOrNull() in listOf('?', ';', ';')) return null
    fun fold(text: String) = GreekTextNormalizer.normalize(text).replace('ı', 'i')
    val text = fold(input).takeIf { it.isNotBlank() } ?: return null
    if (options.isNotEmpty()) {
        val matches = options.filter { item ->
            text == fold(item.el) || text == fold(item.en) || text == fold(translate(item.en))
        }
        if (matches.isNotEmpty()) return suggestion(matches.singleOrNull()?.id)
    }
    // Latin "ne" can mean yes in Greeklish and no in Serbian.
    if (text == "ne") return suggestion(null)
    val answer = binaryInput(text) ?: return null
    // "Yes" cannot select a country or type of problem. Show the choices again.
    return suggestion(answer.takeIf { options.isEmpty() || it.isEmpty() })
}

package gr.myrights.app.ui

import gr.myrights.retrieval.GreekTextNormalizer

// Lexical forms for the order calculator. The labels below are used only
// by the parser. Never display this representation or reuse it as a case fact.
internal class OrderVocabulary(
    amounts: String,
    question: String,
    absent: String,
    expected: String,
    received: String,
    join: String,
    correction: String,
    only: String,
    uncertain: String,
    units: String,
    private val verbLast: Boolean = false
) {
    private val numbers = buildMap {
        amounts.split(' ').forEachIndexed { index, forms ->
            forms.split('|').forEach { put(GreekTextNormalizer.normalize(it), index.toString()) }
        }
    }
    private fun group(options: String) = "(?:" + options.split('|').joinToString("|") {
        Regex.escape(GreekTextNormalizer.normalize(it))
    } + ")"
    private val questionForm = Regex("\\b" + group(question) + " (.*?)" + group(absent) + "$")
    private val expectedForm = Regex(if (verbLast) "^(.+) " + group(expected) + "$" else "^" + group(expected) + " (.+)$")
    private val receivedForm = Regex(if (verbLast) "^(.+) " + group(received) + "$" else "^" + group(received) + " (.+)$")
    private val conjunctions = Regex("(?:^| )" + group(join) + " ")
    private val revision = Regex("^" + group(correction) + "\\b ?")
    private val just = Regex("^" + group(only) + " ")
    private val uncertainty = Regex("\\b" + group(uncertain) + "\\b")
    private val excluded = Regex("\\b" + group(units) + "\\b")

    private fun amount(text: String): String {
        val quantity = text.replaceFirst(just, "")
        val token = quantity.substringBefore(' ')
        val tail = quantity.drop(token.length)
        if (tail.trim().split(' ').any { it in numbers }) return "uncertain"
        return (numbers[token] ?: token) + tail
    }

    private fun split(text: String): String {
        if (uncertainty.containsMatchIn(text)) return "maybe"
        val prefix = if (revision.containsMatchIn(text)) "correction " else ""
        val body = text.replaceFirst(revision, "").replaceFirst(just, "")
        val ordered = expectedForm.matchEntire(body)
        val delivered = receivedForm.matchEntire(body)
        val statement = when {
            ordered != null -> "i ordered " + amount(ordered.groupValues[1])
            delivered != null -> "i received " + amount(delivered.groupValues[1])
            else -> amount(body)
        }
        return prefix + statement
    }

    fun read(text: String): String? {
        val result = mutableListOf<String>()
        for (part in separators.split(text)) {
            val words = GreekTextNormalizer.normalize(part)
            if (excluded.containsMatchIn(words)) return null
            val ask = questionForm.find(words)
            val facts = if (ask != null) words.take(ask.range.first).trim() else words
            conjunctions.split(facts).filter(String::isNotBlank).forEach { result.add(split(it)) }
            if (ask != null) result.add("how many " + ask.groupValues[1] + "are missing")
        }
        return result.joinToString(". ")
    }

    companion object {
        private val separators = Regex("""[.;;?!,\n]+""")
        private val forms by lazy {
            mapOf(
                "sq" to OrderVocabulary(
                    "zero një dy tre|tri katër pesë gjashtë shtatë tetë nëntë dhjetë",
                    "sa", "mungojnë|mungon", "porosita|kam porositur|porositëm|prisja", "mora|kam marrë|më erdhën|erdhën",
                    "dhe|por|ndërsa", "gabim|në fakt", "vetëm", "ose|rreth|ndoshta|nuk|nëse|më shumë|qind",
                    "ditë|javë|muaj|vite|lekë|euro|persona"
                ),
                "ro" to OrderVocabulary(
                    "zero unul|una|un|o doi|două trei patru cinci șase șapte opt nouă zece",
                    "câte|câți", "lipsesc", "am comandat|așteptam", "am primit|au sosit|mi-au ajuns|au venit",
                    "și|dar|însă", "de fapt|corectare|greșeală", "doar|numai", "sau|cam|aproape|nu|dacă|încă|sută|sute|o parte|câteva|câțiva",
                    "zile|săptămâni|luni|ani|lei|euro|persoane"
                ),
                "bg" to OrderVocabulary(
                    "нула един|една|едно два|две три четири пет шест седем осем девет десет",
                    "колко", "липсват|липсва", "поръчах|поръчахме|очаквах", "получих|получихме|пристигнаха|дойдоха",
                    "и|но|а", "грешка|всъщност|поправка", "само|едва", "или|приблизително|около|не|ако|още|стотин",
                    "дни|седмици|месеци|години|лева|евро|души"
                ),
                "sr" to OrderVocabulary(
                    "нула један|једну|једно|једна два|две три четири пет шест седам осам девет десет",
                    "колико", "недостаје|недостају|фали", "наручио сам|наручила сам|наручили смо|поручио сам|поручила сам",
                    "добио сам|добила сам|сам добила|сам добио|добио|добила|стигла су|стигло је|примио сам|примила сам",
                    "и|али|а", "грешка|исправка|у ствари", "само", "или|око|скоро|нисам|ако|још|стотина",
                    "дана|недеља|месеци|година|динара|евра|људи"
                ),
                "tr" to OrderVocabulary(
                    "sıfır bir iki üç dört beş altı yedi sekiz dokuz on",
                    "kaç", "eksik|eksik geldi", "sipariş ettim|sipariş verdim|bekliyordum", "geldi|ulaştı|teslim aldım|aldım",
                    "ve|ama|fakat", "düzeltme|aslında|yanlış", "sadece|yalnızca", "veya|yaklaşık|belki|değil|daha|yüz|bin",
                    "gün|hafta|ay|yıl|lira|avro|kişi", verbLast = true
                )
            )
        }

        fun read(text: String, language: String): String? = if (language in setOf("el", "en"))
            Greeklish.reading(text) ?: text else forms[language]?.read(text)
    }
}

package gr.myrights.app.ui

import gr.myrights.retrieval.GreekTextNormalizer

// A reading aid for the model. Never replace the transcript or use a phonetic guess as a case fact.
internal object Greeklish {
    // Exclude the entire link or email token, including query parameters and
    // punctuation. A word boundary alone could transliterate part of an address.
    private val words = Regex(
        """(?<!\S)(?:(?:[a-zA-Z][a-zA-Z0-9+.-]*://|[wW]{3}\.)\S+|\S+@\S+)|(?<![\p{L}\d@./])([a-zA-Z]+)(?![\p{L}\d@/]|[.]\w)"""
    )
    private val cues = setOf("mou", "sou", "mas", "sas", "kai", "alla", "apo", "pou", "gia", "den", "tha",
        "exw", "exo", "thelw", "thelo", "mporo", "mporw", "eimai", "einai", "eixa", "eipa", "itan", "pira",
        "pio", "ksana", "apla", "syntomo", "sintomo", "alliws", "allios", "egine", "pos", "pws", "ti", "poios", "poia", "posoi", "poses", "posa", "poso", "posous", "mipos", "pote", "etsi", "se", "na", "sta", "ston",
        "stin", "sto", "ton", "tin", "tou", "tis", "ena", "mia", "oxi", "nai", "epeidi", "otan", "meta")
    private val english = setOf("the", "and", "can", "my", "please", "this", "you", "your", "what", "when",
        "where", "why", "how", "was", "have", "want", "is", "are", "for", "do", "did", "with", "here")
    private val keep = setOf("email", "mail", "sms", "online", "courier", "refund", "chat", "app", "bank",
        "wifi", "internet", "pdf", "pin", "delivery", "tracking", "support", "ticket", "service")
    // Frequent non-phonetic spellings that change the meaning of common requests.
    private val forms = mapOf("tin" to "την", "thn" to "την", "ths" to "της", "stin" to "στην", "stis" to "στις",
        "gia" to "για", "einai" to "είναι", "kai" to "και", "ti" to "τι", "pio" to "πιο", "syntoma" to "σύντομα", "sintoma" to "σύντομα",
        "ksana" to "ξανά", "kane" to "κάνε", "grapsto" to "γράψ’ το", "allios" to "αλλιώς",
        "alliws" to "αλλιώς", "epishmo" to "επίσημο", "euxaristo" to "ευχαριστώ",
        "minima" to "μήνυμα", "mhnyma" to "μήνυμα", "minymata" to "μηνύματα",
        "aitisi" to "αίτηση", "aitima" to "αίτημα", "grapse" to "γράψε", "grapso" to "γράψω",
        "steilo" to "στείλω", "esteila" to "έστειλα", "thelo" to "θέλω", "thelw" to "θέλω",
        "exw" to "έχω", "exo" to "έχω", "mporo" to "μπορώ", "pws" to "πώς", "pos" to "πώς",
        "xoris" to "χωρίς", "agora" to "αγορά", "agorasa" to "αγόρασα", "plirwsa" to "πλήρωσα",
        "plirothika" to "πληρώθηκα", "leipei" to "λείπει", "irthe" to "ήρθε", "eipa" to "είπα",
        "eixa" to "είχα", "eixame" to "είχαμε", "pariggeila" to "παρήγγειλα",
        "paraggeilei" to "παραγγείλει", "parelava" to "παρέλαβα", "paralavame" to "παραλάβαμε",
        "leipoun" to "λείπουν", "lipoun" to "λείπουν",
        "irthan" to "ήρθαν", "dyo" to "δύο", "treis" to "τρεις", "mono" to "μόνο",
        "proto" to "πρώτο", "prwto" to "πρώτο", "eniko" to "ενικό", "plithyntiko" to "πληθυντικό",
        "plithintiko" to "πληθυντικό", "emeis" to "εμείς", "lathos" to "λάθος",
        "akoma" to "ακόμα", "apantisi" to "απάντηση", "efxaristo" to "ευχαριστώ",
        "efxaristw" to "ευχαριστώ", "eftase" to "έφτασε", "eftasan" to "έφτασαν",
        "deytero" to "δεύτερο", "deftero" to "δεύτερο", "deutero" to "δεύτερο")
    private val pairs = mapOf("th" to "θ", "ch" to "χ", "ks" to "ξ", "ps" to "ψ", "ou" to "ου",
        "ai" to "αι", "ei" to "ει", "oi" to "οι", "mp" to "μπ", "nt" to "ντ", "tz" to "τζ",
        "gk" to "γκ", "av" to "αυ", "eu" to "ευ")
    private val alphabet = "αβψδεφγηιξκλμνοπκρστυβωχυζ"

    private fun read(word: String): String {
        if (word == "h" || word == "i") return "η"
        return buildString {
            var i = 0
            while (i < word.length) {
                val pair = if (i + 1 < word.length) pairs[word.substring(i, i + 2)] else null
                // In words like διάβασα the v begins the next syllable.
                // Keep αυ in αύριο and μαύρο, but let v stand for β before a vowel.
                val separate = pair == "αυ" && word.getOrNull(i + 2)?.let { it in "aehioywu" } == true
                if (pair != null && !separate) {
                    append(pair)
                    i += 2
                } else {
                    append(if (word[i] == 's' && i == word.lastIndex) 'ς' else alphabet[word[i] - 'a'])
                    i++
                }
            }
        }
    }

    private val articles = setOf("to", "sto", "auto", "afto", "ena", "kapoio", "idio", "mikro", "megalo")
    private val negatives = setOf("den", "de", "oute", "min")
    private val acronyms = setOf("atm", "otp", "usb", "iban", "vat", "gps", "wifi", "nfc", "pin", "pdf",
        "qr", "sms", "gov", "eu", "sim", "dpa", "eett", "gdpr", "efka", "aade", "amea")

    fun reading(text: String): String? {
        val matches = words.findAll(text).filter { it.groups[1] != null }.toList()
        val tokens = matches.map { it.value.lowercase() }
        if (tokens.any { it in english }) return null
        val score = tokens.count { it in cues || it in forms || GreekTextNormalizer.greeklishSpelling(it) != null }
        if (score < 2 || score * 5 < tokens.size) return null
        val capitals = matches.all { it.value.all(Char::isUpperCase) }
        fun adjacent(i: Int, j: Int): Boolean = j in matches.indices &&
            text.substring(matches[minOf(i, j)].range.last + 1, matches[maxOf(i, j)].range.first).isBlank()
        val result = StringBuilder(text.length)
        var from = 0
        for ((i, match) in matches.withIndex()) {
            result.append(text, from, match.range.first)
            from = match.range.last + 1
            val word = tokens[i]
            val raw = match.value
            val previous = if (adjacent(i, i - 1)) tokens[i - 1] else null
            val next = if (adjacent(i, i + 1)) tokens[i + 1] else null
            val spelling = when {
                word in keep || word in acronyms || (!capitals && raw.length > 1 && raw.all(Char::isUpperCase)) -> raw
                word == "tis" -> if (next != null && (next.endsWith("es") || next.endsWith("eis"))) "τις" else "της"
                word == "poso" -> if (previous in articles) "ποσό" else "πόσο"
                word == "posa" -> if (previous in setOf("ta", "sta", "auta")) "ποσά" else "πόσα"
                word == "pote" -> when {
                    next in negatives || previous in negatives -> "ποτέ"
                    previous == null || previous in setOf("apo", "mexri", "pote", "gia") -> "πότε"
                    else -> "ποτε" // Ambiguous. Leave the stress open.
                }
                else -> forms[word] ?: GreekTextNormalizer.greeklishSpelling(word) ?: GreekSpelling.restore(read(word))
            }
            result.append(spelling)
        }
        return result.append(text, from, text.length).toString()
    }
}

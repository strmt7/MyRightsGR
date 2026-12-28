package gr.myrights.app.ui

import gr.myrights.retrieval.GreekTextNormalizer

// A reading aid for the model. Never replace the transcript or use a phonetic guess as a case fact.
internal object Greeklish {
    private val words = Regex("""(?<![\p{L}\d@./])[a-zA-Z]+(?![\p{L}\d@/]|[.]\w)""")
    private val cues = setOf("mou", "sou", "mas", "sas", "kai", "alla", "apo", "pou", "gia", "den", "tha",
        "exw", "exo", "thelw", "thelo", "mporo", "mporw", "eimai", "einai", "eixa", "eipa", "itan", "pira",
        "pio", "ksana", "apla", "syntomo", "sintomo", "alliws", "allios", "egine", "pos", "pws", "ti", "poios", "poia", "posoi", "poses", "posa", "posous", "mipos", "pote", "etsi", "se", "na", "sta", "ston",
        "stin", "sto", "ton", "tin", "tou", "tis", "ena", "mia", "oxi", "nai", "epeidi", "otan", "meta")
    private val english = setOf("the", "and", "can", "my", "please", "this", "you", "your", "what", "when",
        "where", "why", "how", "was", "have", "want", "is", "are", "for", "do", "did", "with", "here")
    private val keep = setOf("email", "mail", "sms", "online", "courier", "refund", "chat", "app", "bank",
        "wifi", "internet", "pdf", "pin", "delivery", "tracking", "support", "ticket", "service")
    // Frequent non-phonetic spellings that change the meaning of common requests.
    private val forms = mapOf("pio" to "πιο", "syntoma" to "σύντομα", "sintoma" to "σύντομα",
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
        "akoma" to "ακόμα", "pote" to "πότε", "apantisi" to "απάντηση", "poso" to "πόσο")
    private val pairs = mapOf("th" to "θ", "ch" to "χ", "ks" to "ξ", "ps" to "ψ", "ou" to "ου",
        "ai" to "αι", "ei" to "ει", "oi" to "οι", "mp" to "μπ", "nt" to "ντ", "tz" to "τζ",
        "gk" to "γκ", "av" to "αυ", "eu" to "ευ", "ef" to "ευ")
    private val alphabet = "αβψδεφγηιξκλμνοπκρστυβωχυζ"

    private fun read(word: String): String {
        forms[word]?.let { return it }
        if (word == "h" || word == "i") return "η"
        val known = GreekTextNormalizer.tokenize(word).lastOrNull()
        if (known != null && known.any { it in 'α'..'ω' }) return known.removeSuffix("σ") + if (known.endsWith("σ")) "ς" else ""
        return buildString {
            var i = 0
            while (i < word.length) {
                val pair = if (i + 1 < word.length) pairs[word.substring(i, i + 2)] else null
                if (pair != null) {
                    append(pair)
                    i += 2
                } else {
                    append(if (word[i] == 's' && i == word.lastIndex) 'ς' else alphabet[word[i] - 'a'])
                    i++
                }
            }
        }
    }

    fun reading(text: String): String? {
        val tokens = words.findAll(text).map { it.value.lowercase() }.toList()
        if (tokens.any { it in english }) return null
        val score = tokens.count { it in cues || it in forms || GreekTextNormalizer.tokenize(it).size > 1 }
        if (score < 2 || score * 5 < tokens.size) return null
        return words.replace(text) {
            val word = it.value
            if (word.lowercase() in keep || (word.length > 1 && word.all(Char::isUpperCase))) word
            else GreekSpelling.restore(read(word.lowercase()))
        }
    }
}

package gr.myrights.app.ui

import gr.myrights.retrieval.GreekTextNormalizer

// Chat cannot address a recipient or check delivery. A request to a shop
// inside a draft is different from an instruction to this app.
private val outgoingClause = Regex("""[.!?;;\n]+""")
private val quoteOrDraft = Regex(
    """\b(?:γραψε|γραψτε|συνταξε|προσθεσε|γραφει|μεταφρασε|draft|translate|add|write|say|quote)\b"""
)

private fun command(pattern: String) = Regex("^(?:$pattern)\\b")
private val outgoingRequests = listOf(
    command(
        """(?:(?:please|could you|can you|would you|will you|i want you to|kindly) ){0,3}""" +
            """(?:submit|send(?! me\b)|(?:email|e mail|mail)(?! address\b)|contact(?! (?:details|info|information)\b)|""" +
            """file(?! (?:size|type|format)\b)|forward|phone(?! number\b)|call|lodge|notify|report)(?= .)"""
    ),
    command(
        """(?:did you |have you |you ve |you already |have you already |did you already )""" +
            """(?:submit|send|sent|email|e mail|contact|file|forward|call|lodge|report)\p{L}*|""" +
            """(?:was|has) (?:it|(?:my|the) (?:message|request|complaint|application)) (?:been )?(?:sent|filed|submitted|delivered)"""
    ),
    command(
        """(?:(?:σε |σασ )?παρακαλω )?(?:στειλ(?:ε|τε)?(?! μου\b)|στειλτο|υποβαλε|υποβαλτε|προωθησ(?:ε|τε)|""" +
            """καταθεσ(?:ε|τε)|επικοινωνησ(?:ε|τε)|παρε τηλεφωνο)|""" +
            """(?:(?:μπορεισ|μπορειτε|θελω|θα ηθελα) να |θα )(?:μου |το |τη |την |τουσ |του |τησ |τα |εσυ ){0,3}""" +
            """(?:στειλ(?:εισ|ετε)|υποβαλ(?:εισ|ετε)|καταθεσ(?:εισ|ετε)|προωθησ(?:εισ|ετε)|επικοινωνησ(?:εισ|ετε))|""" +
            """(?:το |τη |την |τουσ |του |τησ |τα |ηδη ){0,3}(?:εστειλεσ|στειλατε|υπεβαλεσ|υποβαλατε|κατεθεσεσ|καταθεσατε|""" +
            """επικοινωνησεσ|επικοινωνησατε|(?:εχεισ |εχετε )(?:στειλει|υποβαλει|επικοινωνησει))|""" +
            """(?:σταλθηκε|εσταλη|απεσταλη|υποβληθηκε)(?: (?:το |η )(?:μηνυμα|αιτηση|καταγγελια|αιτημα)|$)|""" +
            """(?:μπορεισ|μπορειτε) να καν(?:εισ|ετε) (?:μια |την? )?καταγγελια (?:για μενα|εκ μερουσ μου)"""
    ),
    command(
        """(?:(?:mporeis|boreis|mporeite|thelo) na |tha )?(?:to |ti |tin |tous |ta ){0,2}""" +
            """(?:steile|steilto|steileis|steilete|steilte|steilis|stile|stilto|stileis|stilis|esteiles|estiles|ypevales|ypebales|ypovale|ypobale)"""
    ),
    command("""(?:a mund (?:ta |te )|te lutem )?(?:dergoje|dergojeni|dergosh|dergoni|dergo|paraqit|dorezoje)"""),
    command(
        """(?:te rog |va rog )?(?:trimite|trimiteti|depune|depuneti|contacteaza|contactati)|""" +
            """(?:poti sa |puteti sa )(?:o |il |le )?(?:trimiti|trimiteti|depui|depuneti)"""
    ),
    command(
        """(?:моля |молим те )?(?:изпрати|изпратете|пошаљи|посаљи|пошаљите|поднеси|поднесите|подаи|подаите)|""" +
            """(?:можеш ли да |можете ли да )(?:го |ја |ги |га )?(?:изпратиш|изпратите|пошаљеш|пошаљете|поднесеш|поднесете)"""
    ),
    command(
        """(?:lutfen |benim ad[ıi]ma |onu |bunu |mesaj[ıi] |sikayetimi ){0,3}""" +
            """(?:gonder|gonderin|gonderir misin|gonderebilir misin|iletebilir misin|ilet|gonderdin mi)"""
    )
)

internal fun asksToAct(raw: String): Boolean {
    for (part in outgoingClause.split(raw)) {
        if (part.trimStart().firstOrNull() in listOf('«', '“', '"', '‘')) continue
        val words = GreekTextNormalizer.normalize(part)
        if (words.isEmpty()) continue
        if (outgoingRequests.any { it.containsMatchIn(words) }) return true
        if (quoteOrDraft.containsMatchIn(words)) return false
    }
    return false
}

internal fun actionLimit(language: String) = when (language) {
    "el" -> "Δεν μπορώ να στείλω μήνυμα, να υποβάλω αίτημα ή να ελέγξω αν παραδόθηκε. Αν έχετε ετοιμάσει κείμενο εδώ, ελέγξτε το και στείλτε το εσείς."
    else -> tr("I can’t send messages, submit requests or check delivery. If you’ve drafted a message here, review it and send it yourself.")
}

// Supplementary output check, independent of how the prompt was classified.
// Only a draft may repeat a first-person action from the user's account.
// Generated exchanges, guide summaries and system reminders are not evidence.
private val attributedAction = Regex(
    """\b(?:on your behalf|for you i (?:sent|submitted)|εκ μερουσ (?:σασ|σου)|για λογαριασμο (?:σασ|σου)|""" +
        """(?:i|we) (?:can|will|ll|am going to|are going to|am|m|are|re) (?:send|submit|file|contact|notify|forward|call|email|sending|submitting|contacting|filing|emailing)\b|""" +
        """θα (?:το |την? |τουσ |τα |σασ |σου ){0,2}(?:στειλω|υποβαλω|καταθεσω|επικοινωνησω|προωθησω)\b|""" +
        """(?:your |the )(?:request|complaint|form|application|email|message|report) (?:was |is |has been )?(?:successfully )?(?:sent|filed|submitted|delivered|forwarded)|""" +
        """(?:η αιτηση|η καταγγελια|το μηνυμα|το αιτημα|η αναφορα) (?:σασ |σου )?(?:εχει |ηδη |εχει ηδη )?(?:εσταλη|απεσταλη|σταλ|υποβλη|αποσταλ|καταχωρισ|προωθη)\p{L}*|""" +
        """(?:υποβληθηκε|σταλθηκε|εσταλη|απεσταλη|καταχωριστηκε|προωθηθηκε) (?:επιτυχωσ )?(?:η |το )?\p{L}+ (?:σου|σασ)|""" +
        """(?:i|we) (?:heard back|received (?:a |the )?(?:response|reply)|spoke (?:to|with))|""" +
        """(?:μου|μασ) (?:απαντησαν|επιβεβαιωσαν)|(?:μιλησα|μιλησαμε) με|""" +
        """(?:не |вече )?(?:беше |е )?изпратено успешно|(?:am sa |voi )(?:trimite|depune)|do ta dergoj|""" +
        """(?:послаћу|поднећу|изпратихме|gonderecegim)|ne emrin tuaj|in numele (?:tau|dumneavoastra)|от ваше име|у ваше име|sizin ad[ıi]n[ıi]za)\b"""
)

private val personalContact = Regex(
    """\b(?:(?:i|we) (?:have |ve |already |just |had |also |now |successfully |personally ){0,3}""" +
        """(?:sent|emailed|e mailed|mailed|submitted|filed|forwarded|contacted|phoned|called|notified|lodged|wrote to|written to|reached out to)|""" +
        """εστειλα|στειλαμε|εστειλαμε|απεστειλα|αποστειλαμε|υπεβαλα|υποβαλαμε|κατεθεσα|καταθεσαμε|επικοινωνησα|επικοινωνησαμε|""" +
        """προωθησα|προωθησαμε|εγραψα (?:στο|στη|σε|προσ)\p{L}*|(?:εχω |εχουμε )?αποστειλει|τηλεφωνησα|""" +
        """(?:εχω|εχουμε) (?:ηδη )?(?:στειλει|υποβαλει|καταθεσει|προωθησει|επικοινωνησει)|""" +
        """(?:am|v am) (?:deja )?(?:trimis|depus|contactat)|(?:e |i )?(?:dergova|kam derguar|dorezova)|""" +
        """изпратих|подадох|(?:i |e )?(?:kam dorezuar|i kam shkruar)|(?:послао|послала|поднео|поднела)(?: сам)?|gonderdim|ilettim|basvurdum)\b"""
)

// An action may be quoted only as a complete affirmative statement in a
// draft. A verb match cannot establish its recipient, object or polarity.
// Compare the unmodified user turns, never the model transcript or a prompt.
private val reportedSentence = Regex("""(?:^|(?<=[.!?;;\n]))\s*([^.!?;;\n]+)(?=[.!\n]|$)""")
private val retractsReport = Regex(
    """\b(?:correction|actually|mistake|wrong|didn t|did not|never|not true|λαθοσ|διορθωση|δεν|ουτε|τελικα|""" +
        """gabim|de fapt|грешка|нисам|yanl[ıi]s)\b"""
)
private val hypothetical = Regex(
    """\b(?:if|never|not|don t|didn t|pretend|say|said|suppose|imagine|αν|μη|μην|δεν|δε|ουτε|ποτε|υποθεσε|πεσ|""" +
        """nuk|nese|nu|daca|ако|не|eger|degil)\b"""
)

internal fun unsupportedContact(text: String, words: String, request: Dialogue): Boolean {
    if (attributedAction.containsMatchIn(words)) return true
    if (!personalContact.containsMatchIn(words)) return false
    if (!request.isDraft) return true
    val claims = outgoingClause.split(text).map(GreekTextNormalizer::normalize)
        .filter { personalContact.containsMatchIn(it) }
    if (claims.isEmpty()) return true
    val account = request.userTurns.asReversed().firstOrNull {
        val prior = GreekTextNormalizer.normalize(it)
        personalContact.containsMatchIn(prior) || retractsReport.containsMatchIn(prior)
    } ?: return true
    if (retractsReport.containsMatchIn(GreekTextNormalizer.normalize(account))) return true
    val reports = reportedSentence.findAll(account)
        .map { GreekTextNormalizer.normalize(it.groupValues[1]) }
        .filterNot { hypothetical.containsMatchIn(it) }
        .toSet()
    return !reports.containsAll(claims)
}

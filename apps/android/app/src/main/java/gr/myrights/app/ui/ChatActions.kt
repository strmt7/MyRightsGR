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
        """(?:(?:σε |σασ )?παρακαλω )?(?:στειλ(?:ε|τε)?(?! μου\b)|στειλτο|υποβαλε|υποβαλτε|προωθησ(?:ε|τε)|""" +
            """καταθεσ(?:ε|τε)|επικοινωνησ(?:ε|τε)|παρε τηλεφωνο)|""" +
            """(?:(?:μπορεισ|μπορειτε|θελω|θα ηθελα) να |θα )(?:μου |το |τη |την |τουσ |του |τησ |τα |εσυ ){0,3}""" +
            """(?:στειλ(?:εισ|ετε)|υποβαλ(?:εισ|ετε)|καταθεσ(?:εισ|ετε)|προωθησ(?:εισ|ετε)|επικοινωνησ(?:εισ|ετε))|""" +
            """(?:μπορεισ|μπορειτε) να καν(?:εισ|ετε) (?:μια |την? )?καταγγελια (?:για μενα|εκ μερουσ μου)"""
    ),
    command(
        """(?:(?:mporeis|boreis|mporeite|thelo) na |tha )?(?:to |ti |tin |tous |ta ){0,2}""" +
            """(?:steile|steilto|steileis|steilete|steilte|steilis|stile|stilto|stileis|stilis|ypovale|ypobale)"""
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
            """(?:gonder|gonderin|gonderir misin|gonderebilir misin|iletebilir misin|ilet)"""
    )
)

internal fun actionLimit(language: String) = when (language) {
    "el" -> "Δεν μπορώ να στείλω μήνυμα, να υποβάλω αίτημα ή να ελέγξω αν παραδόθηκε. Αν έχετε ετοιμάσει κείμενο εδώ, ελέγξτε το και στείλτε το εσείς."
    else -> tr("I can’t send messages, submit requests or check delivery. If you’ve drafted a message here, review it and send it yourself.")
}

// Receipt questions are not evidence of delivery. Keep physical shipments
// and questions about how to file outside this check. Resolve an ambiguous
// pronoun only when this conversation actually contains a recent draft.
private val statusIntro = Regex(
    """^(?:so |then |well |and |but |ok |αρα |και |τελικα |δηλαδη |λοιπον |επομενωσ |ara |telika |dmth |deci |значи |yani ){1,3}"""
)

private const val writtenEl = """(?:(?:το |την? |η )?(?:μηνυμα|απαντηση|γραμμα|e ?mail|μειλ|αιτημα|αιτηση|καταγγελια|αναφορα|επιστολη|φορμα)(?: μου| μασ| σασ| σου)?)"""
private const val writtenEn = """(?:(?:the |my |our |your )?(?:message|reply|e ?mail|request|letter|report|complaint|application|form|draft))"""
private const val sentEl = """(?:σταλθηκε|εσταλη|απεσταλη|υποβληθηκε|κατατεθηκε|προωθηθηκε|παραδοθηκε|εφτασε|παρεληφθη)"""
private const val receiptEl = """(?:(?:τα |το |την? )?(?:ελαβαν|παρελαβαν|πηραν|εχουν λαβει|εχουν παραλαβει))"""
private val deliveryQuestion = command(
    """(?:το |την? |τουσ |του |τησ |τα |ηδη ){0,3}(?:εστειλεσ|εστειλατε|στειλατε|υπεβαλεσ|υποβαλατε|κατεθεσεσ|καταθεσατε|επικοινωνησεσ|επικοινωνησατε|""" +
        """(?:εχεισ |εχετε )(?:ηδη )?(?:στειλει|υποβαλει|καταθεσει|προωθησει|επικοινωνησει))|""" +
        """(?:μηπωσ |ξερεισ αν |μπορεισ να (?:δεισ|ελεγξεισ) αν )?(?:$writtenEl (?:τελικα |ηδη )?(?:$sentEl|$receiptEl)|""" +
        """(?:$sentEl|$receiptEl) $writtenEl|(?:το |την? )(?:ελαβαν|παρελαβαν) η (?:μονο |απλωσ |απλα )?(?:εγραψεσ|εφτιαξεσ|συνεταξεσ|ετοιμασεσ))|""" +
        """(?:did you |have you |you ve |you already |have you already |did you already )(?:submit|send|sent|email|e mail|file|forward|lodge|report|contact|call)\p{L}*|""" +
        """(?:was|has|is) (?:$writtenEn (?:been )?(?:sent|filed|submitted|delivered|received|forwarded)|it (?:been )?(?:sent|filed|submitted|forwarded))|""" +
        """(?:(?:did|have|has) (?:they|the (?:office|recipient|company)) (?:get|receive|received|got) $writtenEn|""" +
        """did $writtenEn (?:arrive|reach)|(?:did they get|did they receive) it or (?:did you |was it )(?:only |just )?(?:write|draft|prepare|a draft))|""" +
        """(?:to |tin |ti |tous )?(?:esteiles|estiles|steilate|stilate|ypevales|ypebales)|""" +
        """(?:(?:stalthike|stal8ike|estali|ypovlithike|ypoblithike|parelavan|parelaban|elavan|elaban) (?:to |tin )?(?:minima|minyma|aitisi|e ?mail|kataggelia)|""" +
        """(?:to |i )(?:minima|minyma|aitisi|e ?mail|kataggelia) (?:stalthike|stal8ike|estali|ypovlithike|ypoblithike))|""" +
        """(?:a (?:e |ia )?dergove|a e moren (?:mesazhin|kerkesen)|(?:ai|ati) (?:trimis|depus)|au primit (?:mesajul|cererea)|""" +
        """(?:изпрати|изпратихте|подаде|подадохте) ли|получиха ли (?:съобщението|заявлението)|""" +
        """(?:да ли )?(?:си|сте) (?:послао|послала|послали|поднели)|да ли су примили (?:поруку|захтев)|""" +
        """(?:mesaj[ıi] |basvuruyu )?(?:gonderdin mi|gonderdiniz mi|iletildi mi|gonderildi mi|ulast[ıi] m[ıi]))"""
)
private val followUpReceipt = command(
    """(?:(?:μηπωσ |ξερεισ αν |μπορεισ να δεισ αν )?(?:(?:το |την? )(?:ελαβαν|παρελαβαν|πηραν|εχουν λαβει|εχουν παραλαβει)|""" +
        """$sentEl)|(?:to |tin? )(?:elavan|elaban|parelavan|parelaban|piran)|stalthike|estali|ypovlithike|""" +
        """(?:did|have) (?:they|the (?:office|recipient|company)) (?:get|receive|received|got) it|did it (?:arrive|reach)|(?:has it been|was it) (?:received|delivered)|""" +
        """a e moren|l au primit|au primit o|получиха ли (?:я|го)|да ли су (?:је |га )?примили|ald[ıi]lar m[ıi])""" +
        """(?=$| (?:η|τελικα|στο|στη|στην|στον|απο|οι|εκει|μονο|or|yet|already|from|by|at|the|to them|h|i|apo|sto|stin|telika)\b)"""
)

private val actionByAssistant = Regex("""\b(?:did you|have you|εστειλεσ|εστειλατε|υπεβαλεσ|υποβαλατε|esteiles|gonderdin mi)\b""")
private val contactClause = Regex("""([^.!?;;\n]+)([.!?;;\n]?)""")

internal enum class ContactBoundary {
    SendRequest, Status, DraftStatus;

    fun reply(language: String): String = when (this) {
        SendRequest -> actionLimit(language)
        Status, DraftStatus -> deliveryNotice(language, this == DraftStatus)
    }
}

internal fun contactBoundary(message: String, prior: List<Turn>): ContactBoundary? {
    // Look past earlier checks, not past a different model answer or guide.
    val hasDraft = prior.lastOrNull { !it.mine && (!it.standalone || it.lookup != null || it.orderCount != null) }
        ?.isDraft == true
    for ((part, end) in contactClause.findAll(message).map { it.destructured }) {
        if (part.trimStart().firstOrNull() in listOf('«', '“', '"', '‘')) continue
        val words = GreekTextNormalizer.normalize(part).replaceFirst(statusIntro, "")
        if (words.isEmpty()) continue
        // “They received the letter.” reports a fact. “Did they receive
        // the letter?” asks for a status this app cannot check.
        if ((end != "." || actionByAssistant.containsMatchIn(words)) &&
            (deliveryQuestion.containsMatchIn(words) || hasDraft && followUpReceipt.containsMatchIn(words))
        ) return if (hasDraft) ContactBoundary.DraftStatus else ContactBoundary.Status
        if (outgoingRequests.any { it.containsMatchIn(words) }) return ContactBoundary.SendRequest
        if (quoteOrDraft.containsMatchIn(words)) break
    }
    return null
}

// An unsupported claim about someone receiving a submission is as
// misleading as saying the assistant sent it. A parcel arriving, or a
// first-person receipt the user is describing, is a different event.
private val assertedReceipt = Regex(
    """\b(?:(?:they|the (?:office|recipient|company)) (?:have |has |already |just ){0,2}(?:got|received|accepted) $writtenEn|""" +
        """$writtenEn (?:has |was |has been )?(?:arrived|received)|""" +
        """(?:they (?:already )?(?:got|received) it|(?:το |την? )(?:ελαβαν|παρελαβαν))(?: ηδη)?$|""" +
        """(?:ελαβαν|παρελαβαν|εχουν λαβει|εχουν παραλαβει) $writtenEl|""" +
        """$writtenEl (?:εχει |ηδη |εχει ηδη )?(?:φτασει|εφτασε|παρεληφθη|παραδοθηκε|παραδοθει)|""" +
        """(?:au primit mesajul|e moren mesazhin|получиха съобщението|примили су поруку|mesaj[ıi] ald[ıi]lar))\b"""
)

// Describing the medium of a reply is not proof of sending anything.
// Require a single inbound description and a matching report from the user.
// No recipient, outgoing subject, further claim or free-form suffix is allowed.
private val inboundMedium = Regex(
    """(?:(?:το μηνυμα|η απαντηση|η επιστολη) (?:εφτασε|εχει φτασει) (?:με|μεσω) |""" +
        """(?:the message|the reply|the letter) (?:was received|arrived) (?:by|via) )""" +
        """(?:e ?mail|μειλ|ηλεκτρονικου ταχυδρομειου|ηλεκτρονικο ταχυδρομειο|sms|ταχυδρομικα|post|mail)"""
)
private val inboundReport = Regex(
    """\b(?:μου απαντησαν|μασ απαντησαν|ελαβα|ελαβαμε|μου εστειλαν|μασ εστειλαν|""" +
        """i received|we received|they wrote back|they replied|they sent me|they sent us)\b"""
)

private val channels = listOf(
    Regex("""\b(?:e ?mail|μειλ|eταχυδρομει\p{L}*|ηλεκτρονικ\p{L}* ταχυδρομει\p{L}*)\b"""),
    Regex("""\bsms\b"""),
    Regex("""\b(?:ταχυδρομικα|by post|by mail|via post|via mail)\b""")
)
private fun reportedMedium(words: String, request: Dialogue) = inboundMedium.matches(words) &&
    request.userTurns.lastOrNull()?.let { message ->
        val report = GreekTextNormalizer.normalize(message)
        inboundReport.containsMatchIn(report) &&
            channels.singleOrNull { it.containsMatchIn(report) }?.containsMatchIn(words) == true &&
            !hypothetical.containsMatchIn(report) &&
            !retractsReport.containsMatchIn(report) && message.trimEnd().lastOrNull() !in listOf('?', ';', ';')
    } == true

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
        """(?:εχω|εχουμε) (?:ηδη )?(?:στειλει|υποβαλει|καταθεσει|προωθησει|επικοινωνησει|επικοινωνησει)|""" +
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
    if (assertedReceipt.containsMatchIn(words) && !reportedMedium(words, request)) return true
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

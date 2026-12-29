package gr.myrights.retrieval

/**
 * Search-only vocabulary. Each alias is a whole word and points to one
 * catalog term, never a procedure, a sector, or a confirmed answer.
 * The caller retains the original words for matching whole titles and phrases.
 */
internal object TopicVocabulary {
    private fun words(text: String) = GreekTextNormalizer.normalize(text).split(' ')

    // Useful context once a topic matches, too broad to select one alone.
    private val generic = words(
        "καταγγελία παράπονο εταιρεία χρέωση λογαριασμός βλάβη πάροχος αποζημίωση υπηρεσία " +
            "χαμένο κατεστραμμένο ακύρωση πρόσβαση διόρθωση διαρροή τιμή χώρα εσύ " +
            "πακέτο πακέτα package packages fee calls collection online distance help apathy " +
            "σπίτι άδεια δώρο όρος unfair διασυνοριακή διακοπές"
    ).toSet()

    // Neither a venue nor a timing problem names the subject of a complaint.
    // In particular a cancelled service need not involve a ferry. Exact
    // procedure titles are still matched separately by the retriever.
    private val ambiguousPhrases = listOf(
        "σούπερ μάρκετ", "ματαίωση δρομολογίου", "καθυστέρηση αναχώρησης",
        "καθυστερημένη άφιξη", "πρόωρη αναχώρηση", "departure delay", "early departure"
    ).map(GreekTextNormalizer::searchWords).toSet()

    fun isSpecific(keyword: List<String>): Boolean = when (keyword.size) {
        0 -> false
        1 -> keyword.single() !in generic
        else -> keyword !in ambiguousPhrases && keyword.none { it.all(Char::isDigit) }
    }

    private val aliases = buildMap {
        fun group(term: String, variants: String) {
            val keyword = GreekTextNormalizer.normalize(term)
            for (variant in words(variants)) put(variant, keyword)
        }

        group("αγορά", "αγορές αγόρασα αγοράσαμε αγόρασαν agorasa agores shopping bought")
        group("παραγγελία", "παραγγελίες παραγγελίας παρήγγειλα παράγγειλα paraggelia paragelia pariggeila ordered")
        group("κατάστημα", "καταστήματα μαγαζί μαγαζιά magazi store shops")
        group("προϊόν", "προϊόντος προϊόντα proion proionta products")
        group("χάλασε", "χάλασαν χαλασμένο χαλασμένη χαλασμένα xalasan xalasmeno broke")
        group("εγγύηση", "εγγύησης eggiisi eggyisi")
        group("υπαναχώρηση", "υπαναχώρησης υπαναχωρήσω ipanaxorisi ypanachorisi")
        group("δέμα", "δέματα δέματος δεμάτων δεματάκι demata dematos demataki parcels shipment shipments")
        group("courier", "κούριερ κούριερς ταχυμεταφορές ταχυμεταφορά kurier")

        group("τηλεπικοινωνίες", "τηλεπικοινωνία τηλεφωνία τηλεφωνίας tilefonia telecoms landline")
        group("κινητή", "κινητής kiniti kinitis mobile")
        group("ίντερνετ", "wifi broadband fibre adsl vdsl")
        group("ρεύμα", "ρεύματος reuma reyma reymatos revmatos")
        group("αέριο", "αερίου aerio aeriou")
        group("νερό", "νερού nerou neroy")
        group("ύδρευση", "ύδρευσης ydrefsis idrefsi")
        group("τράπεζα", "τράπεζες τράπεζας τραπεζών trapezes trapezas trapezon banks banking")
        group("κάρτα", "κάρτες κάρτας χρεωστική πιστωτική karta kartas card cards")
        group("δάνειο", "δανείου δάνεια δανείων daneia daneiou loans mortgage")
        group("εποπτεία", "εποπτείας epopteia oversight supervisory")
        group("ασφαλιστική", "ασφαλιστικής ασφαλιστικές ασφαλιστήριο ασφάλιση asfalistirio asfalisi insurers")

        group("εργασία", "δουλειά εργοδότης εργοδότη αφεντικό douleia ergodotis afentiko employer boss job labor")
        group("μισθός", "μισθό μισθοί μισθούς μισθού μισθοδοσία δεδουλευμένα μεροκάματα mistho misthoi dedouleumena wage wages paycheck")
        group("απόλυση", "απέλυσαν απολύθηκα apolisan apolysan apolythika dismissed sacked")
        group("υπερωρίες", "υπερωρία υπερωριών yperories iperories")
        group("αδήλωτη", "αδήλωτος αδήλωτο adiloti undeclared")
        group("δημόσιο", "δημόσια δημόσιες δημοσίου δημόσιας dimosia dimosiou council")
        group("δημόσιο", "δήμος δήμο δήμου dimos dimou municipality")
        group("φόρος", "φόρο φόροι φόρων φόρου φορολογία φορολογική foro foros foroi taxes")
        group("σύνταξη", "σύνταξης συντάξεις syntaksi sintaksi syntaxis pensions")
        group("εισφορές", "εισφορών ένσημα ενσήμων eisfores ensima")
        group("τρόφιμα", "τρόφιμο τροφίμων ληγμένο ληγμένη ληγμένα σάπιο trofimo ligmeno ligmena")
        group("πολεοδομία", "δόμηση οικοδομή οικοδομής πολεοδομίας poleodomia construction")
        group("αυθαίρετο", "αυθαίρετα αυθαίρετη αυθαιρεσία afthaireto aythaireto authaireto")
        group("απάτη", "απάτης απάτες εξαπάτηση εξαπάτησαν ξεγέλασαν eksapatisan exapatisan scammed scammer scams")
        group("privacy", "απόρρητο δεδομένα δεδομένων dedomenon")
        group("κάμερες", "κάμερα κάμερας καμερών kamera kameres camera cameras cctv βιντεοεπιτήρηση βιντεοεπιτήρησης")
        group("πλατφόρμα", "πλατφόρμες πλατφόρμας πλατφορμών platforma platformes")
        group("τηλεμάρκετινγκ", "τηλεπωλήσεις τηλεπωλήσεων τηλεπώληση robocall robocalls tilemarketing")
        group("eurodac", "ευρωντάκ eurodak")
        group("schengen", "σένγκεν schenghen sengken")

        group("πτήση", "πτήσεις πτήσης πτήσεων αεροπλάνο αεροπορικά αεροπορικής ptisi ptisis ptiseis aeroplano plane flights airlines")
        group("πλοίο", "πλοίου πλοία πλοίων καραβιού καράβια ακτοπλοϊκή ploiou ploia karaviou ferries")
        group("τρένο", "τρένα τρένου τραίνο τραίνα προαστιακός προαστιακού trena trenou traino trains railway")
        group("λεωφορείο", "λεωφορεία λεωφορείου λεωφορείων leoforio leoforeiou leoforeia buses coaches")
        group("ταξιδιωτικό", "ταξιδιωτικά ταξιδιωτικού ταξίδι ταξιδιού διακοπών ταξίδια taxidi diakopon holiday vacation tour")
        group("ενοίκιο", "ενοικίου ενοίκια νοίκι σπιτονοικοκύρης ιδιοκτήτης εκμισθωτής μισθωτής ενοικιαστή enoikiou noiki spitonoikokyris landlord tenant renting rental")
        group("ασθενής", "ασθενή ασθενούς ασθενείς astheni patients ανασφάλιστος ανασφάλιστη uninsured")
        group("νοσοκομείο", "νοσοκομείου νοσοκομεία νοσηλεία nosokomeiou hospitals")
        group("σύμβαση", "σύμβασης συμβάσεις συμβολαίου symvasis symvaseis simvasi contracts")
        group("όροι", "όρους όρων oroi orous")
        group("γεωγραφικός", "γεωγραφικό γεωγραφικού geografiko geoblocked")
        group("αποκλεισμός", "αποκλεισμού apokleismos")
        group("εισπρακτική", "εισπρακτικές εισπρακτικής εισπρακτικών eispraktikes ispraktiki")
        group("οφειλή", "οφειλών χρέος χρέη ofeiles xreos xrei debts")
    }

    private val delivery = words(
        "δέμα courier κούριερ χάθηκε χαμένο ήρθε έφτασε παρέλαβα παραδόθηκε παράδοση " +
            "xathike irthe parelava lost damaged missing arrived delivered delivery shipment tracking"
    ).toSet()

    // A channel on its own says little. Match a nearby purpose in either
    // order, including inflected nouns and Greeklish. Keep such expansions
    // local to search and out of emergency detection, case facts and speech.
    private val promotion = words(
        "διαφημίσεις διαφήμιση διαφημιστική διαφημιστικό διαφημιστικά διαφημιστικές διαφημιστικών " +
            "προωθητικό προωθητικά προωθητική προωθητικές πωλήσεις " +
            "diafimiseis diafimisi diafimish diafimises diafimisis " +
            "diafimistika diafimistikes spam sales marketing unsolicited promotional adverts advertising ads"
    ).toSet()
    private val voice = words(
        "τηλέφωνο τηλέφωνα τηλεφώνημα τηλεφωνήματα καλούν κάλεσαν καλούνε τηλεφωνούν τηλεφωνούνε " +
            "κλήσεις κλήση κλήσεων κλήσης τηλεφωνική τηλεφωνικές tilefono tilefona tilefonimata kliseis " +
            "kaloun kalesan tilefonoun call calls called calling robocall robocalls"
    ).toSet()
    private val message = words(
        "μήνυμα μηνύματα μαιλ μέιλ email emails sms text texts messages newsletter newsletters " +
            "minyma minima minimata minymata mail mails"
    ).toSet()
    private val moderation = words(
        "removed suspended banned blocked deleted censored moderating moderation reporting reported " +
            "κατέβασαν διέγραψαν απέκλεισαν αφαίρεσαν αναφορά περιορισμό"
    ).toSet()
    private val online = words("post posts platform platforms upload uploads αναρτήσεις ανάρτηση ανάρτησης δημοσίευση").toSet()

    private fun near(input: List<String>, left: Set<String>, right: Set<String>): Boolean {
        val radius = 4
        var a = -radius - 1
        var b = -radius - 1
        for ((i, term) in input.withIndex()) {
            if (term in left) a = i
            if (term in right) b = i
            if (a != b && i - a <= radius && i - b <= radius) return true
        }
        return false
    }

    // Phrases use the same normalized positions as the input. Avoid matching
    // isolated words like "data" (mobile data) or "public" (public transport).
    private val phrases = mapOf(
        "personal data" to "privacy", "personal information" to "privacy",
        "delete data" to "privacy", "public service" to "δημόσιο",
        "public services" to "δημόσιο", "δημόσια αρχή" to "δημόσιο",
        "eu shopping" to "geoblocking", "αγορές εε" to "geoblocking",
        "δεν έχω σήμα" to "τηλεπικοινωνίες", "χωρίς ένσημα" to "αδήλωτη",
        "at work" to "εργασία", "working hours" to "εργασία",
        "χωρίς ασφάλιση" to "ασθενής", "without insurance" to "ασθενής"
    ).mapKeys { GreekTextNormalizer.searchWords(it.key).joinToString(" ") }
        .mapValues { GreekTextNormalizer.normalize(it.value) }

    fun terms(words: List<String>, phrase: String): Set<String> = buildSet {
        for (word in words) add(aliases[word] ?: word)
        if (words.singleOrNull() == "work") add("labour")
        if (near(words, voice, promotion)) add("telemarketing")
        if (near(words, message, promotion)) add("spam")
        if (near(words, online, moderation)) add("dsa")
        for ((key, term) in phrases) if (" $key " in phrase) add(term)
        // A package can be a parcel or a holiday. A bare word is insufficient.
        if (words.any { it == "πακετο" || it == "package" || it == "paketo" } &&
            words.any { it in delivery }) add("parcel")
    }
}

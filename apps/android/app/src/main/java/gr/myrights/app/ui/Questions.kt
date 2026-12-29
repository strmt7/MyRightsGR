package gr.myrights.app.ui

import gr.myrights.app.R
import androidx.compose.ui.res.stringResource

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import gr.myrights.domain.*
import gr.myrights.retrieval.LocalBm25Retriever
import gr.myrights.rules.*

internal data class Choice(val id: String, val el: String, val en: String)
internal data class Question(val key: String, val el: String, val en: String, val options: List<Choice> = emptyList())

internal val questions = listOf(
    Question("ferry_issue", "Τι συνέβη με το πλοίο;", "What happened on your ferry trip?", listOf(
        Choice("cancel", "Το δρομολόγιο ακυρώθηκε", "The sailing was cancelled"),
        Choice("departure", "Το πλοίο έφυγε με καθυστέρηση", "The ferry left late"),
        Choice("arrival", "Φτάσαμε με καθυστέρηση", "We arrived late")
    )),
    Question("rail_issue", "Τι συνέβη με το τρένο;", "What happened on your train journey?", listOf(
        Choice("cancel", "Το δρομολόγιο ακυρώθηκε", "My train was cancelled"),
        Choice("delay", "Το τρένο καθυστέρησε", "My train was delayed"),
        Choice("connection", "Έχασα την ανταπόκριση", "I missed my connection")
    )),
    Question("bus_issue", "Τι συνέβη με το λεωφορείο;", "What happened on your bus or coach journey?", listOf(
        Choice("cancel", "Το δρομολόγιο ακυρώθηκε", "The service was cancelled"),
        Choice("delay", "Περίμενα στον σταθμό λόγω καθυστέρησης", "I was left waiting at the station"),
        Choice("early", "Το λεωφορείο αναχώρησε πριν από την προγραμματισμένη ώρα", "It left early")
    )),
    Question("tour_issue", "Τι πρόβλημα αντιμετωπίσατε στο οργανωμένο ταξίδι;", "What went wrong with your package holiday?", listOf(
        Choice("info", "Δεν ήταν σαφές τι περιλάμβανε η τιμή", "It wasn’t clear what the price included"),
        Choice("change", "Υπήρξε αλλαγή στην τιμή ή στους όρους του ταξιδιού", "The price or terms changed"),
        Choice("service", "Δεν έλαβα υπηρεσία που είχα πληρώσει", "I didn’t get a service I paid for")
    )),
    Question("lease_issue", "Τι πρόβλημα αντιμετωπίζετε με το ακίνητο που νοικιάζετε;", "What’s the issue with the place you rent?", listOf(
        Choice("defect", "Υπάρχει πρόβλημα στο ακίνητο", "There’s a problem with the property"),
        Choice("return", "Θέλω να παραδώσω το ακίνητο", "I’m handing the property back"),
        Choice("deposit", "Ζητώ να μου επιστραφεί η εγγύηση", "I want my deposit back")
    )),
    Question("health_issue", "Τι αφορά το αίτημά σας προς το δημόσιο νοσοκομείο;", "What do you need help with at a Greek public hospital?", listOf(
        Choice("complaint", "Θέλω να υποβάλω παράπονο", "I want to make a complaint"),
        Choice("guidance", "Θέλω να μάθω τα δικαιώματά μου ως ασθενής", "I want to know my rights as a patient"),
        Choice("access", "Χρειάζομαι περίθαλψη και δεν έχω ασφάλιση", "I need care and don’t have insurance")
    )),
    Question("terms_issue", "Ποιος όρος της σύμβασης σας προβληματίζει;", "Which part of your contract concerns you?", listOf(
        Choice("renew", "Η σύμβαση ανανεώθηκε αυτόματα", "My contract renewed automatically"),
        Choice("penalty", "Η χρέωση για την ακύρωση είναι υπερβολική", "The cancellation fee seems too high"),
        Choice("unilateral", "Η εταιρεία άλλαξε τους όρους χωρίς να συμφωνήσω", "The company changed the terms without my agreement")
    )),
    Question("geo_issue", "Τι πρόβλημα αντιμετωπίσατε κατά την αγορά σας στην ΕΕ;", "What happened when you tried to shop in the EU?", listOf(
        Choice("redirect", "Ο ιστότοπος με παρέπεμψε σε άλλο ηλεκτρονικό κατάστημα", "The website sent me to another store"),
        Choice("payment", "Το κατάστημα δεν δέχτηκε τον τρόπο πληρωμής μου", "The store wouldn’t accept my payment method"),
        Choice("pickup", "Το κατάστημα δεν δέχτηκε να παραλάβω το προϊόν από εκεί", "The store refused local collection")
    )),
    Question("debt_issue", "Τι αφορά η αναφορά σας για τις τηλεφωνικές κλήσεις;", "What happened when someone called about a debt?", listOf(
        Choice("frequency", "Δέχομαι επανειλημμένες κλήσεις", "They keep calling"),
        Choice("third", "Ενημέρωσαν τρίτο πρόσωπο για την οφειλή μου", "They told someone else about my debt"),
        Choice("hidden", "Οι κλήσεις γίνονται με απόκρυψη αριθμού", "They hid their number")
    )),
    Question("bank_supervision_issue", "Τι θέλετε να κάνετε;", "What would you like to do?", listOf(
        Choice("report", "Να αναφέρω μια πρακτική της τράπεζας για έλεγχο", "Report a banking practice to the regulator"),
        Choice("mediation", "Να λύσω τη διαφορά μου με την τράπεζα", "Resolve my own dispute with the bank")
    )),
    Question("counterparty_type", "Με ποιον έχετε τη διαφορά;", "Who is the problem with?", listOf(
        Choice("private_business", "Με επιχείρηση", "A business"),
        Choice("public_authority", "Με δημόσια υπηρεσία", "A public authority"),
        Choice("individual", "Με ιδιώτη", "A private seller or individual")
    )),
    Question("public_scope", "Ποια από τις παρακάτω περιπτώσεις αφορά η υπόθεσή σας;", "Which of these describes your situation?", listOf(
        Choice("gr", "Το πρόβλημα αφορά ελληνική δημόσια υπηρεσία", "The problem is with a Greek public authority"),
        Choice("eu_right", "Δημόσια υπηρεσία άλλης χώρας της ΕΕ ή του ΕΟΧ ενδέχεται να παραβίασε δικαίωμά μου που προβλέπει η ΕΕ",
            "An authority in another EU or EEA country may have violated my rights under EU law"),
        Choice("other", "Καμία από τις δύο", "Neither of these")
    )),
    Question("personal_purchase", "Η αγορά έγινε για προσωπική χρήση, εκτός της επαγγελματικής σας δραστηριότητας;", "Was this a personal purchase, unrelated to your work?"),
    Question("contract_channel", "Πώς κάνατε την αγορά;", "How did you buy it?", listOf(
        Choice("online", "Μέσω διαδικτύου", "Online"), Choice("distance", "Από απόσταση, π.χ. τηλεφωνικά", "Remotely, for example by phone"),
        Choice("off_premises", "Με φυσική παρουσία, εκτός καταστήματος", "In person, away from the seller’s premises"), Choice("store", "Σε κατάστημα", "In a shop")
    )),
    Question("issue_type", "Ποιο ήταν το πρόβλημα;", "What went wrong?", listOf(
        Choice("defect", "Το προϊόν είναι ελαττωματικό", "The item is faulty"), Choice("non_conformity", "Το προϊόν διαφέρει από την περιγραφή του", "The item isn’t as described"),
        Choice("warranty", "Έχω πρόβλημα με την εγγύηση", "I’m having trouble with the warranty"), Choice("digital_content", "Το πρόβλημα αφορά ψηφιακό περιεχόμενο ή εφαρμογή", "I have a problem with digital content")
    )),
    Question("privacy_issue", "Ποιο είναι το θέμα σας;",
        "What is your concern about your data?", listOf(
            Choice("rights", "Πρόσβαση, διόρθωση, διαγραφή ή άλλο δικαίωμα", "Access, correction, erasure or another data right"),
            Choice("calls", "Διαφημιστικά τηλεφωνήματα", "Marketing calls"),
            Choice("messages", "Ανεπιθύμητα διαφημιστικά email ή SMS", "Unwanted marketing emails or texts"),
            Choice("systems", "Σένγκεν, VIS, Eurodac ή ΕΚΑΝΑ", "Schengen, VIS, Eurodac or EKANA"),
            Choice("processing", "Διαρροή, κάμερες ή άλλη χρήση δεδομένων", "Data leaks, cameras or other uses of data")
        )),
    Question("privacy_system", "Ποιο σύστημα αφορά το αίτημά σας; Αν αφορά περισσότερα, ελέγξτε κάθε διαδικασία χωριστά.",
        "Which system is your request about? If it concerns more than one, check each procedure separately.", listOf(
            Choice("sis", "Σύστημα Πληροφοριών Σένγκεν (SIS)", "Schengen Information System (SIS)"),
            Choice("vis", "Θεωρήσεις εισόδου (VIS)", "Visa Information System (VIS)"),
            Choice("eurodac", "Eurodac · Βιομετρικά δεδομένα", "Eurodac · Biometric data"),
            Choice("ekana", "Εθνικός Κατάλογος Ανεπιθύμητων Αλλοδαπών (ΕΚΑΝΑ)", "Greek list of undesirable foreign nationals (EKANA)")
        )),
    Question("digital_issue", "Τι θέλετε να κάνετε στην πλατφόρμα;",
        "What do you need help with on the platform?", listOf(
            Choice("report", "Να αναφέρω περιεχόμενο που θεωρώ παράνομο", "Report content I think is illegal"),
            Choice("appeal", "Να ζητήσω επανεξέταση απόφασης της πλατφόρμας", "Ask the platform to review a decision"),
            Choice("complaint", "Να καταγγείλω παράλειψη της πλατφόρμας, π.χ. ότι δεν μπορώ να κάνω αναφορά", "Complain about the platform, for example if I can’t report content")
        )),
    Question("digital_in_greece", "Όταν προέκυψε το πρόβλημα, βρισκόσασταν στην Ελλάδα; Για νομικό πρόσωπο, είχε εγκατάσταση στην Ελλάδα;",
        "Were you in Greece when the problem arose? For a legal entity, was it established in Greece?"),
    Question("bank_request", "Τι χρειάζεστε από την τράπεζα ή τον διαχειριστή του δανείου;", "What do you need from your bank or loan servicer?", listOf(
        Choice("complaint", "Να κάνω παράπονο ή να ζητήσω μεσολάβηση", "Make a complaint or request mediation"),
        Choice("statement", "Να ζητήσω ανάλυση οφειλής από τον διαχειριστή του δανείου", "Get a debt breakdown from my loan servicer")
    )),
    Question("borrower_role", "Είστε ο δανειολήπτης ή έχετε νόμιμη εξουσιοδότηση να ενεργήσετε για λογαριασμό του;", "Are you the borrower or legally authorised to act for the borrower?"),
    Question("statement_provided", "Σας ειδοποίησαν ότι όλα τα στοιχεία είναι διαθέσιμα στον λογαριασμό σας ή σας έδωσαν τα ίδια στοιχεία εκτός συστήματος πριν από λιγότερο από έξι μήνες;", "Were you told the complete records are in your account, or did you receive the same records outside the system less than six months ago?"),
    Question("insurance_role", "Είστε ασφαλισμένος, έχετε συνάψει την ασφάλιση ή είστε δικαιούχος του ασφαλίσματος;", "Are you the insured person, the policyholder or a beneficiary of the policy?"),
    Question("prior_company_contact", "Έχετε στείλει γραπτώς το παράπονό σας στην εταιρεία;", "Have you already sent the company a written complaint?"),
    Question("finance_unresolved", "Παραμένει το πρόβλημα μετά το παράπονό σας;", "Is the issue still unresolved after your complaint?"),
    Question("insurance_goal", "Πώς θέλετε να προχωρήσετε με την ασφαλιστική;", "How would you like to take the matter further with your insurer?", listOf(
        Choice("mediation", "Να ζητήσω μεσολάβηση για να βρεθεί λύση", "Seek mediation to settle the dispute"),
        Choice("review", "Να ζητήσω έλεγχο από την Τράπεζα της Ελλάδος", "Ask the Bank of Greece to investigate")
    )),
    Question("insurance_reply_problem", "Πέρασαν 50 ημερολογιακές ημέρες χωρίς απάντηση ή λάβατε απάντηση χωρίς τεκμηρίωση;", "Did 50 calendar days pass without a reply, or did the insurer reply without giving reasons?"),
    Question("insurance_private", "Η ασφάλιση αφορά προσωπικές σας ανάγκες και όχι την επαγγελματική σας δραστηριότητα;", "Is the policy for personal use, unrelated to your work or business?"),
    Question("insurer_in_gr", "Η ασφαλιστική εταιρεία έχει την έδρα της στην Ελλάδα;", "Is the insurance company based in Greece?"),
    Question("insurance_receipt", "Έχετε νόμιμο παραστατικό για τη συναλλαγή με την ασφαλιστική;", "Do you have a valid receipt or equivalent document from the insurer?"),
    Question("insurance_in_time", "Είστε ακόμη μέσα στο έτος από τότε που μάθατε πλήρως τι έκανε ή παρέλειψε να κάνει η ασφαλιστική σε βάρος σας;", "Are you still within one year of learning the full facts about what the insurer did or failed to do that harmed you?"),
    Question("privacy_unresolved", "Η απάντηση δεν σας κάλυψε ή πέρασε η προθεσμία χωρίς απάντηση; Υπολογίστε και τυχόν παράταση που σας εξήγησαν εγκαίρως.",
        "Was the reply unsatisfactory, or has the time for a reply passed? Allow for any extension the organisation explained in time."),
    Question("energy_on_portal", "Υποβάλατε το παράπονο και στην πλατφόρμα MyRAE για την ενέργεια;",
        "Did you file the complaint on the MyRAE energy portal?"),
    Question("eett_unresolved", "Το πρόβλημα παραμένει άλυτο;", "Is the problem still unresolved?"),
    Question("telecom_reference", "Έχετε τον μοναδικό αριθμό αναφοράς που έδωσε ο πάροχος στο παράπονό σας;", "Do you have the reference number your provider gave you for this complaint?"),
    Question("postal_in_time", "Στείλατε το παράπονο μέσα σε έξι μήνες από τότε που η εταιρεία παρέλαβε το δέμα για αποστολή;", "Did you complain within six months of the company taking the parcel for delivery?"),
    Question("postal_committee", "Ζητήσατε να εξετάσει το παράπονό σας η Επιτροπή Επίλυσης Διαφορών της εταιρείας;", "Have you asked the company’s dispute resolution committee to look into your complaint?"),
    Question("unresolved", "Εξακολουθεί να υπάρχει πρόβλημα μετά την επικοινωνία σας με τον πωλητή;", "Is the problem still unresolved after you wrote to the seller?"),
    Question("seller_location", "Πού έχει την έδρα του ο πωλητής;", "Where is the seller based?", listOf(
        Choice("gr", "Ελλάδα", "Greece"), Choice("other_eu", "Άλλη χώρα της ΕΕ", "Another EU country"),
        Choice("norway", "Νορβηγία", "Norway"), Choice("iceland", "Ισλανδία", "Iceland"),
        Choice("uk", "Ηνωμένο Βασίλειο", "United Kingdom"), Choice("other", "Αλλού", "Elsewhere")
    )),
    Question("lawful_receipt", "Έχετε απόδειξη ή άλλο νόμιμο παραστατικό από τον πωλητή;", "Did the seller issue a valid receipt or equivalent document?"),
    Question("resident_gr", "Κατοικείτε στην Ελλάδα;", "Do you live in Greece?"),
    Question("purchase_proof", "Έχετε κάποιο αποδεικτικό αγοράς, όπως απόδειξη ή επιβεβαίωση παραγγελίας;", "Do you have proof of purchase such as a receipt or order confirmation?"),
    Question("court_filed", "Έχει κινηθεί δικαστική διαδικασία για την ίδια υπόθεση, ακόμη κι αν έχει ήδη ολοκληρωθεί;", "Have court proceedings ever started over this matter, even if they’ve since ended?"),
    Question("financial_proceedings", "Έχετε απευθυνθεί σε δικαστήριο ή άλλο φορέα επίλυσης διαφορών που εξετάζει ή έχει εξετάσει την υπόθεση;", "Is a court or another dispute resolution body looking into this, or has one already done so?"),
    Question("bank_applicant", "Υποβάλλετε το παράπονο ως ιδιώτης ή για επιχείρηση με ετήσιο κύκλο εργασιών έως 3 εκατομμύρια ευρώ;", "Are you applying as an individual or for a business with annual turnover of up to €3 million?"),
    Question("bank_in_time", "Είστε ακόμη μέσα στο έτος από τότε που υποβάλατε το παράπονο στον πάροχο; Μετρήστε από το παράπονο, όχι από την απάντηση.", "Are you still within one year of complaining to the provider? Count from your complaint, even if the reply came later."),
    Question("participating_provider", "Συμμετέχει το χρηματοπιστωτικό ίδρυμα στην Ελλάδα στη διαδικασία του Ελληνικού Χρηματοοικονομικού Μεσολαβητή;", "Does your financial provider in Greece take part in the Hellenic Financial Ombudsman scheme?"),
    Question("policy_or_restructuring", "Το αίτημά σας αφορά την εμπορική πολιτική του ιδρύματος ή τη ρύθμιση οφειλών;", "Is your request about the provider’s business policies or restructuring a debt?"),
    Question("pending_in_court", "Εκκρεμεί η υπόθεση σε δικαστήριο;", "Is the case currently before a court?"),
    Question("wants_anonymous", "Θέλετε να κάνετε την καταγγελία ανώνυμα;", "Do you want to report anonymously?"),
    Question("desired_outcome", "Ποιο αποτέλεσμα επιδιώκετε;", "What would you like to happen?", listOf(
        Choice("individual_redress", "Να επιλυθεί η διαφορά μου", "I’d like my own problem resolved"),
        Choice("supervisory_report", "Να ελέγξει ο αρμόδιος φορέας την πρακτική αυτή", "I’d like a regulator to look into this practice")
    )),
    Question("region", "Περιοχή ή δήμος", "Area or municipality"),
    Question("event_date", "Πότε συνέβη;", "When did it happen?")
)

internal fun topicGuides(key: String, catalog: CatalogPackage, engine: RightsGraphEngine): List<ProcedureRecord> {
    val facts = mapOf("sector" to key)
    return catalog.procedures.filter { procedure ->
        procedure.predicates.any { it.factKey == "sector" && engine.evaluatePredicate(it, facts) == TriState.TRUE }
    }
}

internal fun relevantQuestions(key: String, catalog: CatalogPackage, engine: RightsGraphEngine): List<Question> {
    val fields = topicGuides(key, catalog, engine).flatMap { it.predicates }.map { it.factKey }.toSet()
    return questions.filter { it.key in fields }.map { it.forTopic(key) }
}

internal fun Question.forTopic(topic: String): Question {
    if (key == "event_date") return when (topic) {
        "courier" -> copy(el = "Πότε παρέλαβε η εταιρεία το δέμα για αποστολή;",
            en = tr("When did the carrier receive the parcel for delivery?"))
        "flight" -> copy(el = "Για ποια ημερομηνία ήταν προγραμματισμένη η πτήση;",
            en = tr("What was the scheduled date of the flight?"))
        "consumer" -> copy(el = "Πότε παραλάβατε το προϊόν ή συνάψατε τη σύμβαση για την υπηρεσία;",
            en = tr("When did you receive the goods or enter into the service contract?"))
        "tax" -> copy(el = "Πότε σας κοινοποιήθηκε η πράξη ή πότε συντελέστηκε η παράλειψη;",
            en = tr("When were you notified of the tax decision, or when did the omission occur?"))
        "social_security" -> copy(el = "Πότε σας κοινοποιήθηκε η απόφαση του e-ΕΦΚΑ;",
            en = tr("When were you notified of the e-EFKA decision?"))
        else -> this
    }
    if (key != "prior_company_contact") return this
    val target = when (topic) {
        "telecom" -> "στον πάροχο τηλεφωνίας ή διαδικτύου" to tr("your phone or internet provider")
        "courier" -> "στην εταιρεία που ανέλαβε την αποστολή" to tr("the parcel company")
        "banking" -> "στην τράπεζα ή στον πάροχο της υπηρεσίας" to tr("your bank or financial provider")
        "energy" -> "στον πάροχο ή στον διαχειριστή του δικτύου" to tr("your supplier or network operator")
        "flight" -> "στην αεροπορική εταιρεία" to tr("the airline")
        "consumer" -> "στον πωλητή" to tr("the seller")
        "insurance" -> return copy(el = "Υποβάλατε γραπτή αιτίαση στην ασφαλιστική; Η αναγγελία ζημιάς ή η αίτηση αποζημίωσης από μόνη της δεν αρκεί.",
            en = tr("Have you made a formal complaint in writing to the insurer? Reporting a loss or filing a claim alone doesn’t count."))
        "privacy" -> return copy(el = "Έχετε ήδη υποβάλει το αίτημά σας στον οργανισμό που χρησιμοποιεί τα δεδομένα σας;",
            en = tr("Have you already made this request to the organisation that uses your data?"))
        else -> return this
    }
    return copy(el = "Έχετε ήδη στείλει το παράπονό σας γραπτώς ${target.first};",
        en = tr("Have you written to {0} about the problem?", target.second))
}

@Composable
private fun StepBack(label: String, back: () -> Unit) {
    TextButton(back, contentPadding = PaddingValues(horizontal = 4.dp)) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

@Composable
private fun DetailEntry(field: Question, editor: TextFieldState, greek: Boolean) {
    val value = editor.text.toString()
    val isDate = field.key == "event_date"
    val badDate = isDate && value.isNotEmpty() && canonicalDate(value) == null
    val question = if (greek) field.el else tr(field.en)
    // Floating labels can clip the actual event being requested on narrow devices.
    if (isDate) Text(question, style = fonts.titleMedium, modifier = Modifier.semantics { heading() })
    OutlinedTextField(
        // A pasted date with trailing digits must fail validation rather than
        // silently turning its first ten characters into a different date.
        state = editor,
        inputTransformation = InputTransformation.maxLengthReject(120),
        modifier = Modifier.fillMaxWidth().testTag("detail-" + field.key).semantics {
            if (isDate) contentDescription = question
        },
        label = { Text(if (!isDate) question else if (greek) "Ημερομηνία" else tr("Date")) }, lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(showKeyboardOnFocus = false),
        shape = MaterialTheme.shapes.medium,
        isError = isDate && badDate, supportingText = if (isDate) {
            { Text(when {
                badDate && greek -> "Ελέγξτε την ημερομηνία. Γράψτε πρώτα την ημέρα, π.χ. 21/3/2026."
                badDate -> tr("Check the date. Enter the day first, for example 21/3/2026.")
                greek -> "Ημέρα, μήνας, έτος. Π.χ. 21/3/2026."
                else -> tr("Day/month/year, for example 21/3/2026.")
            }) }
        } else null
    )
}

@Composable
internal fun ConfirmDetail(
    state: Intake, field: Question, greek: Boolean, suggestion: String? = null, confirmed: (String) -> Unit = {}
) {
    // Keep the result stable until the user finishes typing and confirms.
    val editor = remember(state, state.sector, field.key, state.answers[field.key], suggestion) {
        TextFieldState(suggestion ?: state.answers[field.key].orEmpty())
    }
    DetailEntry(field, editor, greek)
    val entry = editor.text.toString()
    val valid = if (field.key == "event_date") canonicalDate(entry) != null else entry.isNotBlank()
    Primary(stringResource(R.string.next_step), valid) {
        confirmed(entry.trim())
        state.answer(field.key, entry.trim())
    }
}

@Composable
internal fun Details(state: Intake, greek: Boolean, catalog: CatalogPackage, engine: RightsGraphEngine,
    back: () -> Unit, next: () -> Unit) {
    val sector = state.sector ?: return
    val fields = remember(sector, catalog) { relevantQuestions(sector.key, catalog, engine) }
        .filter { field -> state.isRelevant(field.key) }
    val date = state.answers["event_date"].orEmpty()
    val badDate = date.isNotEmpty() && canonicalDate(date) == null
    LazyColumn(Modifier.fillMaxSize().testTag("guide-page"), contentPadding = pageInsets, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            StepBack(stringResource(R.string.all_topics), back)
            if (LocalLanguage.current !in listOf("el", "en")) Text(stringResource(R.string.partial), style = fonts.bodySmall)
            Heading(sector.localized(), if (fields.isEmpty()) {
                if (greek) "Μπορείτε να προχωρήσετε χωρίς άλλες απαντήσεις." else tr("You can continue without answering any more questions.")
            } else if (greek) "Απαντήστε στις ερωτήσεις που μπορείτε. Αν δεν γνωρίζετε κάτι, αφήστε το κενό." else tr("Answer what you can. It’s fine to leave questions blank."))
        }
        items(fields, key = { it.key }) { field ->
            val title = if (greek) field.el else tr(field.en)
            val value = state.answers[field.key]
            when (field.key) {
                "event_date", "region" -> DetailEntry(field, state.detail(field.key), greek)
                else -> Panel(Modifier.testTag("question-" + field.key).then(
                    if (LocalOptions.current.reduceMotion) Modifier else Modifier.animateItem()
                )) {
                    Text(title, style = fonts.titleMedium, modifier = Modifier.semantics { heading() })
                    if (field.key == "participating_provider") {
                        Text(if (greek) "Στην ιστοσελίδα του Μεσολαβητή θα βρείτε τις προϋποθέσεις και τα ιδρύματα που συμμετέχουν."
                            else tr("The Ombudsman’s website lists the criteria and participating providers."), style = fonts.bodySmall)
                        ReferenceLink("src_hobis_scope", catalog, greek)
                    }
                    AnswerChoices(field, value, greek) { state.answer(field.key, it) }
                }
            }
        }
        item { Primary(stringResource(R.string.next_step), !badDate, next) }
        item { BrowseCategory(sector, catalog, engine, greek) }
    }
}

private fun Choice.label(greek: Boolean) = if (greek) el else tr(en)

@Composable
internal fun AnswerChoices(field: Question, value: String?, greek: Boolean, answer: (String) -> Unit) {
    val yes = stringResource(R.string.yes_answer)
    val no = stringResource(R.string.no_answer)
    val unsure = stringResource(R.string.unknown_answer)
    val choices = remember(field, yes, no, unsure) {
        field.options.ifEmpty { listOf(Choice("true", yes, yes), Choice("false", no, no)) } +
            Choice("", unsure, unsure)
    }
    if (field.options.size < 4) {
        RadioChoices(choices, value, greek, field.options.isNotEmpty(), answer)
        return
    }

    // Longer lists should not push the remaining questions several screens away.
    val title = if (greek) field.el else tr(field.en)
    val current = choices.firstOrNull { it.id == value }
    var picking by remember(field) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(MaterialTheme.shapes.small)
        .background(if (current == null) colors.surfaceVariant else colors.primaryContainer)
        .clickable(role = Role.Button, onClickLabel = title) { picking = true }
        .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        val color = if (current == null) colors.onSurfaceVariant else colors.onPrimaryContainer
        Text(current?.label(greek) ?: if (greek) "Επιλέξτε απάντηση" else tr("Choose an answer"),
            Modifier.weight(1f), color = color, style = fonts.labelLarge)
        Icon(Icons.Outlined.ExpandMore, null, tint = color)
    }
    if (picking) {
        AppDialog(onDismissRequest = { picking = false }) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surface) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp)
                    .semantics { paneTitle = title }, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(title, Modifier.semantics { heading() }, style = fonts.titleLarge)
                    RadioChoices(choices, value, greek, true) { selected ->
                        answer(selected)
                        picking = false
                    }
                    TextButton(onClick = { picking = false }, modifier = Modifier.align(Alignment.End)) {
                        Text(if (greek) "Άκυρο" else tr("Cancel"))
                    }
                }
            }
        }
    }
}

@Composable
private fun RadioChoices(
    choices: List<Choice>, value: String?, greek: Boolean, stacked: Boolean, answer: (String) -> Unit
) {
    val fullWidth = stacked || LocalDensity.current.fontScale > 1.24f
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (choice in choices) {
            val selected = choice.id == value
            val fill by animateColorAsState(if (selected) colors.primaryContainer else colors.surfaceVariant,
                animationSpec = if (LocalOptions.current.reduceMotion) snap() else tween(130), label = "choice")
            Row(Modifier.then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                .heightIn(min = 48.dp).clip(MaterialTheme.shapes.small).background(fill)
                .selectable(selected, role = Role.RadioButton) { answer(choice.id) }
                .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
                Icon(if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    null, Modifier.size(17.dp), tint = color)
                Spacer(Modifier.width(6.dp))
                Text(choice.label(greek), style = fonts.labelLarge, color = color)
            }
        }
    }
}

@Composable
internal fun Results(state: Intake, greek: Boolean, catalog: CatalogPackage, engine: RightsGraphEngine,
    retriever: LocalBm25Retriever, back: () -> Unit, emergency: () -> Unit, directory: () -> Unit,
    create: (RouteMatch, String, Map<String, String>) -> Unit) {
    val expand = LocalOptions.current.details
    val facts = state.facts()
    val result = remember(facts, state.query, catalog, greek) { engine.route(facts, retriever.search(state.query), isGreek = greek) }
    LazyColumn(Modifier.fillMaxSize().testTag("guide-page"), contentPadding = pageInsets, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            StepBack(if (!state.hasQuestions()) stringResource(R.string.all_topics) else if (greek) "Αλλαγή απαντήσεων" else tr("Change answers"), back)
            Heading(state.sector?.localized().orEmpty())
            if (LocalLanguage.current !in listOf("el", "en")) Text(stringResource(R.string.partial), style = fonts.bodySmall)
        }
        if (result.emergencyTriggered) {
            item { Primary(if (greek) "Άμεση βοήθεια · 112" else tr("Urgent help · 112"), onClick = emergency) }
        } else if (result.abstained) {
            item {
                val missing = questions.filter { it.key in result.missingCriticalFacts && state.isRelevant(it.key) }
                Panel {
                    if (missing.isEmpty()) {
                        Text(if (greek) "Δεν βρέθηκε διαδικασία για την περίπτωσή σας" else tr("We couldn’t find a match"), style = fonts.titleLarge)
                        Text(if (greek) "Μπορείτε να αλλάξετε τις απαντήσεις σας ή να δείτε πότε ισχύει κάθε διαδικασία στους οδηγούς που ακολουθούν."
                            else tr("Check your answers or consult the category guides to see when each procedure applies."))
                    } else {
                        Text(if (greek) "Χρειάζονται μερικά ακόμη στοιχεία" else tr("A few details would help"), style = fonts.titleLarge)
                        Text(if (greek) "Απαντήστε παρακάτω για να βρείτε τη διαδικασία που σας αφορά. Μπορείτε επίσης να δείτε τους οδηγούς χωρίς να απαντήσετε." else tr("There isn’t enough information to suggest a route yet. Answer what you can here."))
                        missing.forEach { raw ->
                            val field = raw.forTopic(state.sector?.key.orEmpty())
                            key(field.key) {
                                if (field.key == "event_date" || field.key == "region") {
                                    ConfirmDetail(state, field, greek)
                                } else {
                                    Text(if (greek) field.el else tr(field.en), style = fonts.titleSmall)
                                    AnswerChoices(field, state.answers[field.key], greek) { state.answer(field.key, it) }
                                }
                            }
                        }
                    }
                    state.sector?.let { BrowseCategory(it, catalog, engine, greek) }
                    OutlinedButton(directory, Modifier.fillMaxWidth()) { Text(stringResource(R.string.directory_title)) }
                }
            }
        } else {
            if (!result.catalogFresh || catalog.status == CatalogStatus.draft) item {
                Notice(result.freshnessWarning?.let { if (greek) it else tr(it) } ?: stringResource(R.string.unreviewed))
            }
            val earlier = result.earlierContactIds
            val followUps = result.eligible.filter { it.procedure.id in earlier }.flatMap { it.escalatesTo }.toSet()
            items(state.ordered(result), key = { it.procedure.id }) { match ->
                val p = match.procedure
                val authority = match.authority
                var more by remember(expand) { mutableStateOf(expand) }
                Panel {
                    if (p.id in earlier) {
                        DetailLine(Icons.Outlined.History,
                            if (greek) "Αρχική επικοινωνία" else tr("Your original complaint"),
                            if (greek) "Έχετε ήδη στείλει γραπτό παράπονο. Κρατήστε ένα αντίγραφο και την απάντηση που τυχόν λάβατε."
                            else tr("You’ve already written to the company. Keep a copy of your complaint and any reply."))
                        References(p, catalog, greek)
                        return@Panel
                    } else if (p.id in followUps) {
                        Text(if (greek) "Το επόμενο βήμα" else tr("Your next step"),
                            style = fonts.titleMedium, color = colors.primary)
                    }
                    if (p.hasAuthorityDestination) Text(if (greek) authority.nameEl else tr(authority.nameEn), style = fonts.labelMedium, color = colors.primary)
                    Text(if (greek) p.titleEl else tr(p.titleEn), style = fonts.titleLarge, modifier = Modifier.semantics { heading() })
                    Text(if (greek) p.summaryEl else tr(p.summaryEn), style = fonts.bodyMedium)
                    val information = p.channel.channelType == "information_only"
                    if (information) {
                        Text(if (greek) "Ο οδηγός είναι ενημερωτικός. Η εφαρμογή δεν υποβάλλει αίτημα."
                            else tr("For information only. Nothing is sent from here."), style = fonts.labelMedium, color = colors.primary)
                        (if (greek) p.exclusionsEl else p.exclusionsEn.map { tr(it) }).forEach { Notice(it) }
                    }
                    if (p.reviewStatus != "reviewed" && catalog.status != CatalogStatus.draft) Text(if (greek) "Σε αναμονή νομικού ελέγχου" else tr("Awaiting legal review"),
                        color = colors.tertiary, style = fonts.labelMedium)
                    match.warnings.filterNot { it == result.freshnessWarning }.forEach { Notice(if (greek) it else tr(it)) }
                    val walk = currentWalkthrough(p, catalog)
                    GuideAdvice(p, catalog, greek, walk)
                    val expandedLabel = if (greek) "Αναπτυγμένο" else tr("Expanded")
                    val collapsedLabel = if (greek) "Συμπτυγμένο" else tr("Collapsed")
                    TextButton({ more = !more }, modifier = Modifier.semantics {
                        stateDescription = if (more) expandedLabel else collapsedLabel
                    }, contentPadding = PaddingValues(horizontal = 2.dp)) {
                        Text(if (greek) "Προϋποθέσεις, έγγραφα και πηγές" else tr("Requirements, documents and sources"), Modifier.weight(1f))
                        DisclosureArrow(more)
                    }
                    if (!more) ReadingLinks(p, catalog, greek, walk)
                    Disclosure(more) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!information) (if (greek) p.exclusionsEl else p.exclusionsEn.map { tr(it) }).forEach { Text(it, style = fonts.bodyMedium) }
                            Text(if (greek) "Έγγραφα και αποδεικτικά στοιχεία" else tr("What to gather"), style = fonts.titleSmall)
                            (if (greek) p.evidenceChecklistEl else p.evidenceChecklistEn.map { tr(it) }).forEach { Text("• $it", style = fonts.bodyMedium) }
                            References(p, catalog, greek, walk)
                        }
                    }
                    Primary(if (greek) "Αποθήκευση υπόθεσης" else tr("Save case")) { create(match, state.query, facts) }
                }
            }
            state.sector?.let { sector -> item { BrowseCategory(sector, catalog, engine, greek) } }
        }
    }
}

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
    Question("flight_route", "Ποια ήταν η διαδρομή σας;", "Which route did you take?", listOf(
        Choice("gr", "Αναχώρηση από την Ελλάδα", "From Greece"),
        Choice("eu", "Αναχώρηση από άλλη χώρα της ΕΕ", "From another EU country"),
        Choice("to_gr", "Από χώρα εκτός ΕΕ προς την Ελλάδα με εταιρεία της ΕΕ", "From outside the EU to Greece on an EU airline"),
        Choice("to_eu", "Από χώρα εκτός ΕΕ προς άλλη χώρα της ΕΕ με εταιρεία της ΕΕ", "From outside the EU to another EU country on an EU airline"),
        Choice("foreign", "Από χώρα εκτός ΕΕ προς την ΕΕ με εταιρεία εκτός ΕΕ", "From outside the EU to the EU on a non-EU airline"),
        Choice("outside", "Και τα δύο αεροδρόμια εκτός ΕΕ", "Both airports outside the EU"),
        Choice("connection", "Ανταπόκριση με ενιαία κράτηση και αναχώρηση από την ΕΕ", "Connecting flights on one booking, starting in the EU"),
        Choice("special", "Ισλανδία, Νορβηγία, Ελβετία ή έδαφος με ειδικό καθεστώς", "Iceland, Norway, Switzerland or a territory with special rules")
    )),
    Question("flight_issue", "Τι συνέβη με την πτήση;", "What happened to your flight?", listOf(
        Choice("delay", "Η πτήση καθυστέρησε", "My flight was delayed"),
        Choice("cancel", "Η εταιρεία ακύρωσε την πτήση ή τη μετέφερε πάνω από 1 ώρα νωρίτερα", "The airline cancelled the flight or brought it forward by more than 1 hour"),
        Choice("refused", "Δεν επιβιβάστηκα στην πτήση μου", "I didn’t board my flight"),
        Choice("downgrade", "Άλλαξαν τη θέση μου ή την κατηγορία του εισιτηρίου μου", "I was moved to a lower class or a different seat"),
        Choice("earlier", "Η αναχώρηση μεταφέρθηκε έως και 1 ώρα νωρίτερα", "The flight was brought forward by up to 1 hour"),
        Choice("own", "Ακύρωσα εγώ το εισιτήριο", "I cancelled my ticket myself")
    )),
    Question("arrival_delay", "Πότε φτάσατε σε σχέση με την προγραμματισμένη ώρα άφιξης;", "How late did you arrive compared with the scheduled arrival time?", listOf(
        Choice("under", "Με καθυστέρηση μικρότερη από 3 ώρες", "Less than 3 hours late"),
        Choice("long", "Με καθυστέρηση 3 ωρών ή περισσότερο", "3 hours late or more"),
        Choice("waiting", "Περιμένω ακόμη να αναχωρήσω", "I’m still waiting to leave"),
        Choice("skipped", "Δεν ταξίδεψα με την πτήση που καθυστέρησε", "I didn’t take the delayed flight")
    )),
    Question("cancel_notice", "Πόσο πριν από την αρχική ώρα αναχώρησης σας ειδοποίησαν;", "How much notice did you get before the original departure time?", listOf(
        Choice("early", "Τουλάχιστον 14 ημέρες πριν", "At least 14 days before departure"),
        Choice("week", "Από 7 έως λιγότερες από 14 ημέρες πριν", "At least 7 but less than 14 days before departure"),
        Choice("late", "Λιγότερες από 7 ημέρες πριν ή χωρίς προειδοποίηση", "Less than 7 days before departure or without notice")
    )),
    Question("replacement_week", "Σας πρότειναν πτήση που θα έφευγε το πολύ 2 ώρες νωρίτερα και θα έφτανε με καθυστέρηση μικρότερη από 4 ώρες;", "Were you offered a flight leaving no more than 2 hours earlier and arriving less than 4 hours late?"),
    Question("replacement_late", "Σας πρότειναν πτήση που θα έφευγε το πολύ 1 ώρα νωρίτερα και θα έφτανε με καθυστέρηση μικρότερη από 2 ώρες;", "Were you offered a flight leaving no more than 1 hour earlier and arriving less than 2 hours late?"),
    Question("boarding_reason", "Γιατί δεν επιβιβαστήκατε;", "Why didn’t you board?", listOf(
        Choice("refusal", "Ήμουν στην ώρα μου, αλλά η εταιρεία δεν με δέχτηκε", "I was on time but the airline turned me away"),
        Choice("advance", "Η εταιρεία μού είχε ήδη πει ότι δεν θα με δεχτεί", "The airline had already told me I wouldn’t be allowed to board"),
        Choice("volunteer", "Παραχώρησα τη θέση μου με αντάλλαγμα που συμφωνήσαμε", "I agreed to give up my seat in return for benefits"),
        Choice("documents", "Η εταιρεία επικαλέστηκε θέμα υγείας, ασφάλειας ή εγγράφων", "The airline cited health, safety, security or travel documents"),
        Choice("missed", "Άργησα στον έλεγχο εισιτηρίων ή στην πύλη", "I was late for check-in or boarding")
    )),
    Question("lower_class", "Ταξιδέψατε σε κατώτερη κατηγορία από αυτήν που πληρώσατε;", "Did you travel in a lower cabin class than the one you paid for?"),
    Question("ferry_service", "Τι εισιτήριο έχετε;", "What kind of ticket do you have?", listOf(
        Choice("line", "Τακτικό δρομολόγιο με συγκεκριμένη ώρα ή κάρτα πολλαπλών διαδρομών", "Scheduled sailing with a set time, or a travel pass"),
        Choice("open", "Ανοιχτό εισιτήριο, χωρίς ώρα αναχώρησης", "Open ticket with no departure time"),
        Choice("cruise", "Κρουαζιέρα", "Cruise"),
        Choice("tour", "Εκδρομή ή περιήγηση με σκάφος", "Boat excursion or sightseeing tour")
    )),
    Question("ferry_route", "Ποια διαδρομή αφορά το πρόβλημα;", "Which part of the trip went wrong?", listOf(
        Choice("gr", "Μεταξύ ελληνικών λιμανιών", "Between two Greek ports"),
        Choice("cross", "Από Ελλάδα προς άλλη χώρα ή από χώρα εκτός ΕΕ προς Ελλάδα", "From Greece to another country, or from outside the EU to Greece"),
        Choice("other_eu", "Αναχώρηση από άλλη χώρα της ΕΕ", "Departure from another EU country"),
        Choice("elsewhere", "Άλλη αναχώρηση από χώρα εκτός ΕΕ", "Another departure from outside the EU")
    )),
    Question("ferry_issue", "Τι συνέβη με το πλοίο;", "What happened on your ferry trip?", listOf(
        Choice("cancel", "Η εταιρεία ακύρωσε το δρομολόγιο", "The ferry company cancelled the sailing"),
        Choice("departure", "Το πλοίο καθυστέρησε ή περιμένω ακόμη να φύγει", "The ferry left late or I’m still waiting"),
        Choice("arrival", "Το πλοίο έφτασε αργότερα από το πρόγραμμα", "The ferry arrived later than scheduled"),
        Choice("connection", "Έχασα το επόμενο πλοίο", "I missed my connecting ferry"),
        Choice("change", "Θέλω να αλλάξω ή να ακυρώσω το εισιτήριό μου", "I want to change or cancel my ferry ticket"),
        Choice("interrupted", "Το ταξίδι διακόπηκε σε ενδιάμεσο λιμάνι", "The sailing was cut short at an intermediate port"),
        Choice("boarding", "Είχα εισιτήριο αλλά δεν επιβιβάστηκα", "I had a ticket but didn’t board the ferry"),
        Choice("complaint", "Θέλω να κάνω παράπονο ή να δω πού μπορώ να απευθυνθώ μετά", "I want to complain or take a complaint further")
    )),
    Question("ferry_choice", "Μετά την ακύρωση τι επιλέξατε;", "What did you choose after the sailing was cancelled?", listOf(
        Choice("pending", "Δεν έχω αποφασίσει ακόμη", "I haven’t decided yet"),
        Choice("rerouted", "Άλλο δρομολόγιο για τον ίδιο προορισμό", "Another route to the same destination"),
        Choice("refund", "Επιστροφή χρημάτων αντί για ταξίδι", "A refund instead of travelling")
    )),
    Question("ferry_wait", "Πόσο αργότερα έφυγε ή αναμένεται να φύγει το πλοίο;", "How late did the ferry leave, or how late is it expected to leave?", listOf(
        Choice("within", "Έως και 90 λεπτά", "90 minutes or less"),
        Choice("over", "Πάνω από 90 λεπτά", "More than 90 minutes"),
        Choice("ban", "Υπάρχει απαγορευτικό λόγω καιρού", "Sailings are suspended because of the weather")
    )),
    Question("sailing_length", "Πόσο θα διαρκούσε το ταξίδι σύμφωνα με το πρόγραμμα;", "How long was the crossing scheduled to take?", listOf(
        Choice("short", "Έως και 4 ώρες", "Up to 4 hours"),
        Choice("medium", "Πάνω από 4 έως και 8 ώρες", "More than 4 hours, up to 8 hours"),
        Choice("long", "Πάνω από 8 έως και 24 ώρες", "More than 8 hours, up to 24 hours"),
        Choice("extended", "Πάνω από 24 ώρες", "More than 24 hours")
    )),
    Question("ferry_late_short", "Πόσο αργότερα φτάσατε στον τελικό προορισμό που γράφει το εισιτήριο;", "How late did you reach the final destination on your ticket?", listOf(
        Choice("under", "Λιγότερο από 1 ώρα", "Less than 1 hour"),
        Choice("standard", "Από 1 έως και 2 ώρες", "1 to 2 hours inclusive"),
        Choice("double", "Πάνω από 2 ώρες", "More than 2 hours")
    )),
    Question("ferry_late_medium", "Πόσο αργότερα φτάσατε στον τελικό προορισμό που γράφει το εισιτήριο;", "How late did you reach the final destination on your ticket?", listOf(
        Choice("under", "Λιγότερο από 2 ώρες", "Less than 2 hours"),
        Choice("standard", "Από 2 έως και 4 ώρες", "2 to 4 hours inclusive"),
        Choice("double", "Πάνω από 4 ώρες", "More than 4 hours")
    )),
    Question("ferry_late_long", "Πόσο αργότερα φτάσατε στον τελικό προορισμό που γράφει το εισιτήριο;", "How late did you reach the final destination on your ticket?", listOf(
        Choice("under", "Λιγότερο από 3 ώρες", "Less than 3 hours"),
        Choice("standard", "Από 3 έως και 6 ώρες", "3 to 6 hours inclusive"),
        Choice("double", "Πάνω από 6 ώρες", "More than 6 hours")
    )),
    Question("ferry_late_extended", "Πόσο αργότερα φτάσατε στον τελικό προορισμό που γράφει το εισιτήριο;", "How late did you reach the final destination on your ticket?", listOf(
        Choice("under", "Λιγότερο από 6 ώρες", "Less than 6 hours"),
        Choice("standard", "Από 6 έως και 12 ώρες", "6 to 12 hours inclusive"),
        Choice("double", "Πάνω από 12 ώρες", "More than 12 hours")
    )),
    Question("ferry_late_reason", "Τι γνωρίζετε για την καθυστέρηση;", "What do you know about the delay?", listOf(
        Choice("weather", "Η εταιρεία επικαλείται κακοκαιρία", "The operator blames the weather"),
        Choice("extra", "Η εταιρεία επικαλείται έκτακτο γεγονός", "The operator says there were extraordinary circumstances"),
        Choice("known", "Είχα ενημερωθεί πριν αγοράσω το εισιτήριο", "I was told about the delay before buying my ticket"),
        Choice("other", "Άλλος λόγος ή δεν δόθηκε εξήγηση", "A different cause, or none was given")
    )),
    Question("ferry_change", "Τι ισχύει για το εισιτήριό σας;", "Which situation applies to your ferry ticket?", listOf(
        Choice("changed", "Το είχα ήδη αλλάξει μέσα στις 14 ημέρες πριν από το αρχικό ταξίδι", "I changed it in the 14 days before the original sailing"),
        Choice("force", "Δεν το είχα αλλάξει τότε και δεν μπορώ να ταξιδέψω για σοβαρό λόγο, π.χ. υγείας", "No such change. A serious event such as illness prevents me from travelling"),
        Choice("return", "Δεν το είχα αλλάξει τότε και θέλω να το επιστρέψω για άλλο λόγο", "No such change. I want to return the ticket for another reason"),
        Choice("move", "Θέλω μόνο αλλαγή δρομολογίου ή ημερομηνίας", "I just want to switch to a different sailing or date")
    )),
    Question("ferry_return", "Πόσο πριν από την αναχώρηση επιστρέφετε το εισιτήριο;", "How far ahead of departure are you returning the ticket?", listOf(
        Choice("full", "Τουλάχιστον 14 ημέρες πριν", "At least 14 days before sailing"),
        Choice("week", "Τουλάχιστον 7 αλλά λιγότερες από 14 ημέρες πριν", "At least 7 but less than 14 days before sailing"),
        Choice("half", "Τουλάχιστον 12 ώρες αλλά λιγότερες από 7 ημέρες πριν", "At least 12 hours but less than 7 days before sailing"),
        Choice("less", "Λιγότερες από 12 ώρες πριν ή μετά την αναχώρηση", "Less than 12 hours before sailing, or after departure")
    )),
    Question("ferry_boarding", "Για ποιον λόγο δεν επιβιβαστήκατε;", "Why didn’t you get on the ferry?", listOf(
        Choice("volunteer", "Παραχώρησα οικειοθελώς τη θέση μου", "I agreed to give up my place"),
        Choice("capacity", "Είχα έγκυρο εισιτήριο αλλά δεν υπήρχε χώρος για όλους", "I had a valid ticket but there wasn’t room for everyone"),
        Choice("access", "Μου ανέφεραν αναπηρία ή δυσκολία στη μετακίνηση", "The operator cited a disability or reduced mobility"),
        Choice("other", "Άλλος λόγος ή δεν μου εξήγησαν", "Another reason, or no explanation")
    )),
    Question("ferry_complaint", "Έχετε ήδη στείλει το έντυπο παραπόνων;", "Have you sent the passenger complaint form yet?", listOf(
        Choice("soon", "Όχι, είμαι ακόμη μέσα στην προθεσμία των 2 μηνών", "No, it’s still within 2 months of the trip"),
        Choice("late", "Όχι, έχουν περάσει πάνω από 2 μήνες από το δρομολόγιο", "No, the sailing was more than 2 months ago"),
        Choice("waiting", "Ναι, αλλά δεν έχουν συμπληρωθεί 2 μήνες από την παραλαβή", "Yes, the operator received it less than 2 months ago"),
        Choice("unresolved", "Ναι, πέρασαν 2 μήνες από την παραλαβή και το ζήτημα παραμένει", "Yes, 2 months have passed since receipt and the problem remains"),
        Choice("escalated", "Απευθύνθηκα και στη Λιμενική Αρχή ή στο Υπουργείο, χωρίς αποτέλεσμα", "I’ve also tried the port authority or Ministry without success")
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
        Choice("gr_eu", "Ελληνική υπηρεσία και δικαίωμα της ΕΕ που αφορά και άλλη χώρα του ΕΟΧ",
            "A Greek authority and an EU right involving another EEA country"),
        Choice("gr", "Άλλο ζήτημα με ελληνική υπηρεσία", "Another issue with a Greek authority"),
        Choice("eu_right", "Υπηρεσία άλλης χώρας του ΕΟΧ και πιθανή παραβίαση δικαιώματος της ΕΕ",
            "An authority in another EEA country and a possible breach of EU rights"),
        Choice("other", "Άλλη περίπτωση", "A different situation")
    )),
    Question("public_issue", "Ποιο είναι το πρόβλημα με την υπηρεσία;", "What is the issue with the authority?", listOf(
        Choice("ordinary", "Καθυστέρηση, απόφαση ή άλλη ενέργεια της υπηρεσίας", "A delay, a decision or something else the authority did"),
        Choice("equality", "Διάκριση σε βάρος μου", "Discrimination against me"),
        Choice("harassment", "Βία ή παρενόχληση στην εργασία μου στο Δημόσιο", "Violence or harassment at my public sector job"),
        Choice("status", "Μόνο υπηρεσιακό θέμα, όπως η αξιολόγηση ή η προαγωγή μου", "A staffing matter only, such as my appraisal or promotion"),
        Choice("independent", "Απόφαση ανεξάρτητης αρχής για θέμα της αρμοδιότητάς της", "A decision by an independent authority on its core duties")
    )),
    Question("public_proceedings", "Έχει πάει η ίδια υπόθεση σε δικαστήριο ή σε όργανο που την κρίνει με παρόμοια διαδικασία;", "Has this matter gone to court or to a body that decides cases in a similar way?", listOf(
        Choice("none", "Όχι, ή απευθύνθηκα μόνο στην ίδια υπηρεσία", "No, or I’ve only asked the same authority to reconsider"),
        Choice("pending", "Εκκρεμεί σε δικαστήριο ή άλλη δικαστική αρχή", "It’s pending before a court or another judicial authority"),
        Choice("closed", "Η δίκη τελείωσε. Το πρόβλημα με την υπηρεσία παραμένει", "The court case is over but the problem with the authority remains"),
        Choice("tribunal", "Απευθύνθηκα σε όργανο που κρίνει τη διαφορά όπως ένα δικαστήριο", "I took it to a body that decides disputes like a court"),
        Choice("judgment", "Θέλω να προσβάλω την ίδια τη δικαστική απόφαση", "I want to challenge the court ruling itself")
    )),
    Question("public_contact", "Απευθυνθήκατε ήδη στην αρμόδια υπηρεσία;", "Have you taken this up with the authority responsible?", listOf(
        Choice("first", "Δεν έχω απευθυνθεί ακόμη στην υπηρεσία", "I haven’t contacted it yet"),
        Choice("waiting", "Μόλις υπέβαλα αίτημα και περιμένω", "I’ve just made a request and I’m waiting"),
        Choice("unresolved", "Η απάντηση δεν έλυσε το πρόβλημα ή η υπηρεσία καθυστερεί", "The reply didn’t resolve it or the authority is taking too long")
    )),
    Question("omb_age", "Πόσος καιρός πέρασε από τότε που μάθατε πλήρως τι έκανε ή τι παρέλειψε η υπηρεσία;", "How long ago did you learn all the facts about what the authority did or failed to do?", listOf(
        Choice("six", "Έως 6 μήνες", "Up to 6 months"),
        Choice("year", "Πάνω από 6 και έως 12 μήνες", "Over 6 months, up to 12"),
        Choice("older", "Πάνω από 12 μήνες", "More than 12 months")
    )),
    Question("omb_appeal", "Περιμένετε ακόμη απόφαση για ενδικοφανή προσφυγή που ασκήσατε πριν από λιγότερους από 3 μήνες;", "Have you been waiting less than 3 months for a decision on a formal administrative appeal (ενδικοφανής προσφυγή)?"),
    Question("mobbing_stage", "Τι έγινε με την αναφορά για το περιστατικό στην εργασία;", "What happened with your report of the incident at work?", listOf(
        Choice("first", "Δεν έχω υποβάλει αναφορά", "I haven’t made a report"),
        Choice("recent", "Δεν έχουν περάσει 3 μήνες και δεν έχει γίνει καμία ενέργεια", "Less than 3 months have passed and no action has been taken"),
        Choice("idle", "Πέρασαν τουλάχιστον 3 μήνες χωρίς ενέργεια για την εξέτασή της", "At least 3 months have passed with no action to examine it"),
        Choice("active", "Έγιναν ενέργειες για να εξεταστεί η αναφορά", "Steps have been taken to examine the report")
    )),
    Question("personal_purchase", "Η αγορά έγινε για προσωπική χρήση, εκτός της επαγγελματικής σας δραστηριότητας;", "Was this a personal purchase, unrelated to your work?"),
    Question("contract_channel", "Πώς κάνατε την αγορά;", "How did you buy it?", listOf(
        Choice("online", "Μέσω διαδικτύου", "Online"), Choice("distance", "Από απόσταση, π.χ. τηλεφωνικά", "Remotely, for example by phone"),
        Choice("off_premises", "Με φυσική παρουσία, εκτός καταστήματος", "In person, away from the seller’s premises"), Choice("store", "Σε κατάστημα", "In a shop")
    )),
    Question("issue_type", "Ποιο ήταν το πρόβλημα;", "What went wrong?", listOf(
        Choice("defect", "Το προϊόν είναι ελαττωματικό", "The item is faulty"), Choice("non_conformity", "Το προϊόν διαφέρει από την περιγραφή του", "The item isn’t as described"),
        Choice("warranty", "Έχω πρόβλημα με την εγγύηση", "I’m having trouble with the warranty"), Choice("digital_content", "Το πρόβλημα αφορά ψηφιακό περιεχόμενο ή εφαρμογή", "I have a problem with digital content"),
        Choice("change_mind", "Άλλαξα γνώμη για την αγορά", "I changed my mind about the purchase")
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
    Question("flight_reply", "Τι έγινε αφού γράψατε στην αεροπορική εταιρεία;", "What happened after you wrote to the airline?", listOf(
        Choice("dispute", "Πήρα απάντηση, αλλά το πρόβλημα παραμένει", "The airline replied but didn’t resolve the problem"),
        Choice("unanswered", "Πέρασαν τουλάχιστον 6 εβδομάδες από την παραλαβή και δεν έχω απάντηση", "It’s been at least 6 weeks since the airline received my complaint and I haven’t heard back"),
        Choice("waiting", "Περιμένω απάντηση εδώ και λιγότερες από 6 εβδομάδες", "I’ve been waiting for a reply for less than 6 weeks"),
        Choice("settled", "Το θέμα λύθηκε", "The airline resolved the problem")
    )),
    Question("finance_unresolved", "Παραμένει το πρόβλημα μετά το παράπονό σας;", "Is the issue still unresolved after your complaint?"),
    Question("insurance_goal", "Πώς θέλετε να προχωρήσετε με την ασφαλιστική;", "How would you like to take the matter further with your insurer?", listOf(
        Choice("mediation", "Να ζητήσω μεσολάβηση για να βρεθεί λύση", "Seek mediation to settle the dispute"),
        Choice("review", "Να ζητήσω έλεγχο από την Τράπεζα της Ελλάδος", "Ask the Bank of Greece to investigate")
    )),
    Question("insurance_reply", "Τι απάντηση πήρατε από την ασφαλιστική;", "How did the insurer respond?", listOf(
        Choice("waiting", "Περιμένω ακόμη. Δεν έχουν περάσει 50 ημερολογιακές ημέρες", "I’m still waiting. It’s been less than 50 calendar days"),
        Choice("late", "Πέρασαν 50 ημερολογιακές ημέρες χωρίς απάντηση", "I didn’t get a reply within 50 calendar days"),
        Choice("unexplained", "Μου απάντησαν χωρίς να τεκμηριώσουν την απόφασή τους", "They replied without giving reasons for their decision"),
        Choice("reasoned", "Μου απάντησαν έγκαιρα και εξήγησαν την απόφασή τους", "They replied in time and explained their decision")
    )),
    Question("insurance_private", "Η ασφάλιση αφορά προσωπικές σας ανάγκες και όχι την επαγγελματική σας δραστηριότητα;", "Is the policy for personal use, unrelated to your work or business?"),
    Question("insurer_in_gr", "Η ασφαλιστική εταιρεία έχει την έδρα της στην Ελλάδα;", "Is the insurance company based in Greece?"),
    Question("insurance_receipt", "Έχετε νόμιμο παραστατικό για τη συναλλαγή με την ασφαλιστική;", "Do you have a valid receipt or equivalent document from the insurer?"),
    Question("insurance_in_time", "Είστε ακόμη μέσα στο έτος από τότε που μάθατε πλήρως τι έκανε ή παρέλειψε να κάνει η ασφαλιστική σε βάρος σας;", "Are you still within one year of learning the full facts about what the insurer did or failed to do that harmed you?"),
    Question("privacy_reply", "Τι έγινε με το αίτημά σας για τα προσωπικά σας δεδομένα;", "What happened after you made your data request?", listOf(
        Choice("waiting", "Περιμένω ακόμη και η προθεσμία δεν έχει λήξει", "I’m waiting and there’s still time to reply"),
        Choice("late", "Η προθεσμία πέρασε χωρίς να μου απαντήσουν", "The deadline passed without a reply"),
        Choice("incomplete", "Έλαβα απάντηση που δεν με κάλυψε", "I’m not satisfied with the reply"),
        Choice("satisfied", "Η απάντηση με κάλυψε", "I’m satisfied with the reply")
    )),
    Question("energy_on_portal", "Υποβάλατε το παράπονο και στην πλατφόρμα MyRAE για την ενέργεια;",
        "Did you file the complaint on the MyRAE energy portal?"),
    Question("eett_unresolved", "Εξακολουθεί να υπάρχει πρόβλημα;", "Is the problem still unresolved?"),
    Question("telecom_reference", "Έχετε τον μοναδικό αριθμό αναφοράς που έδωσε ο πάροχος στο παράπονό σας;", "Do you have the reference number your provider gave you for this complaint?"),
    Question("postal_in_time", "Γράψατε στην εταιρεία μέσα σε έξι μήνες από τότε που παρέλαβε το δέμα για αποστολή;", "Did you complain within six months of the company taking the parcel for delivery?"),
    Question("postal_committee", "Ζητήσατε να εξετάσει το παράπονό σας η Επιτροπή Επίλυσης Διαφορών της εταιρείας;", "Have you asked the company’s dispute resolution committee to look into your complaint?"),
    Question("unresolved", "Εξακολουθεί να υπάρχει πρόβλημα μετά την επικοινωνία σας με τον πωλητή;", "Is the problem still unresolved after you wrote to the seller?"),
    Question("seller_location", "Πού έχει την έδρα του ο πωλητής;", "Where is the seller based?", listOf(
        Choice("gr", "Ελλάδα", "Greece"), Choice("other_eu", "Άλλη χώρα της ΕΕ", "Another EU country"),
        Choice("norway", "Νορβηγία", "Norway"), Choice("iceland", "Ισλανδία", "Iceland"),
        Choice("uk", "Ηνωμένο Βασίλειο", "United Kingdom"), Choice("other", "Αλλού", "Elsewhere")
    )),
    Question("lawful_receipt", "Έχετε απόδειξη ή άλλο νόμιμο παραστατικό από τον πωλητή;", "Did the seller issue a valid receipt or equivalent document?"),
    Question("consumer_year_passed", "Έχει περάσει πάνω από ένας χρόνος από τότε που μάθατε πλήρως τι έκανε ή παρέλειψε να κάνει ο πωλητής σε βάρος σας;",
        "Has it been more than a year since you learned all the facts about what the seller did or failed to do that harmed you?"),
    Question("resident_gr", "Κατοικείτε στην Ελλάδα;", "Do you live in Greece?"),
    Question("purchase_proof", "Έχετε κάποιο αποδεικτικό αγοράς, όπως απόδειξη ή επιβεβαίωση παραγγελίας;", "Do you have proof of purchase such as a receipt or order confirmation?"),
    Question("court_filed", "Έχει κινηθεί δικαστική διαδικασία για την ίδια υπόθεση, ακόμη κι αν έχει ήδη ολοκληρωθεί;", "Have court proceedings ever started over this matter, even if they’ve since ended?"),
    Question("financial_proceedings", "Έχετε απευθυνθεί σε δικαστήριο ή άλλο φορέα επίλυσης διαφορών που εξετάζει ή έχει εξετάσει την υπόθεση;", "Is a court or another dispute resolution body looking into this, or has one already done so?"),
    Question("bank_applicant", "Υποβάλλετε το παράπονο ως ιδιώτης ή για επιχείρηση με ετήσιο κύκλο εργασιών έως 3 εκατομμύρια ευρώ;", "Are you applying as an individual or for a business with annual turnover of up to €3 million?"),
    Question("bank_in_time", "Είστε ακόμη μέσα στο έτος από τότε που υποβάλατε το παράπονο στον πάροχο; Μετρήστε από το παράπονο, όχι από την απάντηση.", "Are you still within one year of complaining to the provider? Count from your complaint, even if the reply came later."),
    Question("participating_provider", "Συμμετέχει το χρηματοπιστωτικό ίδρυμα στην Ελλάδα στη διαδικασία του Ελληνικού Χρηματοοικονομικού Μεσολαβητή;", "Does your financial provider in Greece take part in the Hellenic Financial Ombudsman scheme?"),
    Question("bank_dispute", "Τι ζητάτε από το χρηματοπιστωτικό ίδρυμα;", "What are you asking the financial institution to do?", listOf(
        Choice("restructuring", "Να ρυθμίσει την οφειλή μου", "Restructure my debt"),
        Choice("policy", "Να αλλάξει την εμπορική του πολιτική, π.χ. το ύψος μιας προμήθειας", "Change a business policy, such as the fee it sets"),
        Choice("other", "Κάτι άλλο, π.χ. να διορθώσει μια λανθασμένη χρέωση", "Something else, such as correcting a billing error")
    )),
    Question("pending_in_court", "Εκκρεμεί η υπόθεση σε δικαστήριο;", "Is the case currently before a court?"),
    Question("wants_anonymous", "Θέλετε να αναφέρετε το πρόβλημα χωρίς να δώσετε το όνομά σας;",
        "Would you like to report the problem without giving your name?"),
    Question("labour_goal", "Τι θα θέλατε να κάνει η Επιθεώρηση Εργασίας;", "What would you like the Labour Inspectorate to do?", listOf(
        Choice("dispute", "Να καλέσει τον εργοδότη για να συζητήσουμε τη διαφορά μας", "Invite my employer to a meeting to resolve our dispute"),
        Choice("inspection", "Να ελέγξει αν η επιχείρηση τηρεί την εργατική νομοθεσία", "Check whether the business is following labour law")
    )),
    Question("labour_dismissal", "Η υπόθεση αφορά απόλυση ή αποζημίωση απόλυσης;", "Is this about your dismissal or severance pay?"),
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
    val fields = buildSet {
        for (p in topicGuides(key, catalog, engine)) {
            p.predicates.mapTo(this) { it.factKey }
            p.advice.mapTo(this) { it.factKey }
        }
    }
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
        "courier" -> "στην εταιρεία" to tr("the parcel company")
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
    return copy(el = "Στείλατε γραπτό παράπονο ${target.first};",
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
    LazyColumn(Modifier.fillMaxSize().testTag("guide-page"), contentPadding = pageInsets, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            StepBack(stringResource(R.string.all_topics), back)
            if (LocalLanguage.current !in listOf("el", "en")) Text(stringResource(R.string.partial), style = fonts.bodySmall)
            Heading(sector.localized(), if (fields.isEmpty()) {
                if (greek) "Μπορείτε να προχωρήσετε χωρίς άλλες απαντήσεις." else tr("You can continue without answering any more questions.")
            } else if (greek) "Μπορείτε να παραλείψετε ό,τι δεν γνωρίζετε." else tr("Answer what you can. It’s fine to leave questions blank."))
        }
        items(fields, key = { it.key }) { field ->
            val title = if (greek) field.el else tr(field.en)
            val value = state.answers[field.key]
            when (field.key) {
                "event_date", "region" -> Panel {
                    DetailEntry(field, state.detail(field.key), greek)
                }
                else -> Panel(Modifier.testTag("question-" + field.key).then(
                    if (LocalOptions.current.reduceMotion) Modifier else Modifier.animateItem()
                )) {
                    Text(title, style = fonts.titleMedium, modifier = Modifier.semantics { heading() })
                    QuestionHelp(field, catalog, greek)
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
                .padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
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
        } else {
            if (!result.catalogFresh || catalog.status == CatalogStatus.draft) item {
                val warning = result.freshnessWarning
                if (warning == null) DraftGuideLabel(greek) else Notice(if (greek) warning else tr(warning))
            }
            val missing = result.openQuestions(state)
            val groups = result.notes.groupBy { it.procedure.id }
            items(groups.values.toList(), key = { "why-" + it.first().procedure.id }) { reasons ->
                ProcedureReasons(reasons, state, catalog, greek)
            }
            val earlier = result.earlierContactIds
            val actionable = result.eligible.any { it.procedure.id !in earlier }
            val askFirst = !actionable || result.optionalQuestions.isNotEmpty()
            if (askFirst && missing.isNotEmpty()) item { MissingAnswers(missing, state, catalog, greek) }
            val followUps = result.eligible.filter { it.procedure.id in earlier }.flatMap { it.escalatesTo }.toSet()
            items(state.ordered(result), key = { it.procedure.id }) { match ->
                val p = match.procedure
                val authority = match.authority
                var more by remember(expand) { mutableStateOf(expand) }
                Panel {
                    if (p.id in earlier) {
                        DetailLine(Icons.Outlined.History,
                            if (greek) "Η πρώτη επικοινωνία" else tr("Your first contact"),
                            if (greek) "Κρατήστε αντίγραφο του αιτήματός σας, την ημερομηνία υποβολής και τυχόν απάντηση."
                            else tr("Keep a copy of your request, the date you sent it and any reply."))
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
            if (!askFirst && missing.isNotEmpty()) item { MissingAnswers(missing, state, catalog, greek) }
            if (!actionable && groups.isEmpty() && missing.isEmpty()) item {
                OutlinedButton(directory, Modifier.fillMaxWidth()) { Text(stringResource(R.string.directory_title)) }
            }
            state.sector?.let { sector -> item { BrowseCategory(sector, catalog, engine, greek) } }
        }
    }
}

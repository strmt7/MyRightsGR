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
        Choice("cancel", "Η εταιρεία ακύρωσε το δρομολόγιο του τρένου", "The operator cancelled my train"),
        Choice("delay", "Το τρένο καθυστέρησε", "My train was delayed"),
        Choice("connection", "Έχασα την ανταπόκριση με άλλο τρένο", "I missed my connecting train"),
        Choice("change", "Θέλω να αλλάξω ή να ακυρώσω εισιτήριο της Hellenic Train", "I want to change or cancel a Hellenic Train ticket"),
        Choice("pass", "Έχω κάρτα της Hellenic Train και τα δρομολόγια καθυστερούν ή ακυρώνονται συχνά", "I have a Hellenic Train pass and services are often late or cancelled"),
        Choice("access", "Βοήθεια για το ταξίδι ή πρόβλημα με βοήθημα ή σκύλο οδηγό", "Travel assistance or a problem with a mobility aid or guide dog"),
        Choice("station", "Υπάρχει πρόβλημα στον σταθμό ή με την πρόσβαση στην αποβάθρα", "There’s a problem at the station or with access to the platform"),
        Choice("urban", "Έχω εισιτήριο ΟΑΣΑ ή ταξίδεψα με το μετρό προς ή από το αεροδρόμιο", "I used an OASA ticket or took the metro to or from the airport"),
        Choice("complaint", "Θέλω να κάνω παράπονο ή να απευθυνθώ στη ΡΑΣ", "I want to make a complaint or contact the rail regulator")
    )),
    Question("rail_progress", "Τι έγινε τελικά με το ταξίδι;", "What happened next on your journey?", listOf(
        Choice("waiting", "Περιμένω ακόμη και μάλλον θα φτάσω τουλάχιστον 60 λεπτά αργότερα", "I’m still waiting and expect to arrive at least 60 minutes late"),
        Choice("brief", "Περιμένω ακόμη και η προβλεπόμενη καθυστέρηση στην άφιξη είναι κάτω από 60 λεπτά", "I’m waiting and expect to arrive less than 60 minutes late"),
        Choice("refund", "Πήρα πίσω τα χρήματα για τη διαδρομή που καθυστέρησε ή ακυρώθηκε", "The fare for the delayed or cancelled journey was refunded"),
        Choice("travel", "Έφτασα στον προορισμό μου χωρίς επιστροφή χρημάτων για τη διαδρομή", "I reached my destination without a fare refund")
    )),
    Question("rail_wait", "Σας πρότειναν άλλον τρόπο να φτάσετε;", "Were you offered another way to reach your destination?", listOf(
        Choice("before", "Όχι ακόμη, δεν έχουν περάσει 100 λεπτά από την προγραμματισμένη αναχώρηση", "Not yet, it’s been less than 100 minutes since scheduled departure"),
        Choice("after", "Δεν μου πρότειναν άλλη διαδρομή μέσα σε 100 λεπτά από την προγραμματισμένη αναχώρηση", "No alternative was offered within 100 minutes of scheduled departure"),
        Choice("offered", "Ναι, μου πρότειναν άλλη διαδρομή μέσα σε 100 λεπτά", "Yes, I was offered an alternative within 100 minutes")
    )),
    Question("rail_late", "Με πόση καθυστέρηση φτάσατε στον τελικό προορισμό που γράφει το εισιτήριο;", "How late did you arrive at the final destination on your train ticket?", listOf(
        Choice("under", "Λιγότερο από 60 λεπτά", "Less than 60 minutes"),
        Choice("one", "Από 60 έως 119 λεπτά", "60 to 119 minutes"),
        Choice("two", "120 λεπτά ή περισσότερο", "120 minutes or more")
    )),
    Question("rail_cause", "Τι γνωρίζετε για την αιτία ή την ενημέρωση που λάβατε;", "What do you know about the cause or any advance notice?", listOf(
        Choice("known", "Με είχαν ενημερώσει για την καθυστέρηση πριν αγοράσω το εισιτήριο", "I was told about this delay before I bought my ticket"),
        Choice("technical", "Το τρένο της Hellenic Train ακινητοποιήθηκε λόγω βλάβης", "A Hellenic Train service stopped because of a breakdown"),
        Choice("strike", "Απεργούσε το προσωπικό της σιδηροδρομικής εταιρείας", "The rail operator’s own staff were on strike"),
        Choice("exception", "Η εταιρεία επικαλείται έκτακτο συμβάν, ευθύνη τρίτου ή δικό μου λάθος", "The operator blames an exceptional event, someone else or me"),
        Choice("other", "Κάτι άλλο ή δεν ξέρω ακόμη την αιτία", "Another reason or I don’t know yet")
    )),
    Question("rail_still", "Πόσο αργότερα φτάσατε μετά τη βλάβη του τρένου;", "How late did you reach your destination after the breakdown?", listOf(
        Choice("limit", "Από 120 έως και 180 λεπτά", "120 to 180 minutes inclusive"),
        Choice("over", "Πάνω από 180 αλλά κάτω από 240 λεπτά", "Over 180 but under 240 minutes"),
        Choice("more", "Τουλάχιστον 240 λεπτά", "At least 240 minutes")
    )),
    Question("rail_contract", "Πώς αγοράσατε τα εισιτήρια για την ανταπόκριση;", "How did you buy the tickets for the connection?", listOf(
        Choice("carrier", "Μαζί από σιδηροδρομική εταιρεία, χωρίς να μου πουν ότι είναι χωριστές συμβάσεις", "Together from a rail operator, with no warning of separate contracts"),
        Choice("seller", "Τα συνδύασε ο πωλητής ή το πρακτορείο σε μία αγορά, χωρίς τέτοια ενημέρωση", "An agent or seller put them together in one sale, with no such warning"),
        Choice("notice", "Πριν πληρώσω με ενημέρωσαν για τις χωριστές συμβάσεις και αυτό αναγράφεται στην κράτηση", "I was told before purchase and the booking states the contracts are separate"),
        Choice("separate", "Έκανα χωριστές αγορές για κάθε τρένο", "I bought each train ticket separately")
    )),
    Question("rail_change", "Ποια περίπτωση αφορά το εισιτήριό σας στη Hellenic Train;", "Which applies to your Hellenic Train ticket?", listOf(
        Choice("restricted", "Θέλω ακύρωση αλλά το εισιτήριο έχει ήδη αλλάξει ή εκδόθηκε επί πιστώσει ή μέσω ΟΑΣΑ", "I want to cancel a ticket already changed or issued on credit or through OASA"),
        Choice("discount", "Θέλω ακύρωση εισιτηρίου με έκπτωση επανόδου", "I want to cancel a ticket with a return discount"),
        Choice("ordinary", "Θέλω ακύρωση που δεν ανήκει στις παραπάνω περιπτώσεις", "I want to cancel a different type of ticket"),
        Choice("move", "Θέλω να αλλάξω την κράτησή μου αντί να την ακυρώσω", "I would prefer to change my booking")
    )),
    Question("rail_return", "Πόσος χρόνος μένει μέχρι την αναχώρηση από τον σταθμό σας;", "How long until the train is due to leave your station?", listOf(
        Choice("early", "Πάνω από 48 ώρες", "More than 48 hours"),
        Choice("exact", "Ακριβώς 48 ώρες", "Exactly 48 hours"),
        Choice("regular", "Από 2 ώρες έως λιγότερες από 48 ώρες", "At least 2 hours but less than 48 hours"),
        Choice("near", "Από 10 λεπτά έως λιγότερες από 2 ώρες", "At least 10 minutes but less than 2 hours"),
        Choice("late", "Λιγότερα από 10 λεπτά ή το τρένο έχει ήδη φύγει", "Less than 10 minutes or the train has left")
    )),
    Question("rail_pass", "Τι κάρτα της Hellenic Train έχετε;", "Which Hellenic Train pass do you have?", listOf(
        Choice("short", "6 ή 15 ημερών", "6-day or 15-day pass"),
        Choice("urban", "Μηνιαία για την αστική ζώνη του Προαστιακού της Αθήνας", "Monthly pass within the Athens suburban railway’s urban zone"),
        Choice("regular", "Άλλη μηνιαία ή τρίμηνη κάρτα", "Another monthly pass or a 3-month pass")
    )),
    Question("rail_list", "Βρήκατε τη γραμμή σας στην ανακοίνωση του μήνα που ταξιδέψατε;", "Is your line listed for the month you travelled?", listOf(
        Choice("included", "Ναι, για τουλάχιστον μία γραμμή της διαδρομής μου", "Yes, at least one of the lines I used is listed"),
        Choice("absent", "Η ανακοίνωση υπάρχει, αλλά λείπει η γραμμή μου", "The list is out but my line isn’t on it"),
        Choice("unpublished", "Δεν βρίσκω ανακοίνωση για τον συγκεκριμένο μήνα", "I can’t find a list for that month")
    )),
    Question("rail_access", "Τι χρειάζεστε για να ταξιδέψετε ή τι πρόβλημα προέκυψε;", "What help do you need, or what went wrong?", listOf(
        Choice("ahead", "Μπορώ να ειδοποιήσω τουλάχιστον 24 ώρες πριν χρειαστώ βοήθεια", "I can give at least 24 hours’ notice before I need help"),
        Choice("soon", "Χρειάζομαι βοήθεια σε λιγότερες από 24 ώρες και δεν έχω ειδοποιήσει", "I need help in less than 24 hours and haven’t given notice"),
        Choice("denied", "Δεν δέχτηκαν κράτηση, δεν μου έδωσαν εισιτήριο ή απαίτησαν συνοδό", "They refused a reservation or ticket, or required a companion"),
        Choice("aid", "Χάθηκε ή έπαθε ζημιά το βοήθημά μου ή τραυματίστηκε ή χάθηκε ο σκύλος οδηγός μου", "My mobility aid or guide dog was lost or harmed")
    )),
    Question("rail_urban", "Με ποιο εισιτήριο ή ποια γραμμή είχατε πρόβλημα;", "Which ticket or line was involved?", listOf(
        Choice("oasa", "Εισιτήριο ή κάρτα του ΟΑΣΑ στον Προαστιακό", "An OASA ticket or card on the suburban railway"),
        Choice("airport", "Μετρό στο τμήμα Δουκίσσης Πλακεντίας – Αεροδρόμιο", "Metro between Doukissis Plakentias and the airport"),
        Choice("city", "Άλλο τμήμα του μετρό της Αθήνας", "Another part of the Athens metro")
    )),
    Question("rail_reply", "Σε ποιο στάδιο βρίσκεται το παράπονό σας για το τρένο ή τον σταθμό;", "Have you complained about the train or station, and have you had a reply?", listOf(
        Choice("initial", "Δεν το έχω υποβάλει και είμαι μέσα στο τρίμηνο από το περιστατικό", "I haven’t complained yet and it’s within 3 months of the incident"),
        Choice("expired", "Δεν το έχω υποβάλει και πέρασαν πάνω από 3 μήνες από το περιστατικό", "I haven’t complained and the incident was over 3 months ago"),
        Choice("open", "Περιμένω απάντηση και δεν συμπληρώθηκαν ακόμη 3 μήνες από την υποβολή", "I’m waiting for a reply and it’s been less than 3 months since I complained"),
        Choice("silent", "Έχουν συμπληρωθεί 3 μήνες από την υποβολή χωρίς απάντηση", "It’s been at least 3 months since I complained and there’s no reply"),
        Choice("denied", "Έλαβα απόρριψη και είμαι μέσα στο τρίμηνο από την ενημέρωση", "I received a rejection and it’s within 3 months of being told"),
        Choice("late", "Έμαθα για την απόρριψη πριν από περισσότερους από 3 μήνες", "I was told of the rejection over 3 months ago")
    )),
    Question("bus_issue", "Τι συνέβη με το λεωφορείο;", "What happened on your bus or coach journey?", listOf(
        Choice("cancel", "Η εταιρεία ακύρωσε το δρομολόγιο", "The operator cancelled the service"),
        Choice("delay", "Το λεωφορείο άργησε να φύγει ή ακόμη περιμένω", "The bus left late or I’m still waiting"),
        Choice("early", "Το λεωφορείο έφυγε πριν από την ώρα του", "The bus left ahead of schedule"),
        Choice("full", "Είχα κράτηση αλλά δεν υπήρχε θέση", "I had a booking but there was no seat"),
        Choice("breakdown", "Το λεωφορείο έπαθε βλάβη στον δρόμο", "The bus broke down mid-journey"),
        Choice("change", "Θέλω να αλλάξω ή να ακυρώσω την κράτησή μου", "I want to change or cancel my booking"),
        Choice("access", "Χρειάζομαι βοήθεια για να ταξιδέψω ή μου αρνήθηκαν την επιβίβαση λόγω αναπηρίας", "I need assistance or was refused boarding because of a disability"),
        Choice("bags", "Χάθηκε ή έπαθε ζημιά η αποσκευή μου", "My luggage was lost or damaged"),
        Choice("report", "Θέλω να υποβάλω καταγγελία ή να ζητήσω επανεξέταση", "I want to complain or ask for a review")
    )),
    Question("bus_line", "Ποια διαδρομή καλύπτει ολόκληρη η γραμμή, από την αφετηρία ως το τέρμα;", "What kind of service is it, counting the whole route from end to end?", listOf(
        Choice("long", "Τακτική γραμμή τουλάχιστον 250 χλμ., με επιβίβαση ή αποβίβαση στην ΕΕ", "Regular service of at least 250 km, boarding or getting off in the EU"),
        Choice("short", "Τακτική γραμμή κάτω από 250 χλμ., με επιβίβαση ή αποβίβαση στην ΕΕ", "Regular service under 250 km, boarding or getting off in the EU"),
        Choice("occasional", "Έκτακτο δρομολόγιο, π.χ. μισθωμένο πούλμαν για εκδρομή", "Occasional service, such as a coach hired for an excursion"),
        Choice("other", "Άλλη περίπτωση ή δεν γνωρίζω τη συνολική απόσταση", "Something else or I don’t know the full distance")
    )),
    Question("bus_ticket", "Έχει το εισιτήριό σας συγκεκριμένη ώρα αναχώρησης;", "Is there a departure time on your ticket?", listOf(
        Choice("fixed", "Ναι, ή έχω κάρτα ή εισιτήριο απεριορίστων διαδρομών", "Yes, or I have a travel pass or season ticket"),
        Choice("open", "Έχω ανοιχτό εισιτήριο χωρίς ώρα αναχώρησης", "I have an open ticket with no departure time")
    )),
    Question("bus_point", "Από πού θα φεύγατε;", "Where were you due to board?", listOf(
        Choice("terminal", "Από σταθμό με προσωπικό και εγκαταστάσεις, όπως εκδοτήριο", "A staffed station with facilities such as a ticket office"),
        Choice("stop", "Από απλή στάση", "An ordinary bus stop")
    )),
    Question("bus_wait", "Πόσο καθυστέρησε η αναχώρηση από το σημείο όπου περιμένατε;", "How late was departure from the place where you were waiting?", listOf(
        Choice("up", "Έως και 90 λεπτά", "Up to and including 90 minutes"),
        Choice("mid", "Πάνω από 90 και έως 120 λεπτά", "More than 90 and up to 120 minutes"),
        Choice("over", "Πάνω από 120 λεπτά", "More than 120 minutes"),
        Choice("waiting", "Ακόμη περιμένω και δεν ξέρω πότε θα φύγουμε", "I’m still waiting and don’t know when we’ll leave")
    )),
    Question("bus_length", "Πόσο θα διαρκούσε το ταξίδι σύμφωνα με το πρόγραμμα;", "How long was the journey scheduled to take?", listOf(
        Choice("under", "Έως και 3 ώρες", "3 hours or less"),
        Choice("over", "Πάνω από 3 ώρες", "More than 3 hours")
    )),
    Question("bus_offer", "Σας άφησε η εταιρεία να επιλέξετε ανάμεσα σε μεταφορά και επιστροφή χρημάτων;", "Did the operator let you choose between travelling and getting a refund?", listOf(
        Choice("choice", "Ναι, μου πρότειναν και τις δύο επιλογές", "Yes, I was offered both options"),
        Choice("none", "Όχι, δεν είχα αυτή την επιλογή", "No, I wasn’t given that choice")
    )),
    Question("bus_reserved", "Τι εισιτήριο έχετε για το συγκεκριμένο δρομολόγιο;", "What kind of ticket do you want to change?", listOf(
        Choice("seat", "Κράτηση θέσης σε υπεραστικό στην Ελλάδα ή σε διεθνές ή έκτακτο δρομολόγιο που ξεκινά ή τελειώνει στην Ελλάδα", "A seat booked on a Greek intercity service or an international or occasional service starting or ending in Greece"),
        Choice("other", "Αστικό εισιτήριο, χωρίς κράτηση θέσης ή άλλη περίπτωση", "City ticket, no seat reservation or another situation")
    )),
    Question("bus_change", "Πότε ζητήσατε να ακυρώσετε τη θέση;", "When did you ask to cancel your reserved seat?", listOf(
        Choice("early", "Τουλάχιστον 8 ώρες πριν από την αναχώρηση", "At least 8 hours before departure"),
        Choice("late", "Λιγότερο από 8 ώρες πριν από την αναχώρηση", "Less than 8 hours before departure"),
        Choice("gone", "Αφού είχε περάσει η ώρα αναχώρησης", "After the departure time"),
        Choice("switch", "Θέλω να αλλάξω ημερομηνία ή να δώσω το εισιτήριο σε άλλο άτομο", "I want to change the date or give the ticket to someone else")
    )),
    Question("bus_help", "Τι βοήθεια χρειάζεστε για το ταξίδι;", "What help do you need with your bus journey?", listOf(
        Choice("request", "Θέλω να ζητήσω βοήθεια για το ταξίδι", "I want to arrange assistance"),
        Choice("late", "Μένουν λιγότερες από 36 ώρες και δεν έχω ειδοποιήσει", "I haven’t given notice and there are less than 36 hours left"),
        Choice("refusal", "Δεν μου έδωσαν εισιτήριο ή δεν με άφησαν να επιβιβαστώ", "I was refused a ticket or boarding")
    )),
    Question("bus_bag", "Τι συνέβη με την αποσκευή σας;", "What happened to your luggage?", listOf(
        Choice("checked", "Παρέδωσα την αποσκευή, αλλά δεν την πήρα πίσω", "I handed over my bag and didn’t get it back"),
        Choice("accident", "Χάθηκε ή έπαθε ζημιά σε ατύχημα με το λεωφορείο", "A bus accident caused the loss or damage"),
        Choice("equipment", "Πρόκειται για αμαξίδιο ή άλλο βοήθημα μετακίνησης", "It’s a wheelchair or other mobility aid"),
        Choice("other", "Άφησα κάτι στο λεωφορείο ή πρόκειται για άλλη ζημιά", "I left something on the bus or there was other damage")
    )),
    Question("bus_service", "Σε ποια γραμμή έγινε το περιστατικό;", "Which service was involved?", listOf(
        Choice("domestic", "Υπεραστικό ΚΤΕΛ ή άλλη τακτική γραμμή εσωτερικού εκτός ΟΑΣΑ και ΟΣΕΘ", "Intercity KTEL or another regular domestic route outside OASA and OSETH"),
        Choice("athens", "Αστική γραμμή του ΟΑΣΑ στην Αττική", "OASA urban route in Attica"),
        Choice("salonika", "Αστική γραμμή του ΟΣΕΘ στη Θεσσαλονίκη", "OSETH urban route in Thessaloniki"),
        Choice("tourism", "Διεθνής γραμμή ή έκτακτο δρομολόγιο με πούλμαν", "International or occasional coach service")
    )),
    Question("bus_stage", "Τι έχετε κάνει μέχρι τώρα για την αποζημίωση;", "How far have you got with your compensation claim?", listOf(
        Choice("initial", "Δεν έχω κάνει καταγγελία και δεν έχουν περάσει 3 μήνες από την παράβαση", "I haven’t complained and it’s been less than 3 months since the breach"),
        Choice("expired", "Δεν έχω καταθέσει καταγγελία και πέρασαν πάνω από 3 μήνες από την παράβαση", "I haven’t complained and the breach was over 3 months ago"),
        Choice("pending", "Περιμένω απάντηση στην πρώτη μου καταγγελία", "I’m waiting for a reply to my first complaint"),
        Choice("silent", "Έχουν περάσει πάνω από 3 μήνες από την παραλαβή και δεν έχω οριστική απάντηση", "It’s been over 3 months since receipt and I have no final reply"),
        Choice("review", "Διαφωνώ με την απόφαση και δεν έχει περάσει μήνας από την κοινοποίησή της", "I disagree and it’s been less than a month since I was notified"),
        Choice("past", "Διαφωνώ με την απόφαση και πέρασε πάνω από μήνας από την κοινοποίησή της", "I disagree but it’s been over a month since I was notified"),
        Choice("authority", "Ζήτησα επανεξέταση και περιμένω την απόφαση", "I’ve asked for a review and I’m waiting for a decision")
    )),
    Question("tour_issue", "Τι θέλετε να μάθετε για το ταξίδι σας;", "What do you need help with on your trip?", listOf(
        Choice("scope", "Δεν ξέρω αν η κράτησή μου θεωρείται πακέτο", "I’m not sure whether my booking counts as a package"),
        Choice("info", "Θέλω να δω τι περιλαμβάνει η τιμή", "I want to check what the price covers"),
        Choice("change", "Άλλαξε η τιμή ή το πρόγραμμα", "The price or itinerary changed"),
        Choice("cancel", "Θέλω να ακυρώσω την κράτηση", "I want to cancel my booking"),
        Choice("organiser", "Ο διοργανωτής ακύρωσε το ταξίδι", "The organiser cancelled my trip"),
        Choice("transfer", "Θέλω να ταξιδέψει άλλος στη θέση μου", "I want someone else to take my place"),
        Choice("booking", "Υπάρχει λάθος στην κράτηση", "There’s a mistake in my booking"),
        Choice("service", "Κάτι που πλήρωσα έλειπε ή ήταν διαφορετικό", "Something I paid for was missing or different"),
        Choice("help", "Χρειάζομαι βοήθεια στο ταξίδι ή για να επιστρέψω", "I need help while away or getting back"),
        Choice("insolvency", "Το ταξιδιωτικό γραφείο έκλεισε και έχω ήδη πληρώσει", "The travel business closed after I paid"),
        Choice("claim", "Θέλω να κάνω καταγγελία ή να ζητήσω αποζημίωση", "I want to complain or claim compensation")
    )),
    Question("tour_use", "Ποια περίπτωση ταιριάζει στο ταξίδι σας;", "Which best describes the trip?", listOf(
        Choice("day", "Λιγότερες από 24 ώρες, χωρίς διανυκτέρευση", "Under 24 hours with no overnight stay"),
        Choice("group", "Περιστασιακή εκδρομή χωρίς κέρδος μόνο για συγκεκριμένη ομάδα", "An occasional trip offered without profit to a limited group only"),
        Choice("business", "Επαγγελματικό ταξίδι στο πλαίσιο γενικής συμφωνίας για μετακινήσεις", "Business travel booked under a general travel agreement"),
        Choice("regular", "Καμία από αυτές", "None of these applies")
    )),
    Question("tour_mix", "Πώς συνδυάσατε τις υπηρεσίες;", "How did you book the services?", listOf(
        Choice("single", "Έκλεισα μόνο ένα είδος υπηρεσίας, π.χ. μόνο ξενοδοχείο", "I only booked one type of service, such as a hotel"),
        Choice("combo", "Μεταφορά και διαμονή μαζί ή σε συνολική τιμή", "Transport and accommodation together or for one total price"),
        Choice("sites", "Με παρέπεμψαν από έναν ιστότοπο σε άλλον", "One site sent me to another"),
        Choice("extra", "Διαμονή και μία δραστηριότητα, π.χ. ξενάγηση", "Accommodation and an activity, such as a tour"),
        Choice("separate", "Έκανα τις επιλογές και τις πληρωμές χωριστά στην ίδια επίσκεψη", "I chose and paid separately in a single visit")
    )),
    Question("tour_link", "Πότε έγινε η δεύτερη κράτηση και τι διαβίβασε η πρώτη επιχείρηση;", "When did you book again and what did the first business pass on?", listOf(
        Choice("full", "Μέσα σε 24 ώρες από την πρώτη επιβεβαίωση. Διαβιβάστηκαν όνομα, στοιχεία πληρωμής και email", "Within 24 hours of the first confirmation. My name, payment details and email were passed on"),
        Choice("part", "Μέσα σε 24 ώρες, αλλά δεν διαβιβάστηκαν όλα αυτά ή δεν ξέρω", "Within 24 hours but some details weren’t shared or I’m unsure"),
        Choice("late", "Πάνω από 24 ώρες μετά την πρώτη επιβεβαίωση", "More than 24 hours after the first confirmation")
    )),
    Question("tour_info", "Τι θέλετε να ελέγξετε στην προσφορά;", "What do you want to check in the offer?", listOf(
        Choice("before", "Τι πρέπει να ξέρω πριν πληρώσω", "What I need to know before paying"),
        Choice("fee", "Μου ζητούν επιπλέον χρήματα για κάτι που δεν ανέφεραν", "I’ve been charged extra for something they didn’t mention"),
        Choice("copy", "Δεν έχω αντίγραφο της σύμβασης", "I don’t have a copy of the contract")
    )),
    Question("tour_kind", "Τι άλλαξε πριν από το ταξίδι;", "What changed before the trip?", listOf(
        Choice("price", "Αυξήθηκε η τιμή", "The price went up"),
        Choice("drop", "Μειώθηκε το κόστος, αλλά η τιμή έμεινε ίδια", "The costs fell but the price stayed the same"),
        Choice("major", "Άλλαξε σημαντικά το πρόγραμμα ή δεν τηρείται ειδικός όρος που δέχτηκαν", "The itinerary changed significantly or they can’t meet an agreed special request"),
        Choice("minor", "Άλλαξε κάτι μικρό ή δεν ξέρω πόσο σημαντική είναι η αλλαγή", "It’s a minor change or I’m unsure how important it is")
    )),
    Question("tour_notice", "Πότε σας ειδοποίησαν για την αύξηση;", "When did you hear about the increase?", listOf(
        Choice("ahead", "Τουλάχιστον 20 ημέρες πριν αρχίσει το ταξίδι", "At least 20 days before the trip"),
        Choice("late", "Λιγότερες από 20 ημέρες πριν αρχίσει το ταξίδι", "Less than 20 days before the trip"),
        Choice("missing", "Δεν έχω γραπτή ειδοποίηση ή δεν θυμάμαι πότε έγινε", "I have no written notice or can’t recall the date")
    )),
    Question("tour_clause", "Η σύμβαση προβλέπει και αύξηση και μείωση και εξηγεί τον υπολογισμό;", "Does the contract allow both increases and reductions and explain the calculation?", listOf(
        Choice("yes", "Ναι, τα αναφέρει όλα", "Yes, it covers all three"),
        Choice("no", "Λείπει τουλάχιστον ένα από αυτά", "At least one is missing"),
        Choice("unsure", "Δεν βρίσκω τον σχετικό όρο", "I can’t find that clause")
    )),
    Question("tour_percent", "Πόσο αυξήθηκε η συνολική τιμή του πακέτου;", "How much did the total package price increase?", listOf(
        Choice("high", "Πάνω από 8%", "More than 8%"),
        Choice("low", "Έως και 8%", "Up to and including 8%"),
        Choice("unsure", "Δεν γνωρίζω το ποσοστό", "I don’t know the percentage")
    )),
    Question("tour_solution", "Τι έγινε με το πρόβλημα στο ταξίδι;", "What happened when you reported the problem?", listOf(
        Choice("new", "Δεν το έχω αναφέρει ακόμη", "I haven’t reported it yet"),
        Choice("urgent", "Δεν μπορούσα να περιμένω ή αρνήθηκαν να το διορθώσουν", "I couldn’t wait or they refused to fix it"),
        Choice("expired", "Πέρασε ο εύλογος χρόνος που τους έδωσα", "The reasonable time I gave them has passed"),
        Choice("offer", "Μου πρότειναν άλλη λύση", "They offered an alternative"),
        Choice("back", "Έχω επιστρέψει και θέλω να διεκδικήσω χρήματα", "I’m back and want to make a claim")
    )),
    Question("tour_cancel", "Τι ισχύει στην περίπτωσή σας;", "Why are you thinking of cancelling?", listOf(
        Choice("personal", "Άλλαξαν τα σχέδιά μου", "My plans have changed"),
        Choice("risk", "Συνέβη κάτι σοβαρό στον προορισμό ή πολύ κοντά", "Something serious happened at or very near my destination"),
        Choice("door", "Υπέγραψα εκτός καταστήματος με τον εκπρόσωπο παρόντα και το μετάνιωσα", "I signed away from the business premises with the representative present and changed my mind"),
        Choice("online", "Έκλεισα το ταξίδι ηλεκτρονικά και άλλαξα γνώμη", "I booked online and changed my mind"),
        Choice("started", "Το ταξίδι έχει ήδη αρχίσει", "The trip has already started")
    )),
    Question("tour_risk", "Τι γνωρίζατε όταν ακυρώσατε ή τι ισχύει τώρα αν δεν έχετε ακυρώσει ακόμη;", "What was known when you cancelled, or now if you haven’t cancelled yet?", listOf(
        Choice("serious", "Επηρεάζεται σοβαρά το ταξίδι ή η μεταφορά στον προορισμό", "The trip or getting there is seriously affected"),
        Choice("known", "Ο κίνδυνος ήταν ήδη γνωστός όταν έκλεισα το ταξίδι", "I knew about the risk when I booked"),
        Choice("unknown", "Δεν ξέρω ακόμη πώς επηρεάζεται το ταξίδι", "I’m not sure how it affects the trip")
    )),
    Question("tour_door", "Πόσος χρόνος πέρασε από την υπογραφή;", "How long has it been since you signed?", listOf(
        Choice("in_time", "Έως και 14 ημέρες", "14 days or less"),
        Choice("past", "Πάνω από 14 ημέρες", "More than 14 days")
    )),
    Question("tour_reason", "Τι λόγο ανέφερε ο διοργανωτής;", "What reason did the organiser give?", listOf(
        Choice("few", "Δεν συμπληρώθηκαν οι ελάχιστες συμμετοχές", "Too few people signed up"),
        Choice("risk", "Επικαλέστηκε έκτακτες περιστάσεις", "It cited extraordinary circumstances"),
        Choice("other", "Άλλος λόγος ή δεν μου εξήγησαν", "Another reason or no explanation")
    )),
    Question("tour_span", "Πόσο θα διαρκούσε το ταξίδι;", "How long was the trip meant to last?", listOf(
        Choice("short", "Λιγότερο από 2 ημέρες", "Less than 2 days"),
        Choice("week", "Από 2 έως και 6 ημέρες", "2 to 6 days inclusive"),
        Choice("long", "Πάνω από 6 ημέρες", "More than 6 days")
    )),
    Question("tour_short_notice", "Σας ειδοποίησαν τουλάχιστον 48 ώρες πριν αρχίσει το ταξίδι;", "Did you get at least 48 hours’ notice before the trip?", listOf(
        Choice("timely", "Ναι, με ειδοποίησαν εγκαίρως", "Yes, they notified me in time"),
        Choice("late", "Όχι, με ειδοποίησαν αργότερα", "No, they notified me later")
    )),
    Question("tour_week_notice", "Σας ειδοποίησαν τουλάχιστον 7 ημέρες πριν αρχίσει το ταξίδι;", "Did you get at least 7 days’ notice before the trip?", listOf(
        Choice("timely", "Ναι, με ειδοποίησαν εγκαίρως", "Yes, they notified me in time"),
        Choice("late", "Όχι, με ειδοποίησαν αργότερα", "No, they notified me later")
    )),
    Question("tour_long_notice", "Σας ειδοποίησαν τουλάχιστον 20 ημέρες πριν αρχίσει το ταξίδι;", "Did you get at least 20 days’ notice before the trip?", listOf(
        Choice("timely", "Ναι, με ειδοποίησαν εγκαίρως", "Yes, they notified me in time"),
        Choice("late", "Όχι, με ειδοποίησαν αργότερα", "No, they notified me later")
    )),
    Question("tour_voucher", "Τι σας πρότειναν για τα χρήματα που πληρώσατε;", "What did they offer for the money you paid?", listOf(
        Choice("voucher", "Μόνο κουπόνι για άλλο ταξίδι", "Only a voucher for another trip"),
        Choice("money", "Περιμένω ακόμη να μου επιστρέψουν τα χρήματα", "I’m still waiting for the refund"),
        Choice("paid", "Πήρα τα χρήματα και με ενδιαφέρει η αποζημίωση", "I’ve been refunded and want to ask about compensation")
    )),
    Question("tour_transfer", "Πόσες ημέρες πριν από το ταξίδι θα ενημερώσετε τον διοργανωτή;", "When will you notify the organiser of the change of traveller?", listOf(
        Choice("early", "Τουλάχιστον 7 ημέρες πριν αρχίσει το ταξίδι", "At least 7 days before the trip"),
        Choice("late", "Λιγότερες από 7 ημέρες πριν από το ταξίδι", "Less than 7 days before the trip")
    )),
    Question("tour_insurance", "Τι θέλετε να μάθετε για την ασφαλιστική κάλυψη;", "What’s the issue with the cover?", listOf(
        Choice("policy", "Δεν ξέρω ποια ασφαλιστική καλύπτει το ταξίδι", "I don’t know which insurer covers the trip"),
        Choice("before", "Είχα ακυρώσει για έκτακτο λόγο και ακόμη περίμενα την επιστροφή χρημάτων", "I’d cancelled because of extraordinary circumstances and was still owed a refund"),
        Choice("abroad", "Είμαι ήδη στο ταξίδι και δεν έχω πώς να επιστρέψω", "I’m away and have no way back"),
        Choice("linked", "Έχω συνδεδεμένες κρατήσεις με χωριστές συμβάσεις", "I have linked bookings with separate contracts")
    )),
    Question("tour_help", "Τι βοήθεια χρειάζεστε τώρα;", "What help do you need right now?", listOf(
        Choice("local", "Να επικοινωνήσω με υπηρεσία ή να βρω άλλη μεταφορά", "I need to reach a service or find alternative transport"),
        Choice("nights", "Δεν γίνεται η συμφωνημένη επιστροφή και χρειάζομαι διαμονή", "I can’t return as agreed and need a place to stay"),
        Choice("charge", "Μου ζητούν να πληρώσω για τη βοήθεια", "I’m being charged for assistance")
    )),
    Question("tour_booking", "Πού έγινε το λάθος;", "Where did the error occur?", listOf(
        Choice("agent", "Στην κράτηση που ανέλαβε το γραφείο", "The agency made the booking"),
        Choice("site", "Στο σύστημα κρατήσεων", "In the booking system"),
        Choice("mine", "Έδωσα λάθος στοιχείο", "I supplied an incorrect detail")
    )),
    Question("tour_action", "Τι θέλετε να ζητήσετε;", "What would you like to achieve?", listOf(
        Choice("claim", "Μείωση τιμής ή αποζημίωση για υπηρεσία του πακέτου", "A price reduction or damages over a package service"),
        Choice("domestic", "Διαμεσολάβηση με επιχείρηση στην Ελλάδα", "Mediation with a business in Greece"),
        Choice("abroad", "Βοήθεια για διαφορά με επιχείρηση στο εξωτερικό", "Help with a dispute with a business abroad"),
        Choice("check", "Έλεγχο του ταξιδιωτικού γραφείου", "An investigation into the agency")
    )),
    Question("tour_clock", "Πόσος χρόνος πέρασε από την ημερομηνία επιστροφής που γράφει η σύμβαση;", "How long has it been since the return date in the contract?", listOf(
        Choice("recent", "Λιγότερο από 2 χρόνια", "Less than 2 years"),
        Choice("older", "2 χρόνια ή περισσότερο", "2 years or more"),
        Choice("missing", "Δεν ξέρω ποια ημερομηνία γράφει η σύμβαση", "I don’t know which date the contract gives")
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

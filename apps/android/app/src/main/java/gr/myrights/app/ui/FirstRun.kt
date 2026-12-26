package gr.myrights.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import gr.myrights.app.ui.theme.Glass
import gr.myrights.app.ui.theme.Pine
import gr.myrights.app.billing.BillingState
import gr.myrights.app.billing.StoreMessage
import gr.myrights.app.billing.paywall

@Composable
internal fun Welcome(greek: Boolean, accept: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Illustration()
            Heading(if (greek) "Πού να απευθυνθώ;" else "Who can help?")
            DetailLine(Icons.AutoMirrored.Outlined.FactCheck, if (greek) "Από πού να ξεκινήσετε" else "Where to start",
                if (greek) "Γράψτε τι συνέβη και δείτε σε ποια υπηρεσία μπορείτε να απευθυνθείτε. Η αναζήτηση γίνεται στη συσκευή σας."
                else "Describe what happened to find services in Greece that may be able to help. Your search stays on this device.")
            DetailLine(Icons.Outlined.Lock, if (greek) "Χωρίς λογαριασμό" else "Your cases stay on this device",
                if (greek) "Οι φάκελοι αποθηκεύονται κρυπτογραφημένοι. Αν χάσετε τη συσκευή, θα τους ανακτήσετε μόνο από αντίγραφο ασφαλείας."
                else "Your cases are encrypted on this device. You don’t need an account. If you lose the device, you’ll need a backup to recover them.")
            Notice(if (greek) "Η δοκιμαστική έκδοση δεν έχει ακόμη ελεγχθεί από νομικό. Η εφαρμογή δεν ανήκει στο Δημόσιο και δεν παρέχει νομικές συμβουλές. Για την υπόθεσή σας συμβουλευτείτε δικηγόρο."
                else "This preview is awaiting legal review. MyRightsGR is independent of the government and does not provide legal advice. For advice about your case, speak to a lawyer.")
            Text(if (greek) "Αν κινδυνεύετε, καλέστε αμέσως το 112." else "If you’re in immediate danger, call 112.",
                style = fonts.labelLarge, color = colors.error)
        }
        Box(Modifier.padding(vertical = 14.dp)) { Primary(if (greek) "Το κατάλαβα" else "I understand", onClick = accept) }
    }
}

private val lines = listOf(
    Triple("112", "Έκτακτη ανάγκη", "Emergency services"),
    Triple("100", "Αστυνομία", "Police"),
    Triple("166", "ΕΚΑΒ", "Ambulance"),
    Triple("199", "Πυροσβεστική", "Fire service"),
    Triple("108", "Λιμενικό", "Coast guard"),
    Triple("15900", "Γραμμή SOS για γυναίκες", "SOS helpline for women"),
    Triple("1056", "Γραμμή SOS για τα παιδιά", "Children’s helpline")
)

@Composable
internal fun EmergencyPage(greek: Boolean, close: () -> Unit, dial: (String) -> Unit) {
    PageDialog(if (greek) "Άμεση βοήθεια" else "Urgent help", greek, close) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(pageInsets),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Notice(if (greek) "Αν κινδυνεύετε, καλέστε αμέσως το 112. Πατήστε έναν αριθμό για να τον δείτε στο τηλέφωνό σας. Η κλήση ξεκινά μόνο αν πατήσετε το κουμπί κλήσης."
                else "If you’re in immediate danger, call 112. Tap a number to open it in your phone app. You decide when to make the call.", urgent = true)
            for ((number, el, en) in lines) {
                val first = number == "112"
                Surface(onClick = { dial(number) }, shape = MaterialTheme.shapes.medium,
                    color = if (first) colors.error else colors.surface) {
                    Row(Modifier.fillMaxWidth().padding(17.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.Call, null)
                        Text(if (greek) el else en, Modifier.weight(1f), style = fonts.titleSmall)
                        Text(number, style = fonts.titleLarge)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProPage(greek: Boolean, billing: BillingState, close: () -> Unit, restore: () -> Unit, purchase: () -> Unit) {
    PageDialog(if (greek) "Τι περιλαμβάνει το Pro" else "What’s included in Pro", greek, close) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(pageInsets), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            ProBanner(greek, billing.isProUnlocked)
            DetailLine(Icons.Outlined.Folder, if (greek) "Όσοι φάκελοι χρειάζεστε" else "Unlimited cases",
                if (greek) "Κρατήστε το ιστορικό κάθε υπόθεσης και δείτε τις σχετικές διαδικασίες. Οι υπενθυμίσεις αφορούν μόνο επαληθευμένες προθεσμίες."
                else "Keep a timeline for each case and explore related options. Reminders are available only for verified deadlines.")
            DetailLine(Icons.Outlined.Image, if (greek) "Έγγραφα και φωτογραφίες" else "Documents and photos",
                if (greek) "Προσθέστε αρχεία στον φάκελο. Αν μια φωτογραφία δείχνει προσωπικά στοιχεία, καλύψτε τα σε αντίγραφο."
                else "Add documents and photos to a case. Cover sensitive details on a copy and keep the original intact.")
            DetailLine(Icons.Outlined.FileDownload, if (greek) "Εξαγωγή και αντίγραφα ασφαλείας" else "Export and backup",
                if (greek) "Αποθηκεύστε το προσχέδιο σε PDF ή επιλέξτε ποια αντίγραφα θα μπουν στο ZIP. Κρατήστε ξεχωριστά ένα κρυπτογραφημένο αντίγραφο ασφαλείας."
                else "Save your draft as a PDF or choose which redacted copies to include in a ZIP. You can also make an encrypted backup.")
            Text(if (greek) "Η αναζήτηση, ο κατάλογος φορέων και οι αριθμοί έκτακτης ανάγκης είναι δωρεάν. Μπορείτε να έχετε έως δύο ενεργούς φακέλους."
                else "Search, the directory and emergency numbers are free. You can keep up to two cases active at a time.", style = fonts.bodyMedium)
            val offer = billing.paywall()
            offer.price?.let { price ->
                Primary(if (greek) "Αγορά Pro · $price" else "Buy Pro · $price", onClick = purchase)
            }
            val status = when (offer.message) {
                StoreMessage.RESTORE_OFFLINE -> if (greek) "Δεν μπορέσαμε να ελέγξουμε την αγορά σας. Συνδεθείτε στο Google Play και δοκιμάστε ξανά."
                    else "We couldn’t check your purchase. Connect to Google Play and try again."
                StoreMessage.NOT_FOUND -> if (greek) "Δεν βρέθηκε αγορά του Pro σε αυτόν τον λογαριασμό." else "We couldn’t find a Pro purchase for this account."
                StoreMessage.PENDING -> if (greek) "Η πληρωμή σας εκκρεμεί. Δείτε στο Google Play αν χρειάζεται να κάνετε κάτι ακόμη."
                    else "Your payment is pending. Check Google Play to see if you need to do anything else."
                StoreMessage.FAILED -> if (greek) "Η αγορά δεν ολοκληρώθηκε." else "The purchase didn’t go through."
                StoreMessage.UNAVAILABLE -> if (greek) "Η αγορά του Pro δεν είναι διαθέσιμη αυτή τη στιγμή. Δοκιμάστε ξανά σε λίγο."
                    else "You can’t buy Pro right now. Please try again later."
                null -> if (offer.checking) {
                    if (greek) "Έλεγχος τιμής στο Google Play…" else "Checking the price on Google Play…"
                } else null
            }
            if (status != null) Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = colors.onSurfaceVariant, style = fonts.bodyMedium)
            TextButton(restore, Modifier.fillMaxWidth()) {
                Text(if (greek) "Επαναφορά αγοράς από το Google Play" else "Restore purchase from Google Play")
            }
        }
    }
}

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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import gr.myrights.app.ui.theme.Glass
import gr.myrights.app.ui.theme.Pine
import gr.myrights.app.billing.BillingState
import gr.myrights.app.billing.StoreMessage

@Composable
internal fun Welcome(greek: Boolean, accept: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Illustration()
            Heading(if (greek) "Τα δικαιώματά σας,\nσε ένα μέρος." else "Your rights,\nin one place.")
            DetailLine(Icons.Outlined.Lock, if (greek) "Μόνο στη συσκευή σας" else "Only on this device",
                if (greek) "Κρυπτογραφημένοι φάκελοι, χωρίς λογαριασμό. Χωρίς αντίγραφο, η απώλεια της συσκευής σημαίνει απώλεια των φακέλων."
                else "Encrypted cases, no account. Without a backup, losing this device means losing your cases.")
            DetailLine(Icons.AutoMirrored.Outlined.FactCheck, if (greek) "Πώς λειτουργεί" else "How it works",
                if (greek) "Για την Ελλάδα, με τοπικούς κανόνες και πρότυπα κειμένου. Δεν χρησιμοποιείται παραγωγική ΤΝ."
                else "For Greece, using local rules and text templates. No generative AI is running.")
            Notice(if (greek) "Δοκιμαστική έκδοση. Εκκρεμεί νομικός έλεγχος. Η εφαρμογή δεν είναι δικηγόρος ή κρατική υπηρεσία και δεν παρέχει νομικές συμβουλές."
                else "Preview pending legal review. This app is neither a lawyer nor a government service and provides no legal advice.")
            Text(if (greek) "Σε άμεσο κίνδυνο καλέστε το 112." else "In immediate danger, call 112.",
                style = fonts.labelLarge, color = colors.error)
        }
        Box(Modifier.padding(vertical = 14.dp)) { Primary(if (greek) "Κατανόησα" else "I understand", onClick = accept) }
    }
}

private val lines = listOf(
    Triple("112", "Έκτακτη ανάγκη", "Emergency services"),
    Triple("100", "Αστυνομία", "Police"),
    Triple("166", "ΕΚΑΒ", "Ambulance"),
    Triple("199", "Πυροσβεστική", "Fire service"),
    Triple("108", "Λιμενικό", "Coast guard"),
    Triple("15900", "Γραμμή SOS για γυναίκες", "SOS helpline for women"),
    Triple("1056", "Γραμμή για τα παιδιά", "Children’s helpline")
)

@Composable
internal fun EmergencyPage(greek: Boolean, close: () -> Unit, dial: (String) -> Unit) {
    PageDialog(if (greek) "Άμεση βοήθεια" else "Urgent help", greek, close) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(pageInsets),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Notice(if (greek) "Σε άμεσο κίνδυνο καλέστε το 112. Επιλέξτε αριθμό για να ανοίξει το τηλέφωνο. Εσείς ξεκινάτε την κλήση."
                else "In immediate danger, call 112. Choose a number to open the dialer. You start the call.", urgent = true)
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
    PageDialog(if (greek) "Επιλογές Pro" else "Pro features", greek, close) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(pageInsets), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            ProBanner(greek, billing.isProUnlocked)
            DetailLine(Icons.Outlined.Folder, if (greek) "Χωρίς όριο φακέλων" else "Unlimited cases",
                if (greek) "Ιστορικό, συσχετίσεις και τοπικές υπενθυμίσεις για επαληθευμένες προθεσμίες."
                else "Timeline, related procedures and on-device reminders for verified deadlines.")
            DetailLine(Icons.Outlined.Image, if (greek) "Αποδεικτικά" else "Evidence",
                if (greek) "Συνημμένα και απόκρυψη στοιχείων σε αντίγραφο εικόνας."
                else "Keep attachments and redact details on a copy of an image.")
            DetailLine(Icons.Outlined.FileDownload, if (greek) "Εξαγωγή και αντίγραφα" else "Export and backup",
                if (greek) "Εξαγωγή PDF ή ZIP και κρυπτογραφημένο αντίγραφο ασφαλείας με κωδικό."
                else "PDF or ZIP export and encrypted backup with a passphrase.")
            Text(if (greek) "Δωρεάν για όλους • Αναζήτηση, κατάλογος αρχών, 112 και δύο ενεργοί φάκελοι."
                else "Free for everyone • Search, directory, 112 and two active cases.", style = fonts.bodyMedium)
            if (!billing.isProUnlocked) {
                val price = billing.formattedPrice?.takeIf { billing.isConnected }
                if (price == null) Text(if (greek) "Η αγορά δεν είναι διαθέσιμη" else "Purchase unavailable",
                    Modifier.fillMaxWidth(), color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                else Primary(if (greek) "Αγορά Pro · $price" else "Buy Pro · $price", onClick = purchase)
            }
            TextButton(restore, Modifier.fillMaxWidth()) {
                Text(if (greek) "Επαναφορά αγορών Google Play" else "Restore Google Play purchases")
            }
            val status = when (billing.statusMessage) {
                StoreMessage.RESTORE_OFFLINE -> if (greek) "Για επαναφορά χρειάζεται σύνδεση στο Google Play." else "Connect to Google Play to restore."
                StoreMessage.NOT_FOUND -> if (greek) "Δεν βρέθηκε ενεργή αγορά Pro." else "No active Pro purchase found."
                StoreMessage.PENDING -> if (greek) "Αναμένεται επιβεβαίωση αγοράς." else "Purchase pending confirmation."
                StoreMessage.FAILED -> if (greek) "Η αγορά απέτυχε." else "Purchase failed."
                StoreMessage.UNAVAILABLE, null -> null
            }
            if (status != null) Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = colors.onSurfaceVariant, style = fonts.bodyMedium)
        }
    }
}

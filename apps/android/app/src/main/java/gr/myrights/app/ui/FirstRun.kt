package gr.myrights.app.ui

import androidx.core.net.toUri
import gr.myrights.app.R
import androidx.compose.ui.res.stringResource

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
import androidx.compose.runtime.saveable.rememberSaveable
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
internal fun Welcome(greek: Boolean, draft: Boolean, accept: () -> Unit) {
    var notice by rememberSaveable { mutableStateOf(false) }
    var privacy by remember { mutableStateOf(false) }
    if (notice) {
        // Only the explicit acknowledgement completes onboarding. Back restores
        // access to the language menu, emergency numbers and privacy choices.
        AppDialog(onDismissRequest = { notice = false }, usePlatformDefaultWidth = false) {
            Surface(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp).widthIn(max = 460.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = colors.surface
            ) {
                // In landscape and at large font scales the actions scroll with the notice.
                Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(if (greek) "Πριν ξεκινήσετε" else tr("Before you start"),
                        Modifier.semantics { heading() }, style = fonts.headlineSmall)
                    Text(stringResource(R.string.disclaimer_short), style = fonts.bodyLarge)
                    if (draft) Text(stringResource(R.string.unreviewed), style = fonts.bodyMedium,
                        color = colors.onSurfaceVariant)
                    Button(onClick = { notice = false; accept() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.medium) {
                        Text(stringResource(R.string.accept_intro))
                    }
                    TextButton({ notice = false }, Modifier.fillMaxWidth()) {
                        Text(if (greek) "Πίσω" else tr("Back"))
                    }
                }
            }
        }
    }
    if (privacy) PrivacyPolicy(greek) { privacy = false }
    Column(Modifier.fillMaxSize().padding(horizontal = pageGutter)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Illustration()
            Heading(if (greek) "Βρείτε την αρμόδια υπηρεσία" else tr("Who can help?"))
            DetailLine(Icons.AutoMirrored.Outlined.FactCheck, if (greek) "Δεν παραλάβατε το δέμα σας;" else tr("Say your parcel never arrived"),
                if (greek) "Στην κατηγορία «Αποστολές δεμάτων» θα δείτε πώς να απευθυνθείτε στην εταιρεία, ποια αποδεικτικά να κρατήσετε και τι μπορείτε να κάνετε αν το πρόβλημα παραμένει."
                else tr("Choose “Parcels” to see who to contact, what to keep and where to turn if you’re still waiting."))
            DetailLine(Icons.Outlined.Lock, if (greek) "Προστασία των δεδομένων σας" else tr("Your cases stay on this device"),
                if (greek) "Τα στοιχεία κάθε υπόθεσης αποθηκεύονται κρυπτογραφημένα στη συσκευή σας. Αν τη χάσετε, θα χρειαστείτε αντίγραφο ασφαλείας για να τα ανακτήσετε."
                else tr("Your cases are encrypted on this device. You don’t need an account. If you lose the device, you’ll need a backup to recover them."))
            Text(stringResource(R.string.urgent_text),
                style = fonts.labelLarge, color = colors.error)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                TextButton({ privacy = true }) { Text(stringResource(R.string.privacy_title)) }
                ReportOptionsButton()
            }
        }
        Box(Modifier.padding(vertical = 14.dp)) { Primary(stringResource(R.string.next_step)) { notice = true } }
    }
}

private val lines = listOf(
    Triple("100", "Αστυνομία", "Police"),
    Triple("166", "ΕΚΑΒ", "Ambulance"),
    Triple("199", "Πυροσβεστική", "Fire service"),
    Triple("108", "Λιμενικό", "Coast guard"),
    Triple("15900", "Γραμμή SOS για γυναίκες", "SOS helpline for women"),
    Triple("1056", "Γραμμή SOS για τα παιδιά", "Children’s helpline")
)

@Composable
internal fun EmergencyPage(greek: Boolean, close: () -> Unit, open: (android.content.Intent) -> Boolean) {
    var unavailable by rememberSaveable { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()
    LaunchedEffect(unavailable) { if (unavailable != null) scroll.scrollTo(0) }

    fun request(number: String, sms: Boolean = false) {
        // Only the destination goes to the system dialer or SMS composer.
        val intent = if (sms) {
            require(number == "112")
            android.content.Intent(android.content.Intent.ACTION_SENDTO, "smsto:112".toUri())
        } else android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.fromParts("tel", number, null))
        unavailable = if (open(intent)) null else if (sms) "sms" else number
    }

    PageDialog(if (greek) "Άμεση βοήθεια" else tr("Urgent help"), greek, close) {
        Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(pageInsets),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            unavailable?.let { value ->
                Box(Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) {
                    val message = if (value == "sms") {
                        if (greek) "Δεν άνοιξαν τα μηνύματα. Στείλτε SMS στο 112 από κινητό ή ζητήστε από κάποιον να καλέσει."
                        else tr("Messages didn’t open. Text 112 from a mobile phone or ask someone to call.")
                    } else {
                        if (greek) "Δεν άνοιξε η εφαρμογή κλήσεων. Καλέστε το $value από άλλο τηλέφωνο."
                        else tr("The phone app didn’t open. Call {0} from another phone.", value)
                    }
                    Notice(message, urgent = true)
                }
            }
            EmergencyAction("112", if (greek) "Έκτακτη ανάγκη" else tr("Emergency services"),
                Icons.Outlined.Call, colors.error) { request("112") }
            EmergencyAction("112", if (greek) "Γραπτό μήνυμα (SMS)" else tr("Text message (SMS)"),
                Icons.Outlined.Sms, colors.errorContainer) { request("112", sms = true) }
            Text(if (greek) "Αν δεν μπορείτε να μιλήσετε, γράψτε σε SMS τι έγινε, πού, πότε και αν υπάρχουν τραυματίες."
                else tr("If you can’t speak, text what happened, where, when and whether anyone is injured."),
                style = fonts.bodyMedium)
            Text(if (greek) "Εσείς ξεκινάτε την κλήση ή στέλνετε το μήνυμα στην εφαρμογή που ανοίγει."
                else tr("You make the call or send the text in the app that opens."),
                style = fonts.bodySmall, color = colors.onSurfaceVariant)
            HorizontalDivider()
            lines.forEach { (number, el, en) ->
                EmergencyAction(number, if (greek) el else tr(en), Icons.Outlined.Call, colors.surface) { request(number) }
            }
        }
    }
}

@Composable
private fun EmergencyAction(number: String, label: String, icon: ImageVector, background: Color, click: () -> Unit) {
    Surface(onClick = click, shape = MaterialTheme.shapes.medium, color = background) {
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null)
            Text(label, Modifier.weight(1f), style = fonts.titleSmall)
            Text(number, style = fonts.titleLarge, softWrap = false)
        }
    }
}

@Composable
internal fun ProPage(greek: Boolean, billing: BillingState, close: () -> Unit, restore: () -> Unit, purchase: () -> Unit) {
    PageDialog(if (greek) "Τι περιλαμβάνει το Pro" else tr("What’s included in Pro"), greek, close) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(pageInsets), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            ProBanner(greek, billing.isProUnlocked)
            DetailLine(Icons.Outlined.Folder, if (greek) "Απεριόριστες ενεργές υποθέσεις" else tr("Unlimited active cases"),
                if (greek) "Κρατήστε το ιστορικό κάθε υπόθεσης και δείτε τις σχετικές διαδικασίες. Οι υπενθυμίσεις αφορούν μόνο επαληθευμένες προθεσμίες."
                else tr("Keep a timeline for each case and explore related options. Reminders are available only for verified deadlines."))
            DetailLine(Icons.Outlined.Image, if (greek) "Έγγραφα και φωτογραφίες" else tr("Documents and photos"),
                if (greek) "Επισυνάψτε αρχεία στην υπόθεση. Αν μια φωτογραφία περιέχει προσωπικά στοιχεία, μπορείτε να τα καλύψετε σε αντίγραφο."
                else tr("Add documents and photos to a case. Cover sensitive details on a copy and keep the original intact."))
            DetailLine(Icons.Outlined.FileDownload, if (greek) "Εξαγωγή και αντίγραφα ασφαλείας" else tr("Export and backup"),
                if (greek) "Αποθηκεύστε το προσχέδιο σε PDF ή επιλέξτε ποια αντίγραφα θα μπουν στο ZIP. Κρατήστε ξεχωριστά ένα κρυπτογραφημένο αντίγραφο ασφαλείας."
                else tr("Save your draft as a PDF or choose which redacted copies to include in a ZIP. You can also make an encrypted backup."))
            Text(if (greek) "Η αναζήτηση, ο κατάλογος φορέων και οι αριθμοί έκτακτης ανάγκης είναι δωρεάν. Χωρίς το Pro μπορείτε να έχετε έως δύο ενεργές υποθέσεις."
                else tr("Search, the directory and emergency numbers are free. You can keep up to two cases active at a time."), style = fonts.bodyMedium)
            Text(stringResource(R.string.pro_terms), style = fonts.bodyMedium)
            var rights by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth()) {
                OutlinedButton({ rights = !rights }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.pro_rights), Modifier.weight(1f, fill = false))
                    DisclosureArrow(rights)
                }
                Disclosure(rights) {
                    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.pro_restore_scope), style = fonts.bodyMedium)
                        Text(stringResource(R.string.pro_withdrawal), style = fonts.bodyMedium)
                        Text(stringResource(R.string.pro_remedies), style = fonts.bodyMedium)
                    }
                }
            }
            val offer = billing.paywall()
            offer.price?.let { price ->
                Primary(if (greek) "Αγορά Pro · $price" else tr("Buy Pro · {0}", price), onClick = purchase)
            }
            val status = when (offer.message) {
                StoreMessage.RESTORE_OFFLINE -> if (greek) "Δεν μπορέσαμε να ελέγξουμε την αγορά σας. Συνδεθείτε στο Google Play και δοκιμάστε ξανά."
                    else tr("We couldn’t check your purchase. Connect to Google Play and try again.")
                StoreMessage.NOT_FOUND -> if (greek) "Δεν βρέθηκε αγορά του Pro σε αυτόν τον λογαριασμό." else tr("We couldn’t find a Pro purchase for this account.")
                StoreMessage.PENDING -> if (greek) "Η πληρωμή σας εκκρεμεί. Δείτε στο Google Play αν χρειάζεται να κάνετε κάτι ακόμη."
                    else tr("Your payment is pending. Check Google Play to see if you need to do anything else.")
                StoreMessage.FAILED -> if (greek) "Η αγορά δεν ολοκληρώθηκε." else tr("The purchase didn’t go through.")
                StoreMessage.UNAVAILABLE -> if (greek) "Η αγορά του Pro δεν είναι διαθέσιμη αυτή τη στιγμή. Δοκιμάστε ξανά σε λίγο."
                    else tr("You can’t buy Pro right now. Please try again later.")
                null -> if (offer.checking) {
                    if (greek) "Έλεγχος τιμής στο Google Play…" else tr("Checking the price on Google Play…")
                } else null
            }
            if (status != null) Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = colors.onSurfaceVariant, style = fonts.bodyMedium)
            TextButton(restore, Modifier.fillMaxWidth()) {
                Text(if (greek) "Επαναφορά αγοράς από το Google Play" else tr("Restore purchase from Google Play"))
            }
        }
    }
}

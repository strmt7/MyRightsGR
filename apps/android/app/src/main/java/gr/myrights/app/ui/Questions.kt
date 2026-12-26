package gr.myrights.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.platform.LocalContext
import gr.myrights.domain.*
import gr.myrights.retrieval.LocalBm25Retriever
import gr.myrights.rules.*
import androidx.compose.ui.window.Dialog

internal data class Choice(val id: String, val el: String, val en: String)
internal data class Question(val key: String, val el: String, val en: String, val options: List<Choice> = emptyList())

internal val questions = listOf(
    Question("ferry_issue", "Τι συνέβη στο ταξίδι με πλοίο;", "What happened on the crossing?", listOf(
        Choice("cancel", "Ματαίωση δρομολογίου", "Cancelled sailing"),
        Choice("departure", "Καθυστέρηση αναχώρησης", "Departure delay"),
        Choice("arrival", "Καθυστερημένη άφιξη", "Late ferry arrival")
    )),
    Question("rail_issue", "Ποιο ήταν το πρόβλημα με το τρένο;", "What happened on the train journey?", listOf(
        Choice("cancel", "Ακύρωση τρένου", "Train cancellation"),
        Choice("delay", "Καθυστέρηση τρένου", "Train delay"),
        Choice("connection", "Χαμένη ανταπόκριση", "Missed train connection")
    )),
    Question("bus_issue", "Τι συνέβη στο δρομολόγιο;", "What happened on the coach journey?", listOf(
        Choice("cancel", "Ματαίωση λεωφορείου", "Cancelled coach"),
        Choice("delay", "Αναμονή στον σταθμό", "Delay at the terminal"),
        Choice("early", "Πρόωρη αναχώρηση", "Early departure")
    )),
    Question("tour_issue", "Τι αφορά το ταξιδιωτικό πακέτο;", "What is the package travel issue?", listOf(
        Choice("info", "Ασαφής προσφορά πακέτου", "Unclear package offer"),
        Choice("change", "Αλλαγή τιμής ή όρων πακέτου", "Package price or terms changed"),
        Choice("service", "Παροχή που έλειπε στο ταξίδι", "Missing package service")
    )),
    Question("lease_issue", "Τι αφορά η μίσθωση;", "What is the rental issue?", listOf(
        Choice("defect", "Ελάττωμα στο μίσθιο", "Defect in rented property"),
        Choice("return", "Παράδοση μισθίου", "Returning the property"),
        Choice("deposit", "Επιστροφή εγγύησης", "Return of rental deposit")
    )),
    Question("health_issue", "Τι χρειάζεστε από νοσοκομείο του ΕΣΥ;", "What do you need from an ESY public hospital?", listOf(
        Choice("complaint", "Παράπονο για νοσοκομείο", "Hospital complaint"),
        Choice("guidance", "Ενημέρωση ασθενούς", "Patient rights information"),
        Choice("access", "Πρόσβαση χωρίς ασφάλιση", "Access without insurance")
    )),
    Question("terms_issue", "Ποιος όρος καταναλωτικής σύμβασης σας απασχολεί;", "Which consumer contract term concerns you?", listOf(
        Choice("renew", "Αυτόματη ανανέωση", "Automatic renewal"),
        Choice("penalty", "Υψηλή χρέωση ακύρωσης", "High cancellation charge"),
        Choice("unilateral", "Μονομερής αλλαγή όρων", "Unilateral change")
    )),
    Question("geo_issue", "Πού εμφανίστηκε ο περιορισμός στην ΕΕ;", "Where did you encounter the EU shopping restriction?", listOf(
        Choice("redirect", "Ανακατεύθυνση ιστοσελίδας", "Website redirection"),
        Choice("payment", "Απόρριψη μέσου πληρωμής", "Payment method rejected"),
        Choice("pickup", "Άρνηση τοπικής παραλαβής", "Local collection refused")
    )),
    Question("debt_issue", "Τι παρατηρήσατε στις κλήσεις για οφειλή;", "What happened during the debt calls?", listOf(
        Choice("frequency", "Επαναλαμβανόμενες κλήσεις", "Repeated debt calls"),
        Choice("third", "Γνωστοποίηση σε τρίτο", "Disclosure to another person"),
        Choice("hidden", "Κλήση με απόκρυψη", "Withheld caller ID")
    )),
    Question("bank_supervision_issue", "Τι επιδιώκετε από την τράπεζα;", "What is your goal in a bank dispute?", listOf(
        Choice("report", "Εποπτική αναφορά", "Supervisory report"),
        Choice("mediation", "Ατομική τραπεζική διαφορά", "Individual banking dispute")
    )),
    Question("counterparty_type", "Με ποιον έχετε διαφορά;", "Who is the dispute with?", listOf(
        Choice("private_business", "Επιχείρηση", "Business"),
        Choice("public_authority", "Δημόσια αρχή", "Public authority"),
        Choice("individual", "Ιδιώτη", "Private individual")
    )),
    Question("public_scope", "Ποια δημόσια αρχή αφορά η υπόθεση;", "Which public authority is involved?", listOf(
        Choice("gr", "Ελληνική δημόσια αρχή", "A Greek public authority"),
        Choice("eu_right", "Αρχή άλλης χώρας της ΕΕ ή του ΕΟΧ και πιθανή παραβίαση δικαιώματος της ΕΕ",
            "An authority in another EU or EEA country and a possible breach of EU rights"),
        Choice("other", "Άλλη περίπτωση", "Another situation")
    )),
    Question("personal_purchase", "Η αγορά αφορά προσωπική χρήση εκτός επαγγελματικής δραστηριότητας;", "Is this a personal purchase outside your business or profession?"),
    Question("contract_channel", "Πού έγινε η αγορά;", "Where did you make the purchase?", listOf(
        Choice("online", "Διαδίκτυο", "Online"), Choice("distance", "Άλλη εξ αποστάσεως αγορά", "Other distance sale"),
        Choice("off_premises", "Εκτός καταστήματος", "Off premises"), Choice("store", "Κατάστημα", "In store")
    )),
    Question("issue_type", "Τι αφορά το πρόβλημα;", "What is the issue?", listOf(
        Choice("defect", "Ελάττωμα", "Defect"), Choice("non_conformity", "Διαφορετικό προϊόν", "Item not as described"),
        Choice("warranty", "Εγγύηση", "Warranty"), Choice("digital_content", "Ψηφιακό περιεχόμενο", "Digital content")
    )),
    Question("prior_company_contact", "Στείλατε ήδη γραπτό παράπονο στην εταιρεία;", "Have you complained to the company in writing?"),
    Question("unresolved", "Προσπαθήσατε να λύσετε τη διαφορά γραπτώς χωρίς αποτέλεσμα;", "Have your written attempts to resolve this with the seller failed?"),
    Question("seller_location", "Πού έχει την έδρα του ο πωλητής;", "Where is the seller established?", listOf(
        Choice("gr", "Ελλάδα", "Greece"), Choice("other_eu", "Άλλη χώρα της ΕΕ", "Another EU country"),
        Choice("norway", "Νορβηγία", "Norway"), Choice("iceland", "Ισλανδία", "Iceland"),
        Choice("uk", "Ηνωμένο Βασίλειο", "United Kingdom"), Choice("other", "Αλλού", "Elsewhere")
    )),
    Question("lawful_receipt", "Εκδόθηκε νόμιμο παραστατικό για τη συναλλαγή;", "Was a lawful receipt or equivalent document issued?"),
    Question("resident_gr", "Διαμένετε στην Ελλάδα;", "Do you live in Greece?"),
    Question("purchase_proof", "Έχετε αποδεικτικό αγοράς, όπως απόδειξη ή επιβεβαίωση παραγγελίας;", "Do you have proof of purchase such as a receipt or order confirmation?"),
    Question("court_filed", "Έχει αρχίσει ποτέ δικαστική διαδικασία για την υπόθεση;", "Have court proceedings ever started in this matter?"),
    Question("financial_proceedings", "Εξετάζει ή έχει εξετάσει τη διαφορά δικαστήριο ή άλλος φορέας εξωδικαστικής επίλυσης;", "Is a court or another dispute resolution body examining this dispute, or has one already examined it?"),
    Question("participating_provider", "Συμμετέχει ο πάροχος στην Ελλάδα στη διαδικασία του Ελληνικού Χρηματοοικονομικού Μεσολαβητή;", "Does the provider in Greece participate in the Hellenic Financial Ombudsman procedure?"),
    Question("policy_or_restructuring", "Αφορά το αίτημα εμπορική πολιτική του παρόχου ή ρύθμιση οφειλών;", "Does this request concern the provider’s business policy or debt restructuring?"),
    Question("pending_in_court", "Εκκρεμεί η υπόθεση σε δικαστήριο;", "Is the case already in court?"),
    Question("wants_anonymous", "Θέλετε ανώνυμη καταγγελία;", "Do you want to report anonymously?"),
    Question("desired_outcome", "Τι επιδιώκετε;", "What outcome are you seeking?", listOf(
        Choice("individual_redress", "Αποκατάσταση", "Redress"),
        Choice("supervisory_report", "Εποπτικό έλεγχο", "Supervisory review")
    )),
    Question("region", "Περιοχή ή δήμος", "Area or municipality"),
    Question("event_date", "Ημερομηνία συμβάντος", "Event date")
)

internal fun relevantQuestions(key: String, catalog: CatalogPackage, engine: RightsGraphEngine): List<Question> {
    val facts = mapOf("sector" to key)
    val fields = catalog.procedures.filter { procedure ->
        procedure.predicates.any { it.factKey == "sector" && engine.evaluatePredicate(it, facts) == TriState.TRUE }
    }.flatMap { it.predicates }.map { it.factKey }.toSet()
    return questions.filter { it.key in fields }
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
internal fun Details(state: Intake, greek: Boolean, catalog: CatalogPackage, engine: RightsGraphEngine,
    back: () -> Unit, next: () -> Unit) {
    val sector = state.sector ?: return
    val fields = remember(sector, catalog) { relevantQuestions(sector.key, catalog, engine) }
        .filter { field -> state.isRelevant(field.key) }
    val date = state.answers["event_date"].orEmpty()
    val badDate = date.isNotEmpty() && !validDate(date)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pageInsets, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            StepBack(if (greek) "Κατηγορίες" else "Categories", back)
            Heading(sector.label(greek), if (fields.isEmpty()) {
                if (greek) "Δεν χρειάζονται άλλες πληροφορίες για την αναζήτηση." else "No more information is needed for this search."
            } else if (greek) "Απαντήστε μόνο σε όσα γνωρίζετε." else "Only answer what you know.")
        }
        items(fields, key = { it.key }) { field ->
            val title = if (greek) field.el else field.en
            val value = state.answers[field.key]
            when (field.key) {
                "event_date", "region" -> {
                    val isDate = field.key == "event_date"
                    OutlinedTextField(
                        value.orEmpty(), { state.answer(field.key, it.take(if (isDate) 10 else 120)) },
                        Modifier.fillMaxWidth(), label = { Text(title) }, singleLine = true,
                        isError = isDate && badDate, supportingText = if (isDate) {
                            { Text(if (greek) "Έτος-μήνας-ημέρα, π.χ. 2026-03-21. Αφήστε κενό αν δεν γνωρίζετε."
                                else "Year-month-day, e.g. 2026-03-21. Leave blank if unknown.") }
                        } else null
                    )
                }
                else -> Panel(Modifier.animateItem()) {
                    Text(title, style = fonts.titleMedium, modifier = Modifier.semantics { heading() })
                    if (field.key == "participating_provider") {
                        Text(if (greek) "Ελέγξτε τους όρους και τους συμμετέχοντες παρόχους στην επίσημη σελίδα."
                            else "Check the criteria and participating providers on the official site.", style = fonts.bodySmall)
                        ReferenceLink("src_hobis_scope", catalog, greek)
                    }
                    AnswerChoices(field, value, greek) { state.answer(field.key, it) }
                }
            }
        }
        item { Primary(if (greek) "Προβολή επιλογών" else "View options", !badDate, next) }
    }
}

private fun Choice.label(greek: Boolean) = if (greek) el else en

@Composable
internal fun AnswerChoices(field: Question, value: String?, greek: Boolean, answer: (String) -> Unit) {
    val choices = remember(field) {
        field.options.ifEmpty { listOf(Choice("true", "Ναι", "Yes"), Choice("false", "Όχι", "No")) } +
            Choice("", "Δεν ξέρω", "Unsure")
    }
    if (field.options.size < 4) {
        RadioChoices(choices, value, greek, field.options.isNotEmpty(), answer)
        return
    }

    // Longer lists should not push the remaining questions several screens away.
    val title = if (greek) field.el else field.en
    val current = choices.firstOrNull { it.id == value }
    var picking by remember(field) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(MaterialTheme.shapes.small)
        .background(if (current == null) colors.surfaceVariant else colors.primaryContainer)
        .clickable(role = Role.Button, onClickLabel = title) { picking = true }
        .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        val color = if (current == null) colors.onSurfaceVariant else colors.onPrimaryContainer
        Text(current?.label(greek) ?: if (greek) "Επιλέξτε αν γνωρίζετε" else "Choose if known",
            Modifier.weight(1f), color = color, style = fonts.labelLarge)
        Icon(Icons.Outlined.ExpandMore, null, tint = color)
    }
    if (picking) {
        Dialog(onDismissRequest = { picking = false }) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surface) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp)
                    .semantics { paneTitle = title }, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(title, Modifier.semantics { heading() }, style = fonts.titleLarge)
                    RadioChoices(choices, value, greek, true) { selected ->
                        answer(selected)
                        picking = false
                    }
                    TextButton(onClick = { picking = false }, modifier = Modifier.align(Alignment.End)) {
                        Text(if (greek) "Άκυρο" else "Cancel")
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
            val selected = choice.id == value.orEmpty()
            val fill by animateColorAsState(if (selected) colors.primaryContainer else colors.surfaceVariant,
                animationSpec = tween(130), label = "choice")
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
    retriever: LocalBm25Retriever, back: () -> Unit, emergency: () -> Unit,
    create: (RouteMatch, String, Map<String, String>) -> Unit) {
    val facts = state.facts()
    val result = remember(facts, state.query, catalog, greek) { engine.route(facts, retriever.search(state.query), isGreek = greek) }
    val context = LocalContext.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pageInsets, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            StepBack(if (greek) "Αλλαγή απαντήσεων" else "Change answers", back)
            Heading(if (greek) "Επιλογές" else "Options", state.sector?.label(greek))
        }
        if (result.emergencyTriggered) {
            item { Primary(if (greek) "Άμεση βοήθεια · 112" else "Urgent help · 112", onClick = emergency) }
        } else if (result.abstained) {
            item {
                val missing = questions.filter { it.key in result.missingCriticalFacts && state.isRelevant(it.key) }
                Panel {
                    if (missing.isEmpty()) {
                        Text(if (greek) "Δεν βρέθηκε κατάλληλη διαδικασία" else "No matching procedure", style = fonts.titleLarge)
                        Text(if (greek) "Ο κατάλογος δεν καλύπτει αυτόν τον συνδυασμό απαντήσεων. Μπορείτε να ελέγξετε την κατηγορία ή να αναζητήσετε φορέα στις Αρχές."
                            else "These answers are outside the current catalog. Check the category or use the directory to find an authority.")
                    } else {
                        Text(if (greek) "Χρειάζονται περισσότερα στοιχεία" else "More information needed", style = fonts.titleLarge)
                        Text(if (greek) "Απαντήστε αν γνωρίζετε τα παρακάτω." else "Answer these questions if you can.")
                        missing.forEach { Text("• " + if (greek) it.el else it.en) }
                    }
                    Primary(if (greek) "Έλεγχος απαντήσεων" else "Review answers", onClick = back)
                }
            }
        } else {
            if (!result.catalogFresh || catalog.status == CatalogStatus.draft) item {
                Notice(result.freshnessWarning ?: if (greek) "Δοκιμαστικές πληροφορίες. Εκκρεμεί νομικός έλεγχος. Δεν αποτελούν νομική συμβουλή."
                    else "Preview pending legal review. For information only, without legal advice.")
            }
            val earlier = result.earlierContactIds
            val followUps = result.eligible.filter { it.procedure.id in earlier }.flatMap { it.escalatesTo }.toSet()
            items(result.eligible, key = { it.procedure.id }) { match ->
                val p = match.procedure
                val authority = match.authority
                var more by remember { mutableStateOf(false) }
                Panel {
                    if (p.id in earlier) {
                        DetailLine(Icons.Outlined.History,
                            if (greek) "Αρχική επικοινωνία" else "Earlier contact",
                            if (greek) "Αναφέρατε ότι επικοινωνήσατε γραπτώς. Ελέγξτε τι κρατήσατε από αυτό το βήμα."
                            else "You reported writing to the company. Check what you kept from that step.")
                        HorizontalDivider()
                    } else if (p.id in followUps) {
                        Text(if (greek) "Μετά την επικοινωνία σας" else "After your complaint",
                            style = fonts.titleMedium, color = colors.primary)
                    }
                    Text(if (greek) authority.nameEl else authority.nameEn, style = fonts.labelMedium, color = colors.primary)
                    Text(if (greek) p.titleEl else p.titleEn, style = fonts.titleLarge, modifier = Modifier.semantics { heading() })
                    Text(if (greek) p.summaryEl else p.summaryEn, style = fonts.bodyMedium)
                    val information = p.channel.channelType == "information_only"
                    if (information) {
                        Text(if (greek) "Πηγή ενημέρωσης μόνο. Δεν αποστέλλεται αίτημα."
                            else "Reference only. No request is sent.", style = fonts.labelMedium, color = colors.primary)
                        (if (greek) p.exclusionsEl else p.exclusionsEn).forEach { Notice(it) }
                    }
                    if (p.reviewStatus != "reviewed" && catalog.status != CatalogStatus.draft) Text(if (greek) "Υπό νομικό έλεγχο" else "Awaiting legal review",
                        color = colors.tertiary, style = fonts.labelMedium)
                    ReviewPolicy.deadline(catalog, p)?.let {
                        Text(if (greek) it.noteEl else it.noteEn, style = fonts.labelLarge)
                    }
                    match.warnings.filterNot { it == result.freshnessWarning }.forEach { Notice(it) }
                    val expandedLabel = if (greek) "Αναπτύχθηκε" else "Expanded"
                    val collapsedLabel = if (greek) "Σε σύμπτυξη" else "Collapsed"
                    TextButton({ more = !more }, modifier = Modifier.semantics {
                        stateDescription = if (more) expandedLabel else collapsedLabel
                    }, contentPadding = PaddingValues(horizontal = 2.dp)) {
                        Text(if (greek) "Όροι, αποδεικτικά και πηγές" else "Limits, evidence and sources", Modifier.weight(1f, fill = false))
                        Icon(if (more) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                    }
                    AnimatedVisibility(more) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!information) (if (greek) p.exclusionsEl else p.exclusionsEn).forEach { Text(it, style = fonts.bodyMedium) }
                            Text(if (greek) "Χρήσιμα στοιχεία" else "What to gather", style = fonts.titleSmall)
                            (if (greek) p.evidenceChecklistEl else p.evidenceChecklistEn).forEach { Text("• $it", style = fonts.bodyMedium) }
                            References(p, catalog, greek)
                        }
                    }
                    Primary(if (greek) "Νέος φάκελος" else "Create case") { create(match, state.query, facts) }
                    OutlinedButton({ openVerifiedUrl(context, authority.officialUrl, authority) }, Modifier.fillMaxWidth()) {
                        Text(authority.officialDomain, Modifier.weight(1f, fill = false))
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

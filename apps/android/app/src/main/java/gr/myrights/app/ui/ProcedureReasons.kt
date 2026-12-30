package gr.myrights.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import gr.myrights.app.R
import gr.myrights.domain.CatalogPackage
import gr.myrights.rules.ExplainedCondition
import gr.myrights.rules.RoutingResult

internal fun RoutingResult.openQuestions(state: Intake): List<Question> =
    questions.filter { (it.key in missingCriticalFacts || it.key in optionalQuestions) && state.isRelevant(it.key) }
        .map { it.forTopic(state.sector?.key.orEmpty()) }

@Composable
internal fun Question.answerLabel(greek: Boolean): (String) -> String {
    val yes = stringResource(R.string.yes_answer)
    val no = stringResource(R.string.no_answer)
    val unknown = stringResource(R.string.unknown_answer)
    return { id ->
        val answer = options.firstOrNull { it.id == id }
        when {
            answer != null -> if (greek) answer.el else tr(answer.en)
            id == "true" -> yes
            id == "false" -> no
            else -> unknown
        }
    }
}

@Composable
internal fun DraftGuideLabel(greek: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.tertiary)
        Text(if (greek) "Εκκρεμεί νομικός έλεγχος" else tr("Awaiting legal review of the guides"),
            style = fonts.bodySmall, color = colors.tertiary)
    }
}

/** Keep the scope of each reason visible, especially when another route remains open. */
@Composable
internal fun ProcedureReasons(
    reasons: List<ExplainedCondition>, state: Intake, catalog: CatalogPackage, greek: Boolean,
    chat: ConversationState? = null
) {
    val p = reasons.first().procedure
    Panel(Modifier.testTag("reasons-" + p.id)) {
        if (reasons.any { it.note in p.explanations }) {
            Text(if (greek) p.titleEl else tr(p.titleEn), Modifier.fillMaxWidth(),
                style = fonts.labelMedium, color = colors.primary)
        }
        val current = reasons.all { it.currentIn(catalog) }
        for ((i, reason) in reasons.withIndex()) {
            val item = reason.note
            if (i > 0) HorizontalDivider()
            val field = questions.singleOrNull { it.key == item.factKey }?.forTopic(state.sector?.key.orEmpty())
            if (current) {
                Text(if (greek) item.headlineEl else tr(item.headlineEn), style = fonts.titleLarge,
                    modifier = Modifier.fillMaxWidth().semantics { heading() })
                Text(if (greek) item.reasonEl else tr(item.reasonEn),
                    Modifier.fillMaxWidth().testTag("reason-" + p.id + "-" + item.factKey), style = fonts.bodyMedium)
                Text(if (greek) item.nextEl else tr(item.nextEn), Modifier.fillMaxWidth(), style = fonts.bodyMedium)
            }
            if (field == null || !state.isRelevant(field.key)) continue
            key(item.factKey, item.answer) {
                val prompt = if (greek) field.el else tr(field.en)
                val label = field.answerLabel(greek)
                var editing by remember { mutableStateOf(false) }
                if (!current || editing) {
                    Text(prompt, style = fonts.titleSmall)
                    if (!editing) Text(label(item.answer), style = fonts.bodyMedium)
                }
                if (editing) {
                    Column(Modifier.fillMaxWidth().testTag("edit-" + item.factKey),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuestionHelp(field, catalog, greek)
                        AnswerChoices(field, state.answers[field.key], greek) { id ->
                            if (id != item.answer) {
                                chat?.confirmAnswer(prompt, label(id))
                                state.answer(field.key, id)
                            }
                            editing = false
                        }
                    }
                }
                TextButton(onClick = { editing = !editing }, modifier = Modifier.testTag("correct-" + item.factKey)) {
                    if (!editing) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(if (editing) (if (greek) "Άκυρο" else tr("Cancel"))
                        else if (greek) "Αλλαγή απάντησης" else tr("Change this answer"))
                }
            }
        }
        if (!current) Notice(if (greek) "Οι πληροφορίες χρειάζονται επανέλεγχο. Συμβουλευτείτε την επίσημη πηγή πριν προχωρήσετε."
            else tr("This guidance is due for review. Check the official source before acting."))
        for (id in reasons.flatMap { it.note.sourceIds }.distinct()) {
            val source = catalog.sourceById(id) ?: continue
            ReferenceLink(id, catalog, greek, if (greek) source.titleEl else tr(source.titleEn), "reason-" + p.id)
        }
    }
}

@Composable
internal fun MissingAnswers(
    fields: List<Question>, state: Intake, catalog: CatalogPackage, greek: Boolean,
    chat: ConversationState? = null
) {
    if (fields.isEmpty()) return
    Panel(Modifier.testTag("missing-answers")) {
        Text(if (greek) "Τι μένει να διευκρινιστεί" else tr("Details still to check"),
            style = fonts.titleMedium, modifier = Modifier.semantics { heading() })
        for (field in fields) key(field.key) {
            val prompt = if (greek) field.el else tr(field.en)
            if (field.key == "event_date" || field.key == "region") {
                ConfirmDetail(state, field, greek) { chat?.confirmAnswer(prompt, it) }
            } else {
                Column(Modifier.fillMaxWidth().testTag("missing-" + field.key),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(prompt, style = fonts.titleSmall)
                    QuestionHelp(field, catalog, greek)
                    val label = field.answerLabel(greek)
                    AnswerChoices(field, state.answers[field.key], greek) { id ->
                        chat?.confirmAnswer(prompt, label(id))
                        state.answer(field.key, id)
                    }
                }
            }
        }
    }
}

@Composable
internal fun QuestionHelp(field: Question, catalog: CatalogPackage, greek: Boolean) {
    if (field.key == "mobbing_stage") {
        Text(if (greek) "Μετρήστε από την ημέρα που καταθέσατε την αναφορά στον φορέα σας, στον εποπτεύοντα φορέα ή στον αρμόδιο Συνήγορο του Πολίτη. Αν κινδυνεύετε τώρα, καλέστε το 112."
            else tr("Count from the day you filed with your employer, its supervisory body or the Ombudsman where competent. In immediate danger, call 112."), style = fonts.bodySmall)
        ReferenceLink("src_public_work_internal", catalog, greek, tagPrefix = "question")
        ReferenceLink("src_nta_work_check", catalog, greek, tagPrefix = "question")
    }
    if (field.key == "omb_age") {
        Text(if (greek) "Ελέγξτε την ημερομηνία που ενημερωθήκατε για την πράξη ή την παράλειψη. Αν ο χρόνος είναι οριακός ή η παράλειψη συνεχίζεται, ζητήστε έλεγχο από τον Συνήγορο."
            else tr("Check when you learned of the action or omission. If you’re close to a time limit or the omission is ongoing, ask the Ombudsman to check."), style = fonts.bodySmall)
        ReferenceLink("src_gr_omb_time", catalog, greek, tagPrefix = "question")
    }
    if (field.key == "omb_appeal") {
        Text(if (greek) "Δείτε πώς ονομάζεται η προσφυγή στην απόφαση της υπηρεσίας. Μια απλή αίτηση ή υπενθύμιση δεν είναι ενδικοφανής προσφυγή."
            else tr("Look for the name of the appeal on the decision. An ordinary request or reminder is not a formal administrative appeal."), style = fonts.bodySmall)
        ReferenceLink("src_ombudsman_law", catalog, greek, tagPrefix = "question")
        ReferenceLink("src_gr_omb_time", catalog, greek, tagPrefix = "question")
    }
    if (field.key == "public_scope") {
        Text(if (greek) "Στον Ευρωπαϊκό Οικονομικό Χώρο (ΕΟΧ) ανήκουν οι χώρες της ΕΕ, η Ισλανδία, το Λιχτενστάιν και η Νορβηγία. Ένα παράδειγμα είναι η αναγνώριση στην Ελλάδα χρόνου ασφάλισης από εργασία σε άλλη χώρα του ΕΟΧ."
            else tr("The European Economic Area (EEA) includes the EU countries, Iceland, Liechtenstein and Norway. One example is asking Greece to recognise social insurance periods from work in another EEA country."), style = fonts.bodySmall)
        ReferenceLink("src_eu_solvit", catalog, greek, tagPrefix = "question")
        ReferenceLink("src_solvit", catalog, greek, tagPrefix = "question")
    }
    if (field.key == "wants_anonymous") {
        Text(if (greek) "Μπορείτε να ζητήσετε έλεγχο ανώνυμα. Για να συζητηθεί η διαφορά σας με τον εργοδότη, χρειάζεται αίτηση με τα στοιχεία σας."
            else tr("You can ask for an inspection anonymously. To have your dispute heard with your employer, you’ll need to give your details on the application."), style = fonts.bodySmall)
        ReferenceLink("src_hli_dispute", catalog, greek, tagPrefix = "question")
        ReferenceLink("src_hli_anonymous", catalog, greek, tagPrefix = "question")
    }
    if (field.key == "flight_route") {
        Text(if (greek) "Για δύο ξεχωριστές κρατήσεις, δείτε κάθε πτήση χωριστά. Στην επιστροφή μετρά το αεροδρόμιο απ’ όπου επιστρέφετε. Δείτε στο εισιτήριο ποια εταιρεία εκτελεί την πτήση."
            else tr("Check separate bookings one at a time. For a return flight, use the airport you’re flying back from. Look for “operated by” on your ticket."), style = fonts.bodySmall)
        ReferenceLink("src_air_rights", catalog, greek, tagPrefix = "question")
    }
    if (field.key == "arrival_delay") {
        Text(if (greek) "Συγκρίνετε την ώρα άφιξης που έγραφε το εισιτήριο με την ώρα που άνοιξε η πρώτη πόρτα για αποβίβαση στον τελικό προορισμό."
            else tr("Compare the scheduled arrival on your ticket with the time the first door opened to let passengers off at your final destination."), style = fonts.bodySmall)
        ReferenceLink("src_air_arrival", catalog, greek, tagPrefix = "question")
    }
    if (field.key == "replacement_week" || field.key == "replacement_late") {
        Text(if (greek) "Συγκρίνετε και τις δύο ώρες με το αρχικό εισιτήριο. Αν δεν σας πρότειναν άλλη πτήση, επιλέξτε «Όχι»."
            else tr("Compare both times with your original ticket. Choose “No” if you weren’t offered another flight."), style = fonts.bodySmall)
        ReferenceLink("src_eu_flight", catalog, greek, tagPrefix = "question")
    }
    if (field.key == "flight_reply") {
        Text(if (greek) "Οι 6 εβδομάδες αναφέρονται στο έντυπο καταγγελίας. Αν έχετε ήδη απάντηση με την οποία διαφωνείτε, δεν χρειάζεται να περιμένετε."
            else tr("The complaint form mentions 6 weeks. If you already have a reply you disagree with, you don’t need to wait."), style = fonts.bodySmall)
        ReferenceLink("src_air_form", catalog, greek, tagPrefix = "question")
    }
    if (field.key == "privacy_reply") {
        Text(if (greek) "Δείτε πότε παρέλαβαν το αίτημα και αν σας ενημέρωσαν εγκαίρως για παράταση."
            else tr("Check when the organisation received your request and whether it told you in time about an extension."),
            style = fonts.bodySmall)
        ReferenceLink("src_dpa_gr", catalog, greek, tagPrefix = "question")
    }
    if (field.key == "participating_provider") {
        Text(if (greek) "Στην ιστοσελίδα του Μεσολαβητή θα βρείτε τις προϋποθέσεις και τα ιδρύματα που συμμετέχουν."
            else tr("The Ombudsman’s website lists the criteria and participating providers."), style = fonts.bodySmall)
        ReferenceLink("src_hobis_scope", catalog, greek)
    }
}

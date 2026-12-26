package gr.myrights.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.PhoneCallback
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import gr.myrights.domain.*
import gr.myrights.retrieval.EmergencyDetector
import gr.myrights.retrieval.LocalBm25Retriever
import gr.myrights.rules.*
import java.time.LocalDate

internal data class Sector(val key: String, val el: String, val en: String, val icon: ImageVector) {
    fun label(greek: Boolean) = if (greek) el else en
}

internal val sectors = listOf(
    Sector("consumer", "Αγορές", "Shopping", Icons.Outlined.ShoppingBag),
    Sector("courier", "Δέματα", "Parcels", Icons.Outlined.LocalShipping),
    Sector("telecom", "Τηλεφωνία", "Telecoms", Icons.Outlined.CellTower),
    Sector("energy", "Ενέργεια", "Energy", Icons.Outlined.Bolt),
    Sector("banking", "Τράπεζες", "Banking", Icons.Outlined.AccountBalance),
    Sector("labour", "Εργασία", "Work", Icons.Outlined.WorkOutline),
    Sector("water", "Νερό", "Water", Icons.Outlined.WaterDrop),
    Sector("privacy", "Απόρρητο", "Privacy", Icons.Outlined.Lock),
    Sector("insurance", "Ασφάλιση", "Insurance", Icons.Outlined.HealthAndSafety),
    Sector("flight", "Πτήσεις", "Flights", Icons.Outlined.Flight),
    Sector("public_admin", "Δημόσιο", "Public services", Icons.Outlined.Apartment),
    Sector("tax", "Φόροι", "Tax", Icons.AutoMirrored.Outlined.ReceiptLong),
    Sector("social_security", "e-ΕΦΚΑ", "e-EFKA", Icons.Outlined.Badge),
    Sector("food_health", "Τρόφιμα", "Food safety", Icons.Outlined.Restaurant),
    Sector("property_environment", "Δόμηση", "Construction", Icons.Outlined.HomeWork),
    Sector("fraud_criminal", "Απάτη", "Fraud", Icons.Outlined.GppBad),
    Sector("ferry", "Πλοία", "Ferries", Icons.Outlined.DirectionsBoat),
    Sector("rail", "Τρένα", "Rail", Icons.Outlined.Train),
    Sector("bus", "Λεωφορεία", "Coaches", Icons.Outlined.DirectionsBus),
    Sector("tour", "Ταξιδιωτικά πακέτα", "Travel packages", Icons.Outlined.Luggage),
    Sector("lease", "Ενοίκιο", "Renting", Icons.Outlined.Key),
    Sector("health", "Υγεία", "Health", Icons.Outlined.LocalHospital),
    Sector("terms", "Συμβάσεις", "Contracts", Icons.AutoMirrored.Outlined.Article),
    Sector("geo", "Αγορές στην ΕΕ", "EU shopping", Icons.Outlined.Public),
    Sector("debt", "Οχλήσεις", "Debt calls", Icons.AutoMirrored.Outlined.PhoneCallback),
    Sector("bank_supervision", "Εποπτεία τραπεζών", "Bank oversight", Icons.Outlined.AssuredWorkload)
)

internal enum class Stage { Start, Details, Results }

@Stable
internal class Intake {
    val description = TextFieldState()
    val query get() = description.text.toString()
    var stage by mutableStateOf(Stage.Start)
    var sector by mutableStateOf<Sector?>(null)
    var expanded by mutableStateOf(false)
    var submitted by mutableStateOf<String?>(null)
    val searching get() = submitted == query
    val answers = mutableStateMapOf<String, String>()

    private var answeredFor: String? = null

    fun choose(item: Sector) {
        if (item != sector || answeredFor != query) answers.clear()
        answeredFor = query
        sector = item
        stage = Stage.Details
    }

    fun back() {
        stage = if (stage == Stage.Results) Stage.Details else Stage.Start
    }

    fun isRelevant(key: String): Boolean {
        if (key == "counterparty_type") return true
        when (sector?.key) {
            "consumer" -> {
                if (answers["counterparty_type"] != "private_business") return false
                if (key == "personal_purchase") return true
                if (answers["personal_purchase"] != "true") return false
                val contacted = answers["prior_company_contact"] == "true"
                val mediation = contacted && answers["unresolved"] == "true"
                val seller = answers["seller_location"]
                return when (key) {
                    "event_date" -> answers["contract_channel"] in setOf("online", "distance", "off_premises") ||
                        answers["issue_type"] in setOf("defect", "non_conformity", "warranty")
                    "unresolved" -> contacted
                    "seller_location" -> mediation
                    "lawful_receipt", "court_filed" -> mediation && seller == "gr"
                    "resident_gr", "purchase_proof", "pending_in_court" ->
                        mediation && seller in setOf("other_eu", "norway", "iceland", "uk")
                    else -> true
                }
            }
            "banking" -> return when (key) {
                "participating_provider", "policy_or_restructuring" ->
                    answers["prior_company_contact"] == "true" && answers["financial_proceedings"] == "false"
                else -> true
            }
            "public_admin" -> Unit
            else -> return true
        }
        if (answers["counterparty_type"] != "public_authority") return false
        return when (key) {
            "court_filed" -> answers["public_scope"] == "eu_right"
            "desired_outcome" -> answers["public_scope"] == "gr"
            else -> true
        }
    }

    fun answer(key: String, value: String?) {
        if (value.isNullOrBlank()) answers.remove(key) else answers[key] = value
        answers.keys.filterNot(::isRelevant).forEach(answers::remove)
    }

    fun facts(): Map<String, String> = buildMap {
        sector?.let { put("sector", it.key) }
        for ((key, value) in answers) {
            if (value.isNotBlank() && (key != "event_date" || validDate(value))) put(key, value.trim())
        }
    }
}

internal fun validDate(value: String) = value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) &&
    runCatching { LocalDate.parse(value).year > 0 }.getOrDefault(false)

// Search can reorder the categories. It can never confirm a fact on a person's behalf.
internal fun suggestions(scores: Map<String, Double>, catalog: CatalogPackage, engine: RightsGraphEngine): List<Sector> {
    val matches = linkedSetOf<Sector>()
    scores.entries.sortedByDescending { it.value }.forEach { (id, score) ->
        if (score <= 0.0) return@forEach
        val rule = catalog.procedureById(id)?.predicates?.firstOrNull { it.factKey == "sector" } ?: return@forEach
        sectors.firstOrNull { engine.evaluatePredicate(rule, mapOf("sector" to it.key)) == TriState.TRUE }?.let(matches::add)
    }
    return matches.take(4)
}

@Composable
internal fun IntakeTab(
    state: Intake, active: Boolean, catalog: CatalogPackage, engine: RightsGraphEngine,
    retriever: LocalBm25Retriever, isGreek: Boolean, onEmergency: () -> Unit,
    onCreateCase: (RouteMatch, String, Map<String, String>) -> Unit
) {
    val focus = LocalFocusManager.current
    val urgent = remember(state.query) { EmergencyDetector.isEmergency(state.query) }
    val back = { focus.clearFocus(); state.back() }
    BackHandler(enabled = active && state.stage != Stage.Start, onBack = back)
    AnimatedContent(state.stage, transitionSpec = {
        val sign = if (targetState > initialState) 1 else -1
        (slideInHorizontally(tween(265, easing = LinearOutSlowInEasing)) { sign * it / 7 } + fadeIn(tween(170, 45)))
            .togetherWith(fadeOut(tween(90))).using(null)
    }, label = "case steps") { step ->
        when (step) {
            Stage.Start -> Start(state, isGreek, urgent, onEmergency, catalog, engine, retriever)
            Stage.Details -> Details(state, isGreek, catalog, engine, back) {
                focus.clearFocus()
                state.stage = Stage.Results
            }
            Stage.Results -> Results(state, isGreek, catalog, engine, retriever, back, onEmergency, onCreateCase)
        }
    }
}

@Composable
private fun Start(
    state: Intake, greek: Boolean, urgent: Boolean, emergency: () -> Unit,
    catalog: CatalogPackage, engine: RightsGraphEngine, retriever: LocalBm25Retriever
) {
    val focus = LocalFocusManager.current
    val suggested = remember(state.searching, state.submitted, catalog) {
        if (state.searching) suggestions(retriever.search(state.query), catalog, engine) else emptyList()
    }
    val ordered = remember(suggested, state.expanded) {
        (suggested + sectors).distinct().take(if (state.expanded) sectors.size else 6)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth / LocalDensity.current.fontScale
        val count = when {
            width >= 542.dp -> 3
            width >= 327.dp -> 2
            else -> 1
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pageInsets, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Heading(if (greek) "Τι συνέβη;" else "What happened?",
                    if (greek) "Γράψτε λίγα λόγια ή επιλέξτε κατηγορία."
                    else "Describe it or pick a category.")
            }
            item {
                if (urgent) {
                    Box(Modifier.clickable(role = Role.Button, onClick = emergency).semantics { liveRegion = LiveRegionMode.Assertive }) {
                        Notice(if (greek) "Σε άμεσο κίνδυνο καλέστε το 112. Δείτε τις γραμμές βοήθειας."
                            else "In immediate danger, call 112. View emergency numbers.", true)
                    }
                }
                Composer(state, greek) {
                    focus.clearFocus()
                    state.submitted = state.query
                }
            }
            item {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(if (greek) "Κατηγορίες" else "Categories",
                        style = fonts.titleLarge, modifier = Modifier.semantics { heading() })
                    TextButton({ state.expanded = !state.expanded }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Text(if (state.expanded) (if (greek) "Λιγότερες" else "Fewer")
                            else if (greek) "Όλες (${sectors.size})" else "All (${sectors.size})", style = fonts.labelMedium)
                        Icon(if (state.expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, Modifier.size(20.dp))
                    }
                }
                if (state.searching) Text(
                    if (suggested.isEmpty()) (if (greek) "Δεν βρέθηκε αντιστοιχία. Επιλέξτε κατηγορία." else "No match. Choose a category.")
                    else if (greek) "Πρώτα οι σχετικές κατηγορίες. Επιβεβαιώστε μία." else "Related categories first. Choose one to confirm.",
                    color = colors.primary, style = fonts.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            items(ordered.chunked(count), key = { row -> row.first().key }) { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).animateItem(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { sector ->
                        TopicTile(sector, greek, sector in suggested, Modifier.weight(1f).fillMaxHeight()) {
                            focus.clearFocus()
                            state.choose(sector)
                        }
                    }
                    repeat(count - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            item {
                Text(if (greek) "Δοκιμαστικός κατάλογος · Εκκρεμεί νομικός έλεγχος"
                    else "Preview catalog · Legal review pending", Modifier.padding(vertical = 8.dp),
                    style = fonts.labelSmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Composer(state: Intake, greek: Boolean, submit: () -> Unit) {
    val hint = if (greek) "π.χ. Το δέμα μου έφτασε κατεστραμμένο…" else "e.g. My parcel arrived damaged…"
    val canSearch = state.query.isNotBlank()
    Surface(Modifier.fillMaxWidth().padding(top = 5.dp), color = colors.surface,
        shape = MaterialTheme.shapes.extraLarge, border = BorderStroke(1.dp, colors.outlineVariant), shadowElevation = 1.dp) {
        Column(Modifier.padding(17.dp)) {
            BasicTextField(
                state = state.description, inputTransformation = InputTransformation.maxLengthReject(4000),
                textStyle = fonts.bodyLarge.copy(color = colors.onSurface), lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 3, maxHeightInLines = 5),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = if (greek) "Περιγραφή" else "Description" },
                cursorBrush = SolidColor(colors.primary), decorator = { input ->
                    Box(Modifier.fillMaxWidth().padding(3.dp)) {
                        if (state.query.isEmpty()) Text(hint, color = colors.onSurfaceVariant, style = fonts.bodyLarge)
                        input()
                    }
                }
            )
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Lock, null, Modifier.size(17.dp), colors.primary)
                Spacer(Modifier.width(6.dp))
                Text(if (greek) "Χωρίς προσωπικά στοιχεία" else "Leave out personal details",
                    Modifier.weight(1f), color = colors.onSurfaceVariant, style = fonts.labelSmall)
                FilledIconButton(submit, enabled = canSearch, modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = colors.primary,
                        disabledContainerColor = colors.secondaryContainer, disabledContentColor = colors.secondary)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward,
                        if (greek) "Εύρεση κατηγορίας" else "Find a category")
                }
            }
        }
    }
}

@Composable
private fun TopicTile(sector: Sector, greek: Boolean, suggested: Boolean, modifier: Modifier, click: () -> Unit) {
    val palette = when (sectors.indexOf(sector) % 6) {
        1, 5 -> colors.tertiary to colors.tertiaryContainer
        2, 4 -> colors.secondary to colors.secondaryContainer
        else -> colors.primary to colors.primaryContainer
    }
    Surface(onClick = click, modifier = modifier, shape = MaterialTheme.shapes.large,
        border = if (suggested) BorderStroke(1.5.dp, colors.primary) else null) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Token(sector.icon, palette.first, palette.second)
                Icon(Icons.Outlined.NorthEast, null, Modifier.size(18.dp), tint = colors.outline)
            }
            Text(sector.label(greek), style = fonts.titleMedium)
        }
    }
}

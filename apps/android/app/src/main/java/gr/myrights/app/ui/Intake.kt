package gr.myrights.app.ui

import androidx.annotation.StringRes
import gr.myrights.app.R
import androidx.compose.ui.res.stringResource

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
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import gr.myrights.domain.*
import gr.myrights.retrieval.EmergencyDetector
import gr.myrights.retrieval.GreekTextNormalizer
import gr.myrights.retrieval.LocalBm25Retriever
import gr.myrights.rules.*

internal data class Sector(
    val key: String,
    val el: String,
    val en: String,
    val icon: ImageVector,
    @StringRes val titleId: Int
) {
    fun label(greek: Boolean) = if (greek) el else en
}

internal val sectors = listOf(
    Sector("consumer", "Αγορές και εγγυήσεις", "Shopping", Icons.Outlined.ShoppingBag, R.string.topic_consumer),
    Sector("courier", "Αποστολές δεμάτων", "Parcels", Icons.Outlined.LocalShipping, R.string.topic_courier),
    Sector("telecom", "Τηλεφωνία και διαδίκτυο", "Phone and internet", Icons.Outlined.CellTower, R.string.topic_telecom),
    Sector("energy", "Ρεύμα και φυσικό αέριο", "Gas and electricity", Icons.Outlined.Bolt, R.string.topic_energy),
    Sector("banking", "Τράπεζες και δάνεια", "Banking", Icons.Outlined.AccountBalance, R.string.topic_banking),
    Sector("labour", "Εργασία", "Work", Icons.Outlined.WorkOutline, R.string.topic_labour),
    Sector("water", "Ύδρευση", "Water", Icons.Outlined.WaterDrop, R.string.topic_water),
    Sector("privacy", "Προσωπικά δεδομένα", "Personal data", Icons.Outlined.Lock, R.string.topic_privacy),
    Sector("digital_services", "Διαδικτυακές πλατφόρμες", "Online platforms", Icons.Outlined.Language, R.string.topic_digital_services),
    Sector("insurance", "Ιδιωτική ασφάλιση", "Private insurance", Icons.Outlined.HealthAndSafety, R.string.topic_insurance),
    Sector("flight", "Πτήσεις", "Flights", Icons.Outlined.Flight, R.string.topic_flight),
    Sector("public_admin", "Δημόσιες υπηρεσίες", "Public services", Icons.Outlined.Apartment, R.string.topic_public_admin),
    Sector("tax", "Φορολογικές διαφορές", "Tax", Icons.AutoMirrored.Outlined.ReceiptLong, R.string.topic_tax),
    Sector("social_security", "e-ΕΦΚΑ", "e-EFKA", Icons.Outlined.Badge, R.string.topic_social_security),
    Sector("food_health", "Ασφάλεια τροφίμων", "Food safety", Icons.Outlined.Restaurant, R.string.topic_food_health),
    Sector("property_environment", "Δόμηση και περιβάλλον", "Building permits", Icons.Outlined.HomeWork, R.string.topic_property_environment),
    Sector("fraud_criminal", "Ηλεκτρονικό έγκλημα", "Online fraud", Icons.Outlined.GppBad, R.string.topic_fraud_criminal),
    Sector("ferry", "Πλοία", "Ferries", Icons.Outlined.DirectionsBoat, R.string.topic_ferry),
    Sector("rail", "Τρένα", "Trains", Icons.Outlined.Train, R.string.topic_rail),
    Sector("bus", "Λεωφορεία", "Bus and coach", Icons.Outlined.DirectionsBus, R.string.topic_bus),
    Sector("tour", "Οργανωμένα ταξίδια", "Package holidays", Icons.Outlined.Luggage, R.string.topic_tour),
    Sector("lease", "Μίσθωση ακινήτου", "Renting", Icons.Outlined.Key, R.string.topic_lease),
    Sector("health", "Δικαιώματα ασθενών", "Hospitals", Icons.Outlined.LocalHospital, R.string.topic_health),
    Sector("terms", "Όροι συμβάσεων", "Contract terms", Icons.AutoMirrored.Outlined.Article, R.string.topic_terms),
    Sector("geo", "Αγορές εντός ΕΕ", "EU shopping", Icons.Outlined.Public, R.string.topic_geo),
    Sector("debt", "Κλήσεις για οφειλές", "Debt collection calls", Icons.AutoMirrored.Outlined.PhoneCallback, R.string.topic_debt),
    Sector("bank_supervision", "Τραπεζική εποπτεία", "Bank oversight", Icons.Outlined.AssuredWorkload, R.string.topic_bank_supervision)
)

internal enum class Stage { Start, Details, Results }

@Stable
private data class GuidePreference(val id: String, val version: String, val facts: Map<String, String>)

internal class Intake {
    // Presentation only. Re-evaluate the rules on each change. Never inject an answer or promote a past step.
    private var preferred by mutableStateOf<GuidePreference?>(null)
    fun prefer(id: String, result: RoutingResult): Boolean {
        if (result.emergencyTriggered || id in result.earlierContactIds ||
            result.eligible.none { it.procedure.id == id }) return false
        preferred = GuidePreference(id, result.catalogVersion, facts())
        return true
    }

    fun ordered(result: RoutingResult): List<RouteMatch> {
        val pick = preferred?.takeIf {
            it.version == result.catalogVersion && !result.emergencyTriggered &&
                it.id !in result.earlierContactIds && it.facts == facts()
        } ?: return result.eligible
        return result.eligible.sortedByDescending { it.procedure.id == pick.id }
    }

    val description = TextFieldState()
    val chat by lazy { ConversationState() }
    // A guide opened from chat has its own answers and no private conversation text.
    var chatGuide by mutableStateOf<Intake?>(null)
        private set

    fun openChatGuide(confirmed: Intake, at: Stage = Stage.Results) {
        val topic = confirmed.sector ?: return
        chatGuide = Intake().apply {
            choose(topic, !confirmed.hasQuestions())
            choices.putAll(confirmed.choices)
            details.forEach { (key, field) ->
                field.setTextAndPlaceCursorAtEnd(confirmed.detail(key).text.toString())
            }
            preferred = confirmed.preferred
            stage = at
        }
    }

    fun closeChatGuide() { chatGuide = null }
    val query get() = description.text.toString()
    var stage by mutableStateOf(Stage.Start)
    var sector by mutableStateOf<Sector?>(null)
    var expanded by mutableStateOf(false)
    var submitted by mutableStateOf<String?>(null)
    val searching get() = submitted == query
    private val choices = mutableStateMapOf<String, String>()
    // Keep editors in the session, never in the saved-state bundle. Read directly
    // from each editor so a fast Continue tap always includes the last keystroke.
    private val details = mapOf("event_date" to TextFieldState(), "region" to TextFieldState())
    fun detail(key: String) = details.getValue(key)
    val answers: Map<String, String> by derivedStateOf {
        buildMap {
            putAll(choices)
            details.forEach { (key, field) ->
                if (field.text.isNotEmpty()) put(key, field.text.toString())
            }
        }
    }

    private var answeredFor: String? = null

    private var skipDetails = false
    fun choose(item: Sector, direct: Boolean = false) {
        if (item != sector || answeredFor != query) {
            preferred = null
            choices.clear()
            details.values.forEach { it.clearText() }
        }
        answeredFor = query
        sector = item
        skipDetails = direct
        stage = if (direct) Stage.Results else Stage.Details
    }

    fun hasQuestions() = !skipDetails

    fun back() {
        stage = if (stage == Stage.Results && !skipDetails) Stage.Details else Stage.Start
    }

    fun isRelevant(key: String): Boolean {
        if (key == "counterparty_type") return true
        when (sector?.key) {
            "consumer" -> {
                if (choices["counterparty_type"] != "private_business") return false
                if (key == "personal_purchase") return true
                if (choices["personal_purchase"] != "true") return false
                val contacted = choices["prior_company_contact"] == "true"
                val mediation = contacted && choices["unresolved"] == "true"
                val seller = choices["seller_location"]
                return when (key) {
                    "event_date" -> choices["contract_channel"] in setOf("online", "distance", "off_premises") ||
                        choices["issue_type"] in setOf("defect", "non_conformity", "warranty")
                    "unresolved" -> contacted
                    "seller_location" -> mediation
                    "lawful_receipt", "court_filed", "consumer_year_passed" -> mediation && seller == "gr"
                    "resident_gr", "purchase_proof", "pending_in_court" ->
                        mediation && seller in setOf("other_eu", "norway", "iceland", "uk")
                    else -> true
                }
            }
            "privacy" -> return when (key) {
                "privacy_system" -> choices["privacy_issue"] == "systems"
                "prior_company_contact" -> choices["privacy_issue"] == "rights"
                "privacy_reply" -> choices["privacy_issue"] == "rights" &&
                    choices["prior_company_contact"] == "true"
                else -> true
            }
            "labour" -> return when (key) {
                "labour_goal" -> choices["wants_anonymous"] == "false"
                "labour_dismissal" -> choices["wants_anonymous"] == "true" ||
                    choices["wants_anonymous"] == "false" && choices["labour_goal"] in setOf("dispute", "inspection")
                else -> true
            }
            "digital_services" -> return key != "digital_in_greece" || choices["digital_issue"] == "complaint"
            "energy" -> return key != "energy_on_portal" || choices["prior_company_contact"] == "true"
            "telecom", "courier" -> {
                val contacted = choices["prior_company_contact"] == "true"
                val pending = contacted && choices["eett_unresolved"] == "true"
                val postal = sector?.key == "courier" && pending
                return when (key) {
                    "event_date" -> !contacted
                    "eett_unresolved" -> contacted
                    "telecom_reference" -> sector?.key == "telecom" && pending
                    "postal_in_time" -> postal
                    "postal_committee" -> postal && choices["postal_in_time"] == "true"
                    else -> true
                }
            }
            "banking" -> {
                val statement = choices["bank_request"] == "statement"
                val complaint = choices["bank_request"] == "complaint"
                val contacted = complaint && choices["prior_company_contact"] == "true"
                val unresolved = contacted && choices["finance_unresolved"] == "true"
                return when (key) {
                    "borrower_role" -> statement
                    "statement_provided" -> statement && choices["borrower_role"] == "true"
                    "prior_company_contact" -> complaint
                    "finance_unresolved" -> contacted
                    "financial_proceedings" -> unresolved
                    "bank_applicant", "bank_in_time", "participating_provider", "bank_dispute" ->
                        unresolved && choices["financial_proceedings"] == "false"
                    else -> true
                }
            }
            "insurance" -> {
                val covered = choices["insurance_role"] == "true"
                val contacted = covered && choices["prior_company_contact"] == "true"
                val unresolved = contacted && choices["finance_unresolved"] == "true"
                return when (key) {
                    "prior_company_contact" -> covered
                    "finance_unresolved" -> contacted
                    "insurance_goal" -> unresolved
                    "insurance_reply" -> unresolved && choices["insurance_goal"] == "review"
                    "insurance_private", "insurer_in_gr", "insurance_receipt", "insurance_in_time", "court_filed" ->
                        unresolved && choices["insurance_goal"] == "mediation"
                    else -> true
                }
            }
            "flight" -> {
                val route = choices["flight_route"] in setOf("gr", "eu", "to_gr", "to_eu", "connection")
                val issue = choices["flight_issue"].takeIf { route }
                val claim = issue in setOf("delay", "cancel", "refused", "downgrade")
                return when (key) {
                    "flight_issue" -> route
                    "arrival_delay" -> issue == "delay"
                    "cancel_notice" -> issue == "cancel"
                    "replacement_week" -> issue == "cancel" && choices["cancel_notice"] == "week"
                    "replacement_late" -> issue == "cancel" && choices["cancel_notice"] == "late"
                    "boarding_reason" -> issue == "refused"
                    "lower_class" -> issue == "downgrade"
                    "prior_company_contact" -> claim
                    "event_date" -> claim && choices["prior_company_contact"] != "true"
                    "flight_reply" -> claim && choices["prior_company_contact"] == "true" &&
                        choices["flight_route"] in setOf("gr", "to_gr")
                    else -> true
                }
            }
            "ferry" -> {
                val scheduled = choices["ferry_service"] == "line"
                val route = choices["ferry_route"].takeIf { scheduled }
                val issue = choices["ferry_issue"].takeIf { route == "gr" || route == "cross" }
                return when (key) {
                    "ferry_service" -> true
                    "ferry_route" -> scheduled
                    "ferry_issue" -> route == "gr" || route == "cross"
                    "ferry_choice" -> issue == "cancel"
                    "ferry_wait" -> issue == "departure"
                    "sailing_length", "ferry_late_reason" -> issue == "arrival"
                    "ferry_late_short", "ferry_late_medium", "ferry_late_long", "ferry_late_extended" ->
                        issue == "arrival" && choices["sailing_length"] == key.removePrefix("ferry_late_")
                    "ferry_change" -> issue == "change" && route == "gr"
                    "ferry_return" -> issue == "change" && route == "gr" && choices["ferry_change"] == "return"
                    "ferry_boarding" -> issue == "boarding"
                    "ferry_complaint" -> issue == "complaint"
                    else -> true
                }
            }
            "rail" -> {
                val issue = choices["rail_issue"]
                val disrupted = issue == "cancel" || issue == "delay"
                return when (key) {
                    "rail_progress" -> disrupted
                    "rail_wait" -> disrupted && choices["rail_progress"] == "waiting"
                    "rail_late", "rail_cause" -> disrupted && choices["rail_progress"] == "travel"
                    "rail_still" -> disrupted && choices["rail_progress"] == "travel" &&
                        choices["rail_late"] == "two" && choices["rail_cause"] == "technical"
                    "rail_contract" -> issue == "connection"
                    "rail_change" -> issue == "change"
                    "rail_return" -> issue == "change" && choices["rail_change"] == "ordinary"
                    "rail_pass" -> issue == "pass"
                    "rail_list" -> issue == "pass" && choices["rail_pass"] == "regular"
                    "rail_access" -> issue == "access"
                    "rail_urban" -> issue == "urban"
                    "rail_reply" -> issue == "station" || issue == "complaint"
                    else -> true
                }
            }
            "bus" -> {
                val issue = choices["bus_issue"]
                val departure = issue == "cancel" || issue == "delay" || issue == "early"
                val disruption = departure || issue == "full" || issue == "breakdown"
                val longRoute = choices["bus_line"] == "long"
                val coveredTicket = longRoute && choices["bus_ticket"] == "fixed"
                val atTerminal = departure && coveredTicket && choices["bus_point"] == "terminal"
                return when (key) {
                    "bus_line" -> disruption || issue == "access"
                    "bus_ticket" -> disruption && longRoute
                    "bus_point" -> departure && coveredTicket
                    "bus_wait" -> issue == "delay" && coveredTicket
                    "bus_length" -> atTerminal
                    "bus_offer" -> (issue == "full" && coveredTicket) ||
                        (atTerminal && (issue != "delay" || choices["bus_wait"] == "over"))
                    "bus_reserved" -> issue == "change"
                    "bus_change" -> issue == "change" && choices["bus_reserved"] == "seat"
                    "bus_help" -> issue == "access"
                    "bus_bag" -> issue == "bags"
                    "bus_service", "bus_stage" -> issue == "report"
                    else -> true
                }
            }
            "tour" -> {
                val issue = choices["tour_issue"]
                val checkingScope = issue == "scope" && choices["tour_use"] == "regular"
                val priceRise = issue == "change" && choices["tour_kind"] == "price"
                val timely = priceRise && choices["tour_notice"] == "ahead"
                return when (key) {
                    "tour_use" -> issue == "scope"
                    "tour_mix" -> checkingScope
                    "tour_link" -> checkingScope && choices["tour_mix"] == "sites"
                    "tour_info" -> issue == "info"
                    "tour_kind" -> issue == "change"
                    "tour_notice" -> priceRise
                    "tour_clause" -> timely
                    "tour_percent" -> timely && choices["tour_clause"] == "yes"
                    "tour_solution" -> issue == "service"
                    "tour_cancel" -> issue == "cancel"
                    "tour_risk" -> issue == "cancel" && choices["tour_cancel"] == "risk"
                    "tour_door" -> issue == "cancel" && choices["tour_cancel"] == "door"
                    "tour_reason", "tour_voucher" -> issue == "organiser"
                    "tour_span" -> issue == "organiser" && choices["tour_reason"] == "few"
                    "tour_short_notice", "tour_week_notice", "tour_long_notice" ->
                        issue == "organiser" && choices["tour_reason"] == "few" &&
                            key == "tour_" + choices["tour_span"] + "_notice"
                    "tour_transfer" -> issue == "transfer"
                    "tour_insurance" -> issue == "insolvency"
                    "tour_help" -> issue == "help"
                    "tour_booking" -> issue == "booking"
                    "tour_action" -> issue == "claim"
                    "tour_clock" -> (issue == "claim" && choices["tour_action"] == "claim") ||
                        (issue == "service" && choices["tour_solution"] == "back")
                    else -> true
                }
            }
            "public_admin" -> Unit
            else -> return true
        }
        if (choices["counterparty_type"] != "public_authority") return false
        val scope = choices["public_scope"]
        val domestic = scope == "gr" || scope == "gr_eu"
        val issue = choices["public_issue"]
        val petition = domestic && (issue == "ordinary" || issue == "equality")
        val contact = petition && choices["public_proceedings"] != "judgment"
        val unresolved = contact && choices["public_contact"] == "unresolved"
        return when (key) {
            "public_issue" -> domestic
            "public_proceedings" -> petition || scope == "eu_right" || scope == "gr_eu"
            "public_contact" -> contact
            "omb_age", "omb_appeal" -> unresolved
            "desired_outcome" -> unresolved && issue == "ordinary"
            "mobbing_stage" -> domestic && issue == "harassment"
            else -> true
        }
    }

    fun answer(key: String, value: String?) {
        if (answers[key] != value) preferred = null
        val field = details[key]
        if (field != null) field.setTextAndPlaceCursorAtEnd(value.orEmpty())
        else if (value == null) choices.remove(key) else choices[key] = value
        choices.keys.filterNot(::isRelevant).forEach(choices::remove)
        details.forEach { (name, editor) ->
            if (editor.text.isNotEmpty() && !isRelevant(name)) editor.clearText()
        }
    }

    fun facts(): Map<String, String> = buildMap {
        sector?.let { put("sector", it.key) }
        for ((key, value) in answers) {
            if (key == "event_date") canonicalDate(value)?.let { put(key, it) }
            else if (value.isNotBlank()) put(key, value.trim())
        }
    }
}

// Keep the names people see on screen searchable even after a legal editor
// rewrites the underlying text. No search match supplies a confirmed answer.
private val topicLabels = sectors.flatMap { sector ->
    listOf(sector.el, sector.en).map { GreekTextNormalizer.normalize(it) to sector }
}.toMap()

// These are search hints only. Picking a topic and confirming facts remain explicit.
private val topicHints = mapOf(
    "courier" to "paket pako derges postier korrier colet curier пратк куриер пакет курир posiljk kurir пошил пошиљ kargo kurye",
    "banking" to "bank банк",
    "labour" to "rrog pagat paga salari angajator concediat заплат уволн плата послодавац отпуштен plata maas maaş ucret",
    "consumer" to "dyqan garanci magazin garanti дефект гаранц гаранциј неисправ prodavac bozuk kusurlu",
    "flight" to "fluturim zbor avion полет самолет летов авион ucus ucak",
    "energy" to "energj elektr curent ток струј struja enerji",
    "telecom" to "internet telefon мобил интернет телефон",
    "water" to "ujesjell водопровод водоснаб водовод",
    "lease" to "qira chirie наем закуп кириј kiram kiraci",
    "insurance" to "sigurim asigurar застрах осигура sigorta",
    "health" to "spital болниц hastane",
    "ferry" to "traget feribot ферибот трајект vapur",
    "rail" to "tren treni trenul влак железниц возов",
    "bus" to "autobus autobuz автобус otobus",
    "tax" to "tatim impozit данък порез vergi",
    "privacy" to "privatesi confidential поверител приватност gizlilik рекламни reklamuese spam eurodac ekana schengen",
    "digital_services" to "platform platformat платформа платформу платформе platforma",
    "fraud_criminal" to "mashtrim frauda измам превар dolandir"
).mapValues { GreekTextNormalizer.normalize(it.value).split(' ') }

internal fun suggestions(
    query: String, retriever: LocalBm25Retriever, catalog: CatalogPackage, engine: RightsGraphEngine,
    labels: Map<Sector, String> = emptyMap(), language: String = "el"
): List<Sector> {
    val matches = linkedSetOf<Sector>()
    val scores = retriever.search(query)
    val normalized = GreekTextNormalizer.normalize(query)
    val localized = labels.entries.firstOrNull { GreekTextNormalizer.normalize(it.value) == normalized }?.key
    (localized ?: topicLabels[normalized])?.let { exact ->
        if (catalog.procedures.any { p -> p.predicates.any {
                it.factKey == "sector" && engine.evaluatePredicate(it, mapOf("sector" to exact.key)) == TriState.TRUE
            } }) matches.add(exact)
    }
    val words = normalized.replace('ı', 'i').split(' ')
    if (language in Translations.languages) for ((topic, roots) in topicHints) {
        if (words.any { w -> w != "paketo" && roots.any { w.startsWith(it) } }) {
            sectors.firstOrNull { it.key == topic }?.let(matches::add)
        }
    }
    scores.entries.sortedByDescending { it.value }.forEach { (id, score) ->
        if (score <= 0.0) return@forEach
        val rule = catalog.procedureById(id)?.predicates?.firstOrNull { it.factKey == "sector" } ?: return@forEach
        sectors.firstOrNull { engine.evaluatePredicate(rule, mapOf("sector" to it.key)) == TriState.TRUE }?.let(matches::add)
    }
    return matches.take(4)
}

@Composable
internal fun IntakeTab(
    home: Intake, active: Boolean, catalog: CatalogPackage, engine: RightsGraphEngine,
    retriever: LocalBm25Retriever, isGreek: Boolean, onEmergency: () -> Unit, onDirectory: () -> Unit,
    onCreateCase: (RouteMatch, String, Map<String, String>) -> Unit
) {
    val focus = LocalFocusManager.current
    val state = home.chatGuide ?: home
    val chat = home.chat
    if (chat.visible && active) {
        if (chat.version != catalog.catalogVersion) {
            chat.clear()
            chat.version = catalog.catalogVersion
        }
        ConversationPage(chat, catalog, engine, retriever, isGreek, onEmergency, home::openChatGuide, onDirectory)
    }
    val urgent = remember(state.query) { EmergencyDetector.isEmergency(state.query) }
    val back = {
        focus.clearFocus()
        state.back()
        if (state.stage == Stage.Start) home.closeChatGuide()
    }
    BackHandler(enabled = active && state.stage != Stage.Start, onBack = back)
    val reduced = LocalOptions.current.reduceMotion
    val distance = with(LocalDensity.current) { 24.dp.roundToPx() }
    AnimatedContent(state.stage, transitionSpec = {
        val sign = if (targetState > initialState) 1 else -1
        if (reduced) EnterTransition.None togetherWith ExitTransition.None else
        (slideInHorizontally(tween(185, easing = LinearOutSlowInEasing)) { sign * minOf(it / 9, distance) } + fadeIn(tween(145, 20)))
            .togetherWith(fadeOut(tween(90))).using(null)
    }, label = "case steps") { step ->
        when (step) {
            Stage.Start -> Start(state, isGreek, urgent, onEmergency, catalog, engine, retriever)
            Stage.Details -> Details(state, isGreek, catalog, engine, back) {
                focus.clearFocus()
                state.stage = Stage.Results
            }
            Stage.Results -> Results(state, isGreek, catalog, engine, retriever, back, onEmergency, onDirectory, onCreateCase)
        }
    }
}

@Composable
private fun Start(
    state: Intake, greek: Boolean, urgent: Boolean, emergency: () -> Unit,
    catalog: CatalogPackage, engine: RightsGraphEngine, retriever: LocalBm25Retriever
) {
    val focus = LocalFocusManager.current
    val options = LocalOptions.current
    val labels = sectors.associateWith { it.localized() }
    val lang = LocalLanguage.current
    val suggested = remember(state.searching, state.submitted, catalog, lang) {
        when {
            !state.searching -> emptyList()
            else -> suggestions(state.query, retriever, catalog, engine, labels, lang)
        }
    }
    val ordered = remember(suggested, state.expanded, options) {
        options.topics(suggested, state.expanded)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth / LocalDensity.current.fontScale
        val compact = maxWidth < 600.dp || maxHeight < 610.dp
        val measure = rememberTextMeasurer()
        val type = fonts.titleMedium
        val density = LocalDensity.current
        val gutter = pageGutter
        // Choose a grid that fits the longest unbroken word in the current locale.
        // Match the exact inset, inter-column gap and padding used by the tiles below.
        val wordWidth = remember(labels, type, density, measure) {
            labels.values.flatMap { it.split(' ') }.distinct().maxOf { word ->
                measure.measure(word, type, softWrap = false).size.width
            }
        }
        val tileWidth = with(density) { wordWidth.toDp() } + 24.dp
        val available = maxWidth - gutter * 2
        val count = when {
            options.list || !options.icons -> 1
            width >= 542.dp && available >= tileWidth * 3 + 24.dp -> 3
            width >= 327.dp && available >= tileWidth * 2 + 12.dp -> 2
            else -> 1
        }
        LazyColumn(Modifier.fillMaxSize().testTag("home-list"), contentPadding = if (compact) PaddingValues(horizontal = gutter, vertical = 6.dp) else pageInsets, verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp)) {
            item {
                if (compact && options.showChat) Row(Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.home_title), Modifier.weight(1f).semantics { heading() }, style = if (width < 340.dp) fonts.titleLarge else fonts.headlineLarge)
                    FilledTonalButton({ focus.clearFocus(); state.chat.visible = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer),
                        contentPadding = PaddingValues(horizontal = 12.dp)) {
                        Icon(Icons.Outlined.ChatBubbleOutline, if (width < 300.dp) stringResource(R.string.ask) else null)
                        if (width >= 300.dp) {
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.ask))
                        }
                    }
                } else Heading(stringResource(R.string.home_title))
            }
            item {
                if (urgent) {
                    Box(Modifier.clickable(role = Role.Button, onClick = emergency).semantics { liveRegion = LiveRegionMode.Assertive }) {
                        Notice(if (greek) "Αν κινδυνεύετε, καλέστε αμέσως το 112. Δείτε και τους άλλους αριθμούς βοήθειας."
                            else tr("If you’re in immediate danger, call 112. See other numbers for help."), true)
                    }
                }
                if (options.showSearch || state.query.isNotEmpty()) Composer(state, greek, compact) {
                    focus.clearFocus()
                    state.submitted = state.query
                }
            }
            if (options.showChat && !compact) item {
                FilledTonalButton({ focus.clearFocus(); state.chat.visible = true },
                    Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
                    Icon(Icons.Outlined.ChatBubbleOutline, null, Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.ask), Modifier.weight(1f), style = fonts.titleMedium)
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(20.dp))
                }
            }
            item {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.topics),
                        style = fonts.titleLarge, modifier = Modifier.semantics { heading() })
                    TextButton({ state.expanded = !state.expanded }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Text(stringResource(if (state.expanded) R.string.my_topics else R.string.all_topics), style = fonts.labelMedium)
                        DisclosureArrow(state.expanded, Modifier.size(20.dp))
                    }
                }
                if (state.searching) Text(
                    if (suggested.isEmpty()) (if (greek) "Δεν βρέθηκε σχετική κατηγορία. Δοκιμάστε άλλη περιγραφή ή επιλέξτε κατηγορία από τη λίστα." else tr("Try different words or choose a topic below."))
                    else if (greek) "Σχετικές κατηγορίες" else tr("Is one of these what you had in mind?"),
                    color = colors.primary, style = fonts.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            items(ordered.chunked(count), key = { row -> row.first().key }) { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).then(if (options.reduceMotion) Modifier else Modifier.animateItem()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { sector ->
                        TopicTile(sector, count == 1, sector in suggested, Modifier.weight(1f).fillMaxHeight()) {
                            focus.clearFocus()
                            state.choose(sector, relevantQuestions(sector.key, catalog, engine).isEmpty())
                        }
                    }
                    repeat(count - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Composer(state: Intake, greek: Boolean, compact: Boolean, submit: () -> Unit) {
    val hint = stringResource(if (LocalOptions.current.examples) R.string.home_hint else R.string.search_action)
    val canSearch = state.query.isNotBlank()
    var focused by remember { mutableStateOf(false) }
    val stroke by animateColorAsState(if (focused) colors.primary else colors.outlineVariant,
        animationSpec = if (LocalOptions.current.reduceMotion) snap() else tween(130), label = "Description focus")
    Surface(Modifier.fillMaxWidth(), color = colors.surface,
        shape = MaterialTheme.shapes.large, border = BorderStroke(if (focused) 1.5.dp else 1.dp, stroke)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 12.dp)) {
            BasicTextField(
                // Focus may move here during startup or keyboard navigation. Only a
                // deliberate tap should replace the navigation bar with the IME.
                keyboardOptions = KeyboardOptions(showKeyboardOnFocus = false),
                state = state.description, inputTransformation = InputTransformation.maxLengthReject(4000),
                textStyle = fonts.bodyLarge.copy(color = colors.onSurface), lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = if (compact) 1 else 2, maxHeightInLines = 5),
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = if (greek) "Περιγραφή" else tr("Description") },
                cursorBrush = SolidColor(colors.primary), decorator = { input ->
                    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        if (state.query.isEmpty()) Text(hint, color = colors.onSurfaceVariant, style = fonts.bodyLarge)
                        input()
                    }
                }
            )
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Lock, null, Modifier.size(17.dp), colors.primary)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.privacy_prompt),
                    Modifier.weight(1f), color = colors.onSurfaceVariant, style = fonts.labelSmall)
                VoicePrompt(state.query, 4000) {
                    state.description.setTextAndPlaceCursorAtEnd(it)
                    state.submitted = null
                }
                FilledIconButton(submit, enabled = canSearch, modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = colors.primary,
                        disabledContainerColor = colors.secondaryContainer, disabledContentColor = colors.secondary)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward,
                        stringResource(R.string.search_action))
                }
            }
        }
    }
}

@Composable
private fun TopicTile(sector: Sector, single: Boolean, suggested: Boolean, modifier: Modifier, click: () -> Unit) {
    val palette = when (sectors.indexOf(sector) % 6) {
        1, 5 -> colors.tertiary to colors.tertiaryContainer
        2, 4 -> colors.secondary to colors.secondaryContainer
        else -> colors.primary to colors.primaryContainer
    }
    Surface(onClick = click, modifier = modifier, shape = MaterialTheme.shapes.large,
        border = if (suggested) BorderStroke(1.5.dp, colors.primary) else null) {
        val options = LocalOptions.current
        if (single) Row(Modifier.heightIn(min = 54.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (options.icons && !needsTextSpace) Token(sector.icon, palette.first, palette.second)
            Text(sector.localized(), Modifier.weight(1f), style = fonts.titleMedium)
            Icon(Icons.Outlined.ChevronRight, null, tint = colors.outline)
        } else Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Token(sector.icon, palette.first, palette.second)
                Icon(Icons.Outlined.ChevronRight, null, Modifier.align(Alignment.CenterVertically).size(20.dp), tint = colors.outline)
            }
            Text(sector.localized(), minLines = 2, style = fonts.titleMedium.copy(lineBreak = LineBreak.Heading))
        }
    }
}

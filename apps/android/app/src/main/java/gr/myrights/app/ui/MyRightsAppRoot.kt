package gr.myrights.app.ui

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.ui.res.stringResource
import gr.myrights.app.R
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import gr.myrights.app.BuildConfig
import gr.myrights.app.MainActivity
import gr.myrights.app.MyRightsApplication
import gr.myrights.app.billing.PlayBillingManager
import gr.myrights.app.ui.theme.AegeanNavy
import gr.myrights.app.ui.theme.EmergencyRed
import gr.myrights.app.ui.theme.ProGold
import gr.myrights.domain.*
import gr.myrights.retrieval.EmergencyDetector
import gr.myrights.retrieval.LocalBm25Retriever
import gr.myrights.rules.CatalogFreshnessGuard
import gr.myrights.rules.RightsGraphEngine
import gr.myrights.rules.RouteMatch
import java.time.Instant
import java.util.UUID

private data class SectorChip(val key: String, val el: String, val en: String)

private val SECTORS = listOf(
    SectorChip("consumer", "Καταναλωτές", "Consumer"),
    SectorChip("telecom", "Τηλεπικοινωνίες", "Telecoms"),
    SectorChip("courier", "Courier / Δέματα", "Courier / Parcels"),
    SectorChip("energy", "Ενέργεια", "Energy"),
    SectorChip("water", "Νερό", "Water"),
    SectorChip("privacy", "GDPR / Δεδομένα", "Privacy / GDPR"),
    SectorChip("banking", "Τράπεζες", "Banking"),
    SectorChip("insurance", "Ασφάλιση", "Insurance"),
    SectorChip("flight", "Πτήσεις (EU261)", "Flights (EU261)"),
    SectorChip("labour", "Εργασία", "Labour"),
    SectorChip("public_admin", "Δημόσιο", "Public Admin"),
    SectorChip("tax", "ΑΑΔΕ / Φόροι", "Tax / AADE"),
    SectorChip("social_security", "e-ΕΦΚΑ", "e-EFKA"),
    SectorChip("food_health", "Τρόφιμα / ΕΦΕΤ", "Food / EFET"),
    SectorChip("property_environment", "Ακίνητα / ΥΔΟΜ", "Property / Env"),
    SectorChip("fraud_criminal", "Απάτη", "Fraud / Cyber")
)

private val EMERGENCY_LINES = listOf(
    Triple("112", "Ευρωπαϊκός Αριθμός Έκτακτης Ανάγκης", "European Emergency Number"),
    Triple("100", "Ελληνική Αστυνομία", "Hellenic Police"),
    Triple("166", "ΕΚΑΒ — Ασθενοφόρο", "EKAV — Ambulance"),
    Triple("199", "Πυροσβεστική", "Fire Service"),
    Triple("108", "Λιμενικό Σώμα", "Coast Guard"),
    Triple("15900", "Γραμμή SOS Κατά της Βίας", "SOS Domestic Violence Line"),
    Triple("1056", "Χαμόγελο του Παιδιού", "Smile of the Child")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyRightsAppRoot(
    app: MyRightsApplication,
    activity: MainActivity,
    onFlagSecureChanged: (Boolean) -> Unit,
    onLanguageChanged: (String) -> Unit
) {
    val context = LocalContext.current
    val currentLocale = AppCompatDelegate.getApplicationLocales().get(0)?.language ?: "el"
    val isGreek = currentLocale != "en"

    var catalog by remember { mutableStateOf(app.catalogRepository.loadActiveCatalog()) }
    var attempt by remember { mutableIntStateOf(0) }
    val loaded = remember(attempt) { runCatching { app.vaultStore.loadCases() } }
    if (loaded.isFailure) {
        Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(if (isGreek) "Ο φάκελος δεν διαβάζεται. Τα δεδομένα δεν αντικαταστάθηκαν." else "Cannot read the vault. Stored data has been preserved.")
            Text(if (isGreek) "Σε άμεσο κίνδυνο καλέστε 112." else "In immediate danger call 112.")
            Button(onClick = { attempt++ }) { Text(if (isGreek) "Νέα προσπάθεια" else "Retry") }
        }
        return
    }
    var cases by remember { mutableStateOf(loaded.getOrThrow()) }
    val billingState by app.billingManager.state.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showOnboarding by remember { mutableStateOf(!app.vaultStore.isOnboardingAccepted()) }
    var showEmergencyDialog by remember { mutableStateOf(false) }
    var showProSheet by remember { mutableStateOf(false) }
    var selectedCase by remember { mutableStateOf<CaseRecord?>(null) }

    val engine = remember(catalog) { RightsGraphEngine(catalog) }
    val retriever = remember(catalog) { LocalBm25Retriever(catalog) }

    fun persistCases(updated: List<CaseRecord>): Boolean {
        return try {
            app.vaultStore.saveCases(updated)
            cases = updated
            true
        } catch (_: Exception) {
            Toast.makeText(context, if (isGreek) "Αποτυχία αποθήκευσης" else "Could not save changes", Toast.LENGTH_LONG).show()
            false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AegeanNavy,
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (isGreek) "Δικαιώματα" else "MyRightsGR", fontWeight = FontWeight.Bold)
                        if (billingState.isProUnlocked) {
                            Surface(color = ProGold, shape = MaterialTheme.shapes.extraSmall) {
                                Text(
                                    stringResource(R.string.pro_badge),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AegeanNavy,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showEmergencyDialog = true }) {
                        Icon(Icons.Default.Warning, contentDescription = stringResource(R.string.emergency_cta), tint = Color(0xFFFFB4AB))
                    }
                    TextButton(onClick = { onLanguageChanged(if (isGreek) "en" else "el") }) {
                        Text(if (isGreek) "EN" else "EL", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Search, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_check)) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Folder, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_cases)) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.AccountBalance, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_authorities)) }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_settings)) }
                )
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            // Persistent emergency 112 strip
            Surface(
                color = EmergencyRed,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showEmergencyDialog = true }
            ) {
                Row(
                    modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.emergency_banner),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                    Text("112", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            when (selectedTab) {
                0 -> IntakeTab(
                    catalog = catalog,
                    engine = engine,
                    retriever = retriever,
                    isGreek = isGreek,
                    onEmergency = { showEmergencyDialog = true },
                    onCreateCase = { match, description, factsMap ->
                        val activeCount = cases.count { it.state != CaseState.CLOSED }
                        if (!billingState.isProUnlocked && activeCount >= PlayBillingManager.FREE_MAX_ACTIVE_CASES) {
                            showProSheet = true
                            Toast.makeText(
                                context,
                                context.getString(R.string.free_limit_reached),
                                Toast.LENGTH_LONG
                            ).show()
                            return@IntakeTab
                        }
                        val now = Instant.now().toString()
                        val newCase = CaseRecord(
                            id = UUID.randomUUID().toString(),
                            title = if (isGreek) match.procedure.titleEl else match.procedure.titleEn,
                            description = description.ifBlank { if (isGreek) match.procedure.summaryEl else match.procedure.summaryEn },
                            procedureId = match.procedure.id,
                            authorityId = match.authority.id,
                            catalogVersion = catalog.catalogVersion,
                            state = CaseState.DRAFT,
                            facts = factsMap.mapValues { (k, v) -> UserFact(k, v) },
                            timeline = listOf(
                                TimelineEntry(UUID.randomUUID().toString(), now, if (isGreek) "Δημιουργία φακέλου" else "Case created", match.procedure.id)
                            ),
                            createdAtIso = now,
                            updatedAtIso = now
                        )
                        if (!persistCases(listOf(newCase) + cases)) return@IntakeTab
                        selectedTab = 1
                        selectedCase = newCase
                    }
                )
                1 -> CasesTab(
                    cases = cases,
                    catalog = catalog,
                    isGreek = isGreek,
                    isPro = billingState.isProUnlocked,
                    onSelectCase = { selectedCase = it },
                    onUpgrade = { showProSheet = true }
                )
                2 -> AuthoritiesTab(catalog = catalog, isGreek = isGreek)
                3 -> SettingsTab(
                    app = app,
                    activity = activity,
                    catalog = catalog,
                    isGreek = isGreek,
                    isPro = billingState.isProUnlocked,
                    priceLabel = billingState.formattedPrice,
                    statusMessage = billingState.statusMessage,
                    onFlagSecureChanged = onFlagSecureChanged,
                    onLanguageChanged = onLanguageChanged,
                    onOpenPro = { showProSheet = true },
                    onCatalogUpdated = { catalog = it },
                    onRestore = { cases = it; selectedTab = 1 },
                    onDeleteAllData = {
                        if (runCatching { app.vaultStore.deleteAllLocalData() }.isFailure) {
                            Toast.makeText(context, if (isGreek) "Ατελής διαγραφή" else "Deletion incomplete", Toast.LENGTH_LONG).show()
                            activity.recreate()
                            return@SettingsTab
                        }
                        onFlagSecureChanged(true)
                        selectedTab = 0
                        cases = emptyList()
                        showOnboarding = true
                        Toast.makeText(
                            context,
                            if (isGreek) "Όλα τα τοπικά δεδομένα διαγράφηκαν οριστικά." else "All local data permanently deleted.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
        }
    }

    // Case Detail Dialog
    val openCase = selectedCase
    if (openCase != null) {
        CaseDetailDialog(
            caseRecord = openCase,
            catalog = catalog,
            app = app,
            isGreek = isGreek,
            isPro = billingState.isProUnlocked,
            onDismiss = { selectedCase = null },
            onUpdateCase = { updated ->
                persistCases(cases.map { if (it.id == updated.id) updated else it }).also { saved ->
                    if (saved) selectedCase = updated
                }
            },
            onDeleteCase = { id ->
                if (persistCases(cases.filterNot { it.id == id })) {
                    androidx.work.WorkManager.getInstance(context).cancelUniqueWork("deadline_$id")
                    selectedCase = null
                }
            },
            onOpenProUpgrade = { showProSheet = true }
        )
    }

    // Onboarding & Legal / EU AI Act Art. 50 Disclosure
    if (showOnboarding) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(if (isGreek) "Καλώς ήρθατε στα Δικαιώματα" else "Welcome to MyRightsGR") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isGreek) "Ιδιωτικό εργαλείο ενημέρωσης & οργάνωσης υποθέσεων για την Ελλάδα. Δεν αποτελεί δικηγόρο, νομική συμβουλή ή κρατική υπηρεσία."
                        else "Private informational & case-management tool for Greece. Not a law firm, not legal advice, and not a government service.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        if (isGreek) "• Σε άμεσο κίνδυνο καλέστε 112.\n• 100% τοπική, κρυπτογραφημένη αποθήκευση (Android Keystore).\n• Χωρίς λογαριασμό, χωρίς διαφημίσεις, χωρίς cloud AI.\n• Διαφάνεια AI (ΕΕ 2024/1689, Άρθρο 50): λειτουργεί με προκαθορισμένους κανόνες.\n• Απώλεια συσκευής χωρίς backup = μη ανακτήσιμα τοπικά δεδομένα."
                        else "• In immediate danger, call 112.\n• 100% local encrypted vault (Android Keystore).\n• Zero account, zero ads, zero cloud AI.\n• AI transparency (EU 2024/1689 Art. 50): deterministic rule engine.\n• Losing your device without a backup destroys local data.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        if (isGreek) "Σημείωση έκδοσης alpha: οι κανόνες βρίσκονται σε κατάσταση draft_needs_legal_review."
                        else "Alpha note: catalog rules are currently flagged draft_needs_legal_review.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    app.vaultStore.setOnboardingAccepted(true)
                    showOnboarding = false
                }) { Text(if (isGreek) "Κατανόησα & Συνέχεια" else "Understood & Continue") }
            }
        )
    }

    // Emergency 112 Directory
    if (showEmergencyDialog) {
        AlertDialog(
            onDismissRequest = { showEmergencyDialog = false },
            title = { Text(if (isGreek) "Γραμμές Έκτακτης Ανάγκης" else "Emergency Lines (Greece)", color = EmergencyRed) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EMERGENCY_LINES.forEach { (num, el, en) ->
                        OutlinedButton(
                            onClick = {
                                openDialer(context, num)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(if (isGreek) el else en, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                Text(num, fontWeight = FontWeight.Bold, color = EmergencyRed)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEmergencyDialog = false }) { Text(if (isGreek) "Κλείσιμο" else "Close") }
            }
        )
    }

    // One-Time Play Store Pro Upgrade Dialog
    if (showProSheet) {
        AlertDialog(
            onDismissRequest = { showProSheet = false },
            title = { Text(stringResource(R.string.pro_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (isGreek) "Μία μόνο πληρωμή (${billingState.formattedPrice}), χωρίς συνδρομή, χωρίς διαφημίσεις."
                        else "Single one-time payment (${billingState.formattedPrice}), no subscription, no ads.",
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isGreek)
                            "✓ Απεριόριστοι ενεργοί & αρχειοθετημένοι φάκελοι (Free: 2)\n" +
                            "✓ Κρυπτογραφημένο Evidence Vault & SHA-256 hash\n" +
                            "✓ Εργαλείο απόκρυψης δεδομένων (copy-safe redaction)\n" +
                            "✓ Εξαγωγή επίσημου PDF (με μεταδεδομένα Άρθρου 50 AI Act)\n" +
                            "✓ Τοπικές υπενθυμίσεις προθεσμιών (WorkManager)\n" +
                            "✓ Κρυπτογραφημένο αντίγραφο ασφαλείας (backup/restore)"
                        else
                            "✓ Unlimited active & archived cases (Free: 2)\n" +
                            "✓ Encrypted Evidence Vault & SHA-256 hashes\n" +
                            "✓ Copy-safe image redaction tool\n" +
                            "✓ Formatted PDF dossier export (EU AI Act Art. 50 tagged)\n" +
                            "✓ On-device verified deadline reminders (WorkManager)\n" +
                            "✓ Encrypted local backup and restore",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        if (isGreek)
                            "Δωρεάν παραμένουν πάντα: δρομολόγηση δικαιωμάτων, επίσημοι σύνδεσμοι, 112 και έως 2 φάκελοι. Οδηγία 2011/83/ΕΕ Άρθρο 16(m): με τη ρητή συναίνεση άμεσης πρόσβασης στο Google Play λήγει το δικαίωμα υπαναχώρησης 14 ημερών."
                        else
                            "Always free: rights routing, official links, 112 help, and up to 2 cases. Directive 2011/83/EU Art. 16(m): with prior express consent to immediate performance on Google Play, the 14-day withdrawal right ends.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    billingState.statusMessage?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { app.billingManager.launchPurchaseFlow(activity) },
                    colors = ButtonDefaults.buttonColors(containerColor = ProGold, contentColor = AegeanNavy)
                ) {
                    Text(if (isGreek) "Ξεκλείδωμα Pro" else "Unlock Pro")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { app.billingManager.restorePurchases() }) {
                        Text(if (isGreek) "Επαναφορά" else "Restore")
                    }
                    TextButton(onClick = { showProSheet = false }) {
                        Text(if (isGreek) "Κλείσιμο" else "Close")
                    }
                }
            }
        )
    }
}

@Composable
private fun IntakeTab(
    catalog: CatalogPackage,
    engine: RightsGraphEngine,
    retriever: LocalBm25Retriever,
    isGreek: Boolean,
    onEmergency: () -> Unit,
    onCreateCase: (RouteMatch, String, Map<String, String>) -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var selectedSector by remember { mutableStateOf<String?>(null) }
    var priorContact by remember { mutableStateOf<String?>(null) }     // "true" / "false" / null (UNKNOWN)
    var crossBorder by remember { mutableStateOf<String?>(null) }
    var pendingInCourt by remember { mutableStateOf<String?>(null) }
    var wantsAnonymous by remember { mutableStateOf<String?>(null) }
    var desiredOutcome by remember { mutableStateOf<String?>(null) }
    var eventDate by remember { mutableStateOf("") }
    var region by remember { mutableStateOf("") }

    val facts = remember(selectedSector, priorContact, crossBorder, pendingInCourt, wantsAnonymous, desiredOutcome, eventDate, region, query) {
        buildMap<String, String> {
            if (EmergencyDetector.isEmergency(query)) put("is_emergency", "true")
            selectedSector?.let { put("sector", it) }
            if (selectedSector == "consumer") put("counterparty_type", "private_business")
            if (selectedSector == "public_admin") put("counterparty_type", "public_authority")
            priorContact?.let { put("prior_company_contact", it) }
            crossBorder?.let { put("cross_border_eu", it) }
            pendingInCourt?.let { put("pending_in_court", it) }
            wantsAnonymous?.let { put("wants_anonymous", it) }
            desiredOutcome?.let { put("desired_outcome", it) }
            if (eventDate.isNotBlank()) put("event_date", eventDate.trim())
            if (region.isNotBlank()) put("region", region.trim())
        }
    }

    val bm25Scores = remember(query, catalog) { retriever.search(query) }
    val result = remember(facts, bm25Scores, isGreek, catalog) {
        engine.route(facts, bm25Scores, isGreek = isGreek)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                if (isGreek) "Περιγράψτε το πρόβλημά σας" else "Describe your issue",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        if (isGreek) "π.χ. κατεστραμμένο δέμα courier, υπαναχώρηση eshop, GDPR…"
                        else "e.g. damaged courier parcel, 14-day withdrawal, GDPR…"
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3
            )
            Text(
                if (isGreek) "Μην εισάγετε ΑΦΜ, ΑΜΚΑ ή προσωπικά δεδομένα τρίτων."
                else "Do not enter tax IDs, social security numbers, or third-party personal data.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Text(if (isGreek) "Τομέας υπόθεσης" else "Case category", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SECTORS.filterIndexed { index, chip -> expanded || index < 6 || selectedSector == chip.key }.forEach { chip ->
                    FilterChip(
                        selected = selectedSector == chip.key,
                        onClick = {
                            selectedSector = if (selectedSector == chip.key) null else chip.key
                            priorContact = null
                            crossBorder = null
                            pendingInCourt = null
                            wantsAnonymous = null
                            desiredOutcome = null
                            region = ""
                        },
                        label = { Text(if (isGreek) chip.el else chip.en) }
                    )
                }
            }
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) (if (isGreek) "Λιγότερα" else "Show fewer")
                    else (if (isGreek) "Όλοι οι τομείς" else "All categories"))
                Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
            }
        }

        // Critical clarifying questions (with explicit "Unknown" choice!)
        if (selectedSector != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (isGreek) "Λίγες διευκρινίσεις" else "A few details",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        TriStateQuestionRow(
                            label = if (isGreek) "Προηγήθηκε γραπτό παράπονο στην εταιρεία;" else "Prior written complaint sent to company?",
                            value = priorContact,
                            isGreek = isGreek,
                            onChange = { priorContact = it }
                        )
                        if (selectedSector in setOf("consumer", "public_admin")) {
                            TriStateQuestionRow(
                                label = if (isGreek) "Επιχείρηση/αρχή άλλης χώρας ΕΕ;" else "Cross-border EU entity?",
                                value = crossBorder,
                                isGreek = isGreek,
                                onChange = { crossBorder = it }
                            )
                        }
                        if (selectedSector in setOf("consumer", "banking")) {
                            TriStateQuestionRow(
                                label = if (isGreek) "Εκκρεμεί ήδη σε δικαστήριο;" else "Already pending in court?",
                                value = pendingInCourt,
                                isGreek = isGreek,
                                onChange = { pendingInCourt = it }
                            )
                        }
                        if (selectedSector == "labour") {
                            TriStateQuestionRow(
                                label = if (isGreek) "Επιθυμείτε ανώνυμη καταγγελία;" else "Do you want an anonymous report?",
                                value = wantsAnonymous,
                                isGreek = isGreek,
                                onChange = { wantsAnonymous = it }
                            )
                        }
                        if (selectedSector in setOf("consumer", "public_admin")) {
                            TriStateChoiceRow(
                                label = if (isGreek) "Επιθυμητό αποτέλεσμα" else "Desired outcome",
                                value = desiredOutcome,
                                optionA = "individual_redress" to (if (isGreek) "Αποκατάσταση" else "Redress"),
                                optionB = "supervisory_report" to (if (isGreek) "Εποπτική καταγγελία" else "Supervisory"),
                                isGreek = isGreek,
                                onChange = { desiredOutcome = it }
                            )
                        }
                        if (selectedSector in setOf("water", "property_environment")) {
                            OutlinedTextField(
                                value = region,
                                onValueChange = { region = it },
                                label = { Text(if (isGreek) "Περιοχή / Δήμος" else "Region / Municipality") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        OutlinedTextField(
                            value = eventDate,
                            onValueChange = { eventDate = it },
                            label = { Text(if (isGreek) "Ημερομηνία συμβάντος (YYYY-MM-DD)" else "Event date (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (result.emergencyTriggered) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = EmergencyRed)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (isGreek) "ΕΝΤΟΠΙΣΤΗΚΕ ΕΠΕΙΓΟΝ ΠΕΡΙΣΤΑΤΙΚΟ" else "EMERGENCY DETECTED",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Button(
                            onClick = onEmergency,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = EmergencyRed)
                        ) {
                            Text(if (isGreek) "Άνοιγμα Γραμμών 112" else "Open 112 Lines")
                        }
                    }
                }
            }
        } else if (result.abstained) {
            item {
                Card {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            if (isGreek) "Χρειάζονται περισσότερα στοιχεία" else "More information needed",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (isGreek) "Επιλέξτε τομέα και απαντήστε στις ερωτήσεις που γνωρίζετε. Αν τα στοιχεία δεν επαρκούν, δεν εμφανίζεται σύσταση."
                            else "Choose a category and answer what you know. We only suggest a route when there is enough information.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        } else {
            items(result.eligible, key = { it.procedure.id }) { match ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            if (isGreek) match.procedure.titleEl else match.procedure.titleEn,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (isGreek) match.authority.nameEl else match.authority.nameEn,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            if (isGreek) match.procedure.summaryEl else match.procedure.summaryEn,
                            style = MaterialTheme.typography.bodySmall
                        )
                        match.procedure.deadlineRule?.takeIf { it.isVerified && result.catalogFresh && match.procedure.reviewStatus == "reviewed" }?.let { dr ->
                            Text(
                                "⏱ " + (if (isGreek) dr.noteEl else dr.noteEn),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (match.warnings.isNotEmpty()) {
                            Text(
                                "⚠ " + match.warnings.first(),
                                style = MaterialTheme.typography.labelSmall,
                                color = EmergencyRed
                            )
                        }
                        Text(
                            "Sources: ${match.citedSourceIds.joinToString(", ")} • v${catalog.catalogVersion} (${match.procedure.reviewStatus})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onCreateCase(match, query, facts) }) {
                                Text(if (isGreek) "Νέος Φάκελος" else "Open Case")
                            }
                            OutlinedButton(onClick = { openVerifiedUrl(context, match.authority.officialUrl, match.authority) }) {
                                Text(if (isGreek) "Επίσημη Πύλη" else "Official Portal")
                            }
                        }
                    }
                }
            }
        }

        // Honest status footer
        item {
            Text(
                when {
                    !result.catalogFresh -> if (isGreek) "Ο κατάλογος έχει λήξει" else "Catalog expired"
                    catalog.status == CatalogStatus.draft -> if (isGreek) "Δοκιμαστικός κατάλογος • Εκκρεμεί νομικός έλεγχος" else "Draft catalog • Legal review pending"
                    else -> "v${catalog.catalogVersion}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)
            )
        }
    }
}

@Composable
private fun TriStateQuestionRow(label: String, value: String?, isGreek: Boolean, onChange: (String?) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = value == "true", onClick = { onChange("true") }, label = { Text(if (isGreek) "Ναι" else "Yes") })
            FilterChip(selected = value == "false", onClick = { onChange("false") }, label = { Text(if (isGreek) "Όχι" else "No") })
            FilterChip(selected = value == null, onClick = { onChange(null) }, label = { Text(if (isGreek) "Άγνωστο" else "Unknown") })
        }
    }
}

@Composable
private fun TriStateChoiceRow(
    label: String,
    value: String?,
    optionA: Pair<String, String>,
    optionB: Pair<String, String>,
    isGreek: Boolean,
    onChange: (String?) -> Unit
) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = value == optionA.first, onClick = { onChange(optionA.first) }, label = { Text(optionA.second) })
            FilterChip(selected = value == optionB.first, onClick = { onChange(optionB.first) }, label = { Text(optionB.second) })
            FilterChip(selected = value == null, onClick = { onChange(null) }, label = { Text(if (isGreek) "Άγνωστο" else "Unknown") })
        }
    }
}

@Composable
private fun CasesTab(
    cases: List<CaseRecord>,
    catalog: CatalogPackage,
    isGreek: Boolean,
    isPro: Boolean,
    onSelectCase: (CaseRecord) -> Unit,
    onUpgrade: () -> Unit
) {
    val active = cases.count { it.state != CaseState.CLOSED }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!isPro) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (isGreek) "Δωρεάν Πλάνο: $active / ${PlayBillingManager.FREE_MAX_ACTIVE_CASES} ενεργοί"
                                else "Free Plan: $active / ${PlayBillingManager.FREE_MAX_ACTIVE_CASES} active",
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (isGreek) "Αναβαθμίστε εφάπαξ για PDF, αποδεικτικά & απεριόριστους φακέλους."
                                else "Unlock once for PDFs, evidence vault & unlimited cases.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TextButton(onClick = onUpgrade) { Text("Pro") }
                    }
                }
            }
        }
        if (cases.isEmpty()) {
            item {
                Text(
                    if (isGreek) "Δεν υπάρχουν αποθηκευμένοι φάκελοι. Ξεκινήστε από την καρτέλα «Έλεγχος»."
                    else "No saved cases yet. Start from the Check tab.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            items(cases, key = { it.id }) { c ->
                val auth = catalog.authorityById(c.authorityId)
                Card(modifier = Modifier.fillMaxWidth().clickable { onSelectCase(c) }) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(c.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Badge { Text(c.state.name) }
                        }
                        Text(
                            if (isGreek) auth?.nameEl ?: c.authorityId else auth?.nameEn ?: c.authorityId,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            "${c.evidence.size} evidence • v${c.catalogVersion}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthoritiesTab(catalog: CatalogPackage, isGreek: Boolean) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf("") }
    val shown = remember(filter, catalog) {
        if (filter.isBlank()) catalog.authorities
        else catalog.authorities.filter {
            it.nameEl.contains(filter, ignoreCase = true) ||
                it.nameEn.contains(filter, ignoreCase = true) ||
                it.officialDomain.contains(filter, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                label = { Text(if (isGreek) "Αναζήτηση αρχής…" else "Search authority…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        items(shown, key = { it.id }) { auth ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (isGreek) auth.nameEl else auth.nameEn, fontWeight = FontWeight.Bold)
                    Text(auth.officialDomain, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    val flags = buildList {
                        if (auth.requiresTaxisnet) add("Taxisnet")
                        if (auth.allowsAnonymous) add(if (isGreek) "Ανώνυμα" else "Anonymous OK")
                        auth.hotline?.let { add("☎ $it") }
                    }
                    if (flags.isNotEmpty()) {
                        Text(flags.joinToString(" • "), style = MaterialTheme.typography.labelSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { openVerifiedUrl(context, auth.officialUrl, auth) }) {
                            Text(if (isGreek) "Άνοιγμα" else "Open")
                        }
                        auth.hotline?.let { phone ->
                            TextButton(onClick = { openDialer(context, phone) }) {
                                Text(phone)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTab(
    app: MyRightsApplication,
    activity: MainActivity,
    catalog: CatalogPackage,
    isGreek: Boolean,
    isPro: Boolean,
    priceLabel: String,
    statusMessage: String?,
    onFlagSecureChanged: (Boolean) -> Unit,
    onLanguageChanged: (String) -> Unit,
    onOpenPro: () -> Unit,
    onCatalogUpdated: (CatalogPackage) -> Unit,
    onRestore: (List<CaseRecord>) -> Unit,
    onDeleteAllData: () -> Unit
) {
    val context = LocalContext.current
    var flagSecure by remember { mutableStateOf(app.vaultStore.isFlagSecureEnabled()) }
    var showLicenses by remember { mutableStateOf(false) }
    var confirmErase by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (isPro) (if (isGreek) "Δικαιώματα Pro Ενεργό" else "MyRightsGR Pro Active")
                    else (if (isGreek) "Αναβάθμιση σε Pro — $priceLabel εφάπαξ" else "Upgrade to Pro — $priceLabel one-time"),
                    fontWeight = FontWeight.Bold
                )
                if (!isPro) {
                    Button(
                        onClick = onOpenPro,
                        colors = ButtonDefaults.buttonColors(containerColor = ProGold, contentColor = AegeanNavy)
                    ) { Text(if (isGreek) "Προβολή & Αγορά" else "View & Unlock") }
                }
                TextButton(onClick = { app.billingManager.restorePurchases() }) {
                    Text(if (isGreek) "Επαναφορά αγορών Google Play" else "Restore Google Play purchases")
                }
                statusMessage?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
            }
        }

        Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isGreek) "Γλώσσα / Language" else "Language / Γλώσσα", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = isGreek, onClick = { onLanguageChanged("el") }, label = { Text("Ελληνικά (Δικαιώματα)") })
                    FilterChip(selected = !isGreek, onClick = { onLanguageChanged("en") }, label = { Text("English (MyRightsGR)") })
                }
            }
        }

        Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isGreek) "Ασφάλεια & Ιδιωτικότητα" else "Security & Privacy", fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isGreek) "Φραγή στιγμιότυπων" else "Block screenshots", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Switch(checked = flagSecure, onCheckedChange = {
                        flagSecure = it
                        onFlagSecureChanged(it)
                    })
                }
                BackupControls(app.vaultStore, isGreek, isPro, onOpenPro, onRestore)
                OutlinedButton(
                    onClick = { confirmErase = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = EmergencyRed)
                ) {
                    Text(if (isGreek) "Διαγραφή Όλων των Τοπικών Δεδομένων (GDPR)" else "Delete All Local Data (GDPR)")
                }
            }
        }

        Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (isGreek) "Πληροφορίες & Διαφάνεια AI" else "About & AI Transparency", fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.disclaimer_short), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.ai_act_notice), style = MaterialTheme.typography.bodySmall)
                CatalogImport(app.catalogRepository, isGreek, onCatalogUpdated)
                TextButton(onClick = { showLicenses = true }) {
                    Text(if (isGreek) "Άδειες λογισμικού" else "Software licenses")
                }
                Text("Version: ${BuildConfig.VERSION_NAME} • Catalog: ${catalog.catalogVersion} (${catalog.status})", style = MaterialTheme.typography.bodySmall)
                Text(
                    if (isGreek) "Copyright (c) 2026 [LEGAL_ENTITY_OR_OWNER_NAME]. Με επιφύλαξη παντός δικαιώματος."
                    else "Copyright (c) 2026 [LEGAL_ENTITY_OR_OWNER_NAME]. All rights reserved.",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }

    if (showLicenses) {
        val lines = remember { context.assets.open("open_source_licenses.txt").bufferedReader().use { it.readLines() } }
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text(if (isGreek) "Άδειες λογισμικού" else "Software licenses") },
            text = { LazyColumn { items(lines) { Text(it, style = MaterialTheme.typography.bodySmall) } } },
            confirmButton = { TextButton(onClick = { showLicenses = false }) { Text(if (isGreek) "Κλείσιμο" else "Close") } }
        )
    }

    if (confirmErase) {
        AlertDialog(
            onDismissRequest = { confirmErase = false },
            title = { Text(if (isGreek) "Οριστική Διαγραφή;" else "Permanent Deletion?", color = EmergencyRed) },
            text = {
                Text(
                    if (isGreek) "Θα διαγραφούν όλοι οι φάκελοι και τα κρυπτογραφημένα συνημμένα από τη συσκευή. Δεν υπάρχει cloud backup."
                    else "All cases and encrypted evidence on this device will be permanently destroyed. There is no cloud backup."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmErase = false
                        onDeleteAllData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed)
                ) { Text(if (isGreek) "Διαγραφή" else "Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmErase = false }) { Text(if (isGreek) "Άκυρο" else "Cancel") }
            }
        )
    }
}

private fun openDialer(context: android.content.Context, number: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_DIAL, "tel:$number".toUri()))
    } catch (_: android.content.ActivityNotFoundException) {
        Toast.makeText(context, number, Toast.LENGTH_LONG).show()
    }
}

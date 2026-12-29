package gr.myrights.app.ui

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.ui.res.stringResource
import gr.myrights.app.R
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import gr.myrights.app.security.VaultStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.viewmodel.compose.viewModel
import gr.myrights.app.MainActivity
import gr.myrights.app.MyRightsApplication
import gr.myrights.app.billing.PlayBillingManager
import gr.myrights.app.billing.CheckoutConsent
import gr.myrights.app.security.VaultChanged
import gr.myrights.domain.*
import gr.myrights.retrieval.LocalBm25Retriever
import gr.myrights.rules.RightsGraphEngine
import java.time.Instant
import java.util.UUID

internal enum class ResetState { Idle, Pending, Accepted, Changed, Failed }

// Keep unsaved input across configuration changes without serializing it into saved state.
internal class Session : ViewModel() {
    var reset by mutableStateOf(ResetState.Idle)
        private set

    // An activity recreation can neither submit the request again nor dismiss
    // a failure. Never save a destructive command or a case list to a Bundle.
    fun requestReset(store: VaultStore, confirmed: List<CaseRecord>) {
        if (reset != ResetState.Idle) return
        reset = ResetState.Pending
        viewModelScope.launch {
            reset = try {
                if (withContext(Dispatchers.IO) { store.requestAppReset(confirmed) }) ResetState.Accepted
                else ResetState.Failed
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: VaultChanged) {
                ResetState.Changed
            } catch (_: Exception) {
                ResetState.Failed
            }
        }
    }

    fun dismissResetFailure() {
        if (reset == ResetState.Failed || reset == ResetState.Changed) reset = ResetState.Idle
    }

    var tab by mutableIntStateOf(0)
    var intake by mutableStateOf(Intake())
    val filter = TextFieldState()
    val caseSearch = TextFieldState()
    var caseFilter by mutableStateOf(CaseFilter.All)
    var preparation by mutableStateOf<PreparationDraft?>(null)
    var editing: CaseDraft? = null
    val redaction = RedactionSession()
    private var selectedCase by mutableStateOf<String?>(null)

    // All three drafts belong to one case. A configuration change keeps the same owner.
    var caseId: String?
        get() = selectedCase
        set(value) {
            if (value == selectedCase) return
            editing = null
            preparation = null
            redaction.clear()
            selectedCase = value
        }
}

@Composable
internal fun SettingsGate(app: MyRightsApplication, ready: @Composable (gr.myrights.app.UserSettings) -> Unit) {
    val context = LocalContext.current
    val greek = LocalLanguage.current == "el"
    val state = app.settings
    val saved = state.current
    if (saved == null) {
        if (state.readFailed) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(if (greek) "Δεν μπορέσαμε να διαβάσουμε τις ρυθμίσεις σας. Δοκιμάστε ξανά."
                    else tr("We couldn’t load your settings. Please try again."))
                Text(if (greek) "Αν κινδυνεύετε, καλέστε αμέσως το 112."
                    else tr("If you’re in immediate danger, call 112."))
                Button(onClick = state::load) { Text(if (greek) "Δοκιμάστε ξανά" else tr("Retry")) }
            }
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        return
    }
    if (state.writeFailed) {
        LaunchedEffect(Unit) {
            Toast.makeText(context, if (greek) "Οι αλλαγές δεν αποθηκεύτηκαν." else tr("Could not save changes"),
                Toast.LENGTH_LONG).show()
            state.dismissFailure()
        }
    }
    if (saved.recovered) {
        var seen by rememberSaveable { mutableStateOf(false) }
        if (!seen) AppAlertDialog(
            onDismissRequest = { seen = true },
            text = { Text(if (greek) "Το αρχείο ρυθμίσεων είχε πρόβλημα. Επαναφέραμε τις ρυθμίσεις και ενεργοποιήσαμε τον αποκλεισμό στιγμιότυπων οθόνης. Οι υποθέσεις σας φυλάσσονται χωριστά."
                else tr("Your settings file was damaged. We reset your preferences and turned on screenshot protection. Your cases are stored separately.")) },
            confirmButton = { TextButton({ seen = true }) { Text(stringResource(R.string.next_step)) } }
        )
    }
    ready(saved)
}

@Composable
fun MyRightsAppRoot(
    app: MyRightsApplication,
    activity: MainActivity,
    flagSecure: Boolean,
    onFlagSecureChanged: (Boolean) -> Unit,
    onLanguageChanged: (String) -> Unit
) {
    val context = LocalContext.current
    val freeLimitMessage = stringResource(R.string.free_limit_reached)
    val currentLocale = AppCompatDelegate.getApplicationLocales().get(0)?.language ?: "el"
    val isGreek = currentLocale == "el"

    var catalog by remember { mutableStateOf(app.catalogRepository.loadActiveCatalog()) }
    var attempt by remember { mutableIntStateOf(0) }
    var vault by remember(attempt) { mutableStateOf(runCatching { app.vaultStore.loadCases() }) }
    val cases = vault.getOrNull()
    if (cases == null) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(if (isGreek) "Δεν ήταν δυνατό να ανοίξουν οι υποθέσεις σας. Τα στοιχεία σας παραμένουν αποθηκευμένα." else tr("Your cases couldn’t be opened. Your saved data is still in place."))
            Text(if (isGreek) "Αν κινδυνεύετε, καλέστε αμέσως το 112." else tr("If you’re in immediate danger, call 112."))
            Button(onClick = { attempt++ }) { Text(if (isGreek) "Δοκιμάστε ξανά" else tr("Retry")) }
            // If Android cannot open the vault, users can still manage the
            // installation in Settings. Opening this screen deletes nothing.
            val details = remember(context) {
                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    "package:${context.packageName}".toUri())
            }
            if (details.resolveActivity(context.packageManager) != null) {
                TextButton(onClick = {
                    try {
                        context.startActivity(details)
                    } catch (_: android.content.ActivityNotFoundException) {
                        attempt++
                    } catch (_: SecurityException) {
                        attempt++
                    }
                }) {
                    Text(if (isGreek) "Ρυθμίσεις εφαρμογής στο Android" else tr("Open app settings in Android"))
                }
            }
        }
        return
    }
    val billingState by app.billingManager.state.collectAsState()
    val session = viewModel<Session>()
    val reset = session.reset
    if (reset == ResetState.Pending || reset == ResetState.Accepted) {
        // Android normally terminates this process. An accepted request is
        // not evidence of deletion. Protect the closing window and never retry.
        BackHandler { }
        LaunchedEffect(reset) {
            activity.protectWhileErasing()
            if (reset == ResetState.Accepted) activity.finishAndRemoveTask()
        }
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, androidx.compose.ui.Alignment.CenterVertically)) {
            CircularProgressIndicator()
            Text(if (isGreek) "Αναμονή για διαγραφή των δεδομένων από το Android…"
                else tr("Waiting for Android to clear the app’s data…"))
        }
        return
    }
    if (reset == ResetState.Failed || reset == ResetState.Changed) {
        val message = when {
            reset == ResetState.Changed && isGreek -> "Οι υποθέσεις σας έχουν αλλάξει. Ελέγξτε τις πριν ζητήσετε ξανά διαγραφή."
            reset == ResetState.Changed -> tr("Your cases have changed. Review them before requesting deletion again.")
            isGreek -> "Η διαγραφή δεν ξεκίνησε. Δοκιμάστε ξανά ή ανοίξτε τις ρυθμίσεις της εφαρμογής στο Android."
            else -> tr("Deletion didn’t start. Try again or open the app’s settings in Android.")
        }
        LaunchedEffect(reset) {
            attempt++
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            session.dismissResetFailure()
            activity.recreate()
        }
        return
    }
    var selectedTab by session::tab
    val showOnboarding = app.settings.current?.onboarding != true
    val needsChoice = app.crashConsent.choice == gr.myrights.app.diagnostics.Sharing.Undecided
    var askCrash by rememberSaveable { mutableStateOf(needsChoice) }
    if (askCrash && !showOnboarding && needsChoice) {
        CrashPrompt(app.crashConsent, isGreek) { askCrash = false }
    }
    var showEmergencyDialog by rememberSaveable { mutableStateOf(false) }
    var showProSheet by remember { mutableStateOf(false) }
    var caseId by session::caseId

    val engine = remember(catalog) { RightsGraphEngine(catalog) }
    val retriever = remember(catalog) { LocalBm25Retriever(catalog) }

    fun refreshAfterConflict(changed: VaultChanged) {
        vault = Result.success(changed.latest)
        // Keep unsaved input for review, unless its owning case has been deleted.
        if (caseId != null && changed.latest.none { it.id == caseId }) {
            caseId = null
        }
        Toast.makeText(context, if (isGreek) "Η υπόθεση έχει αλλάξει. Δείτε τις τελευταίες αλλαγές και δοκιμάστε ξανά."
            else tr("The case has changed. Check the latest version and try again."), Toast.LENGTH_LONG).show()
    }

    fun persistCases(commit: () -> List<CaseRecord>): Boolean {
        return try {
            vault = Result.success(commit())
            true
        } catch (changed: VaultChanged) {
            refreshAfterConflict(changed)
            false
        } catch (_: Exception) {
            app.diagnostics.saveFailed()
            Toast.makeText(context, if (isGreek) "Οι αλλαγές δεν αποθηκεύτηκαν." else tr("Could not save changes"), Toast.LENGTH_LONG).show()
            false
        }
    }


    BackHandler(enabled = selectedTab != 0 && caseId == null) { selectedTab = 0 }
    Frame(isGreek, selectedTab, { selectedTab = it }, showOnboarding, onLanguageChanged, draft = catalog.status == gr.myrights.domain.CatalogStatus.draft,
        emergency = { showEmergencyDialog = true },
        accept = app.settings::acknowledge
    ) { page ->
        when (page) {
            0 -> IntakeTab(
                home = session.intake,
                active = selectedTab == 0,
                catalog = catalog,
                engine = engine,
                retriever = retriever,
                isGreek = isGreek,
                onDirectory = { session.filter.clearText(); selectedTab = 2 },
                onEmergency = { showEmergencyDialog = true },
                onCreateCase = { match, description, factsMap ->
                    val activeCount = cases.count { it.state != CaseState.CLOSED }
                    if (!billingState.isProUnlocked && activeCount >= PlayBillingManager.FREE_MAX_ACTIVE_CASES) {
                        showProSheet = true
                        Toast.makeText(
                            context,
                            freeLimitMessage,
                            Toast.LENGTH_LONG
                        ).show()
                        return@IntakeTab
                    }
                    val now = Instant.now().toString()
                    val newCase = CaseRecord(
                        id = UUID.randomUUID().toString(),
                        title = if (isGreek) match.procedure.titleEl else tr(match.procedure.titleEn),
                        description = description,
                        procedureId = match.procedure.id,
                        authorityId = match.authority.id,
                        catalogVersion = catalog.catalogVersion,
                        state = CaseState.DRAFT,
                        preparation = match.procedure.preparationItems(),
                        facts = factsMap.mapValues { (k, v) -> UserFact(k, v) },
                        timeline = listOf(
                            TimelineEntry(UUID.randomUUID().toString(), now, if (isGreek) "Αποθηκεύσατε την υπόθεση" else tr("Case saved"),
                                match.procedure.id, provenance = "case_created")
                        ),
                        createdAtIso = now,
                        updatedAtIso = now
                    )
                    if (!persistCases { app.vaultStore.addCase(cases, newCase) }) return@IntakeTab
                    session.caseSearch.clearText()
                    session.caseFilter = CaseFilter.All
                    selectedTab = 1
                    if (session.intake.chatGuide != null) session.intake.closeChatGuide()
                    else session.intake = Intake()
                    caseId = newCase.id
                }
            )
            1 -> CasesTab(
                session = session,
                cases = cases,
                catalog = catalog,
                isGreek = isGreek,
                isPro = billingState.isProUnlocked,
                onSelectCase = { caseId = it.id },
                onStart = { selectedTab = 0 },
                onUpgrade = { showProSheet = true }
            )
            2 -> AuthoritiesTab(catalog, isGreek, session)
            3 -> SettingsTab(
                app = app,
                catalog = catalog,
                isGreek = isGreek,
                isPro = billingState.isProUnlocked,
                flagSecure = flagSecure,
                onFlagSecureChanged = onFlagSecureChanged,
                onLanguageChanged = onLanguageChanged,
                onOpenPro = { showProSheet = true },
                onCatalogUpdated = { catalog = it },
                // Another window can commit between restore and this UI callback.
                onRestore = { attempt++; selectedTab = 1 },
                onDeleteAllData = { session.requestReset(app.vaultStore, cases) }
            )
        }
    }

    // Case Detail Dialog
    val openCase = cases.firstOrNull { it.id == caseId }
    if (openCase != null) {
        CaseDetailDialog(
            caseRecord = openCase,
            catalog = catalog,
            app = app,
            isGreek = isGreek,
            isPro = billingState.isProUnlocked,
            session = session,
            onDismiss = { caseId = null },
            onUpdateCase = { updated ->
                // A failed launch can follow a recorded handoff in the same click before
                // recomposition. Only this exact transition may advance the editor's base.
                val latest = vault.getOrNull()?.singleOrNull { it.id == openCase.id }
                val expected = if (latest?.state == CaseState.HANDOFF && updated.state == CaseState.FAILED &&
                    latest.reconcile(CaseState.FAILED).copy(updatedAtIso = updated.updatedAtIso) == updated
                ) latest else openCase
                persistCases { app.vaultStore.replaceCase(expected, updated) }
            },
            onDeleteCase = { id ->
                if (id == openCase.id && persistCases { app.vaultStore.replaceCase(openCase, null) }) {
                    gr.myrights.app.reminders.DeadlineReminderWorker.cancel(context, id)
                    caseId = null
                }
            },
            onOpenProUpgrade = { showProSheet = true }
        )
    }


    if (showEmergencyDialog) EmergencyPage(isGreek, { showEmergencyDialog = false }) { openContactApp(context, it) }
    if (showProSheet) {
        val consent = remember(activity) { CheckoutConsent() }
        DisposableEffect(consent) { onDispose { consent.close() } }
        ProPage(
            isGreek, billingState, { consent.close(); showProSheet = false },
            { app.billingManager.restorePurchases() }, { app.billingManager.launchPurchaseFlow(activity, consent) }
        )
    }
}

internal fun openDialer(context: android.content.Context, number: String) {
    if (!openContactApp(context, Intent(Intent.ACTION_DIAL, "tel:$number".toUri()))) {
        Toast.makeText(context, number, Toast.LENGTH_LONG).show()
    }
}

private fun openContactApp(context: android.content.Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (_: android.content.ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

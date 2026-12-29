package gr.myrights.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import gr.myrights.app.ui.theme.Glass
import gr.myrights.app.ui.theme.Pine
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import gr.myrights.app.BuildConfig
import gr.myrights.app.MyRightsApplication
import gr.myrights.app.R
import gr.myrights.app.billing.PlayBillingManager
import gr.myrights.domain.*
import gr.myrights.retrieval.GreekTextNormalizer

// A regulator can supply guidance even when a letter goes to the seller or carrier.
// Keep that association for research without presenting it as the intended recipient.
internal val ProcedureRecord.hasAuthorityDestination: Boolean
    get() = when (channel.channelType) {
        "web_handoff" -> !channel.officialUrl.isNullOrBlank()
        "email_handoff" -> !channel.officialEmail.isNullOrBlank()
        else -> false
    }

internal fun CaseState.display(el: Boolean) = when (this) {
    CaseState.DRAFT -> if (el) "Προσχέδιο" else tr("Draft")
    CaseState.NEEDS_INFO -> if (el) "Λείπουν στοιχεία" else tr("Missing details")
    CaseState.READY -> if (el) "Έτοιμη για έλεγχο" else tr("Ready")
    CaseState.APPROVED -> if (el) "Δώσατε έγκριση" else tr("Approved")
    CaseState.HANDOFF -> if (el) "Σε εξέλιξη" else tr("In progress")
    CaseState.CONFIRMED -> if (el) "Επιβεβαιώσατε την υποβολή" else tr("Confirmed")
    CaseState.UNKNOWN -> if (el) "Δεν έχει επιβεβαιωθεί η υποβολή" else tr("Submission unconfirmed")
    CaseState.FAILED -> if (el) "Η υποβολή απέτυχε" else tr("Failed")
    CaseState.ACKNOWLEDGED -> if (el) "Επιβεβαίωση παραλαβής" else tr("Receipt confirmed")
    CaseState.CLOSED -> if (el) "Αρχειοθετημένη" else tr("Archived")
}

internal enum class CaseFilter { All, Active, Closed }

internal fun visibleCases(
    cases: List<CaseRecord>, catalog: CatalogPackage, filter: CaseFilter, query: String
): List<CaseRecord> {
    val words = GreekTextNormalizer.normalize(query).split(' ')
    return cases.filter { record ->
        val closed = record.state == CaseState.CLOSED
        if ((filter == CaseFilter.Closed && !closed) || (filter == CaseFilter.Active && closed)) return@filter false
        if (query.isBlank()) return@filter true
        val procedure = catalog.procedureById(record.procedureId)?.takeIf { record.catalogVersion == catalog.catalogVersion }
        val name = listOfNotNull(record.privateLabel, record.title, procedure?.titleEl, procedure?.titleEn, procedure?.titleEn?.let { tr(it) }).joinToString(" ")
        GreekTextNormalizer.matchesDirectory(GreekTextNormalizer.normalize(name), words)
    }.sortedByDescending { it.updatedAtIso }
}

@Composable
internal fun CasesTab(
    session: Session,
    cases: List<CaseRecord>, catalog: CatalogPackage, isGreek: Boolean, isPro: Boolean,
    onSelectCase: (CaseRecord) -> Unit, onStart: () -> Unit, onUpgrade: () -> Unit
) {
    val query = session.caseSearch.text.toString()
    var filter by session::caseFilter
    val options = LocalOptions.current
    val shown = remember(cases, catalog, filter, query, options.newest, LocalLanguage.current) {
        visibleCases(cases, catalog, filter, query).sortedBy { it.updatedAtIso }.let { if (options.newest) it.asReversed() else it }
    }
    val active = cases.count { it.state != CaseState.CLOSED }
    val max = PlayBillingManager.FREE_MAX_ACTIVE_CASES
    LazyColumn(Modifier.fillMaxSize().testTag("case-list"), contentPadding = pageInsets, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Heading(stringResource(R.string.cases_title)) }
        if (!isPro && cases.isNotEmpty()) item {
            Surface(onClick = onUpgrade, shape = MaterialTheme.shapes.medium) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (!needsTextSpace) Token(Icons.Outlined.Folder)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val count = if (isGreek) "$active από $max" else tr("{0} of {1}", active, max)
                        val activeLabel = if (isGreek) "Ενεργές υποθέσεις" else tr("Active cases")
                        Text(if (needsTextSpace) "$activeLabel\n$count" else "$activeLabel · $count", style = fonts.labelLarge)
                        LinearProgressIndicator(progress = { active.toFloat() / max }, modifier = Modifier.fillMaxWidth())
                    }
                    Text("Pro", style = fonts.titleSmall, color = colors.primary)
                    if (!needsTextSpace) Icon(Icons.Outlined.ChevronRight, null, tint = colors.primary)
                }
            }
        }
        if (cases.isEmpty()) item {
            Panel {
                Illustration(folder = true)
                Text(if (isGreek) "Δεν έχετε αποθηκευμένες υποθέσεις" else tr("You have no saved cases yet"),
                    Modifier.fillMaxWidth(), style = fonts.titleLarge, textAlign = TextAlign.Center)
                Text(if (isGreek) "Για να κρατήσετε έναν οδηγό μαζί με τις απαντήσεις σας, πατήστε «Αποθήκευση υπόθεσης» στο τέλος του οδηγού."
                    else tr("Choose a topic and follow the steps. When you find the right guide, tap “Save case”."),
                    Modifier.fillMaxWidth(), style = fonts.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                Primary(if (isGreek) "Επιλογή κατηγορίας" else tr("Choose a topic"), onClick = onStart)
            }
        }
        if (cases.isNotEmpty()) item {
            OutlinedTextField(state = session.caseSearch, modifier = Modifier.fillMaxWidth(),
                inputTransformation = InputTransformation.maxLengthReject(100), lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(showKeyboardOnFocus = false),
                label = { Text(if (isGreek) "Αναζήτηση με τίτλο ή διαδικασία" else tr("Case title or procedure")) },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = if (query.isEmpty()) null else {
                    { IconButton({ session.caseSearch.clearText() }) { Icon(Icons.Outlined.Close, if (isGreek) "Εκκαθάριση αναζήτησης" else tr("Clear")) } }
                }, shape = MaterialTheme.shapes.medium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (choice in CaseFilter.entries) {
                    val label = when (choice) {
                        CaseFilter.All -> if (isGreek) "Όλες" else tr("All")
                        CaseFilter.Active -> if (isGreek) "Ενεργές" else tr("Active")
                        CaseFilter.Closed -> if (isGreek) "Αρχειοθετημένες" else tr("Archived cases")
                    }
                    FilterChip(selected = filter == choice, onClick = { filter = choice }, label = { Text(label) })
                }
            }
        }
        if (cases.isNotEmpty() && shown.isEmpty()) item {
            Panel {
                Text(if (isGreek) "Δεν βρέθηκαν υποθέσεις με αυτά τα κριτήρια" else tr("No cases match these filters"),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = fonts.titleMedium)
                TextButton({ session.caseSearch.clearText(); filter = CaseFilter.All }) {
                    Text(if (isGreek) "Εμφάνιση όλων" else tr("Show all cases"))
                }
            }
        }
        items(shown, key = { it.id }) { record ->
            val procedure = catalog.procedureById(record.procedureId)?.takeIf {
                catalog.catalogVersion == record.catalogVersion && record.authorityId == it.authorityId
            }
            val authority = procedure?.let { catalog.authorityById(it.authorityId) }
            Surface(onClick = { onSelectCase(record) }, shape = MaterialTheme.shapes.large) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(record.state.display(isGreek), Modifier.weight(1f), style = fonts.labelLarge, color = colors.primary)
                        Icon(Icons.Outlined.ChevronRight, null)
                    }
                    if (options.showLabels && record.privateLabel.isNotBlank()) Text(record.privateLabel, style = fonts.titleLarge)
                    Text(procedure?.let { if (isGreek) it.titleEl else tr(it.titleEn) } ?: record.title, style = fonts.titleMedium)
                    if (procedure == null || authority == null) {
                        Text((if (isGreek) "Έκδοση καταλόγου " else tr("Catalog version ")) + record.catalogVersion,
                            style = fonts.bodySmall, color = colors.onSurfaceVariant)
                    } else if (procedure.hasAuthorityDestination) {
                        Text(if (isGreek) authority.nameEl else tr(authority.nameEn),
                            style = fonts.bodyMedium, color = colors.onSurfaceVariant)
                    }
                    val items = record.preparation
                    if (options.showProgress && items.isNotEmpty()) Text(
                        (if (isGreek) "Προετοιμασία" else tr("Preparation")) + " · " + items.count { it.collected } + " / " + items.size,
                        style = fonts.labelMedium, color = colors.primary)
                    Text(displayDate(record.updatedAtIso, isGreek) + "   ·   " +
                        (if (isGreek) "Συνημμένα" else tr("Attachments")) + "  " + record.evidence.size,
                        style = fonts.labelSmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun AuthoritiesTab(catalog: CatalogPackage, greek: Boolean, session: Session) {
    val filter = session.filter.text.toString()
    val lang = LocalLanguage.current
    val options = LocalOptions.current
    val entries = remember(catalog, lang, options.alphabetical) {
        directoryGroups(catalog.authorities, lang, options.alphabetical)
    }
    val shown = remember(filter, entries) { directoryMatches(entries, filter) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = pageInsets, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Heading(stringResource(R.string.directory_title))
            Spacer(Modifier.height(8.dp))
            SourceLibrary(catalog, greek)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(state = session.filter, modifier = Modifier.fillMaxWidth(),
                inputTransformation = InputTransformation.maxLengthReject(160), lineLimits = TextFieldLineLimits.SingleLine,
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                label = { Text(if (greek) "Αναζήτηση φορέα ή ιστοτόπου" else tr("Organisation or website")) },
                trailingIcon = if (filter.isEmpty()) null else {
                    { IconButton({ session.filter.clearText() }) { Icon(Icons.Outlined.Close, if (greek) "Εκκαθάριση αναζήτησης" else tr("Clear")) } }
                }, shape = MaterialTheme.shapes.medium)
            Text(if (greek) "Φορείς · ${shown.size}" else tr("Organisations · {0}", shown.size),
                Modifier.padding(top = 18.dp, bottom = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = fonts.labelMedium, color = colors.onSurfaceVariant)
        }
        if (shown.isEmpty()) item {
            Panel { DetailLine(Icons.Outlined.SearchOff, if (greek) "Δεν βρέθηκε φορέας" else tr("No matches"),
                if (greek) "Δοκιμάστε με τα αρχικά του φορέα ή με μέρος του ονόματός του." else tr("Try part of a name or a different word.")) }
        }
        items(shown, key = { it.first.id }) { (group, match) ->
            var open by rememberSaveable { mutableStateOf(false) }
            val multiple = group.links.size > 1
            val stateLabel = if (open) (if (greek) "Αναπτυγμένο" else tr("Expanded"))
                else if (greek) "Συμπτυγμένο" else tr("Collapsed")
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                Column {
                    Row(Modifier.fillMaxWidth().semantics { stateDescription = stateLabel }
                        .clickable(role = Role.Button) { open = !open }
                        .padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (!needsTextSpace) Token(if (match.id == "emergency_112") Icons.Outlined.Call else Icons.Outlined.AccountBalance)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(group.title, style = fonts.titleMedium)
                            val detail = if (!multiple) match.officialDomain
                                else if (greek) "Σύνδεσμοι · ${group.links.size}" else tr("Links · {0}", group.links.size)
                            Text(detail, style = fonts.bodySmall, color = colors.primary)
                            if (multiple && !open && filter.isNotBlank()) {
                                val name = if (greek) match.nameEl else tr(match.nameEn)
                                if (name != group.title) Text(name, style = fonts.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                        DisclosureArrow(open)
                    }
                    Disclosure(open) {
                        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            group.links.forEach { link ->
                                if (multiple) {
                                    HorizontalDivider()
                                    Text(if (greek) link.nameEl else tr(link.nameEn), style = fonts.titleSmall)
                                    Text(link.officialDomain, style = fonts.bodySmall, color = colors.primary)
                                }
                                DirectoryActions(link, greek)
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectoryActions(authority: AuthorityRecord, greek: Boolean) {
    val context = LocalContext.current
    val name = if (greek) authority.nameEl else tr(authority.nameEn)
    if (authority.requiresTaxisnet) Text(if (greek) "Σύνδεση με κωδικούς Taxisnet" else tr("Sign in with Taxisnet"))
    if (authority.allowsAnonymous) Text(if (greek) "Μπορείτε να κάνετε ανώνυμη αναφορά" else tr("You can report anonymously"))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton({ openVerifiedUrl(context, authority.officialUrl, authority) },
            modifier = Modifier.semantics { contentDescription = name }) {
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (greek) "Άνοιγμα ιστοσελίδας" else tr("Visit website"))
        }
        authority.hotline?.let { number -> TextButton({ openDialer(context, number) }) { Text(number) } }
    }
}

internal enum class SettingsSection(val title: Int, val icon: ImageVector) {
    Appearance(R.string.appearance, Icons.Outlined.Palette),
    Home(R.string.menu_home, Icons.Outlined.Widgets),
    Guides(R.string.menu_guides, Icons.AutoMirrored.Outlined.MenuBook),
    Downloads(R.string.menu_downloads, Icons.Outlined.Download),
    Assistant(R.string.menu_assistant, Icons.Outlined.AutoAwesome),
    Privacy(R.string.menu_privacy, Icons.Outlined.Lock),
    Support(R.string.menu_support, Icons.AutoMirrored.Outlined.HelpOutline),
    Storage(R.string.menu_storage, Icons.Outlined.Backup),
    About(R.string.menu_about, Icons.Outlined.Info)
}

@Composable
internal fun LanguagePreference(onChange: (String) -> Unit) {
    val gap = 12.dp
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(gap)) {
        // The selector gets its natural width first. Keep its accessible name
        // even when only the globe fits beside it.
        BoxWithConstraints(Modifier.weight(1f)) {
            val label = stringResource(R.string.language)
            val style = fonts.titleMedium
            val labelWidth = rememberTextMeasurer().measure(label, style, softWrap = false).size.width
            val space = constraints.maxWidth
            val showLabel = labelWidth <= space
            val iconWidth = with(LocalDensity.current) { tokenSize.roundToPx() + gap.roundToPx() }
            val showIcon = !showLabel || (!needsTextSpace && labelWidth + iconWidth <= space)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                if (showIcon) Token(Icons.Outlined.Language)
                if (showLabel) Text(label, modifier = Modifier.weight(1f), style = style)
            }
        }
        LanguageMenu(onChange, full = !needsTextSpace)
    }
}

@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = colors.surface) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), content = content)
    }
}

@Composable
internal fun SettingsTab(
    app: MyRightsApplication, catalog: CatalogPackage, isGreek: Boolean, isPro: Boolean,
    flagSecure: Boolean, onFlagSecureChanged: (Boolean) -> Unit, onLanguageChanged: (String) -> Unit, onOpenPro: () -> Unit,
    onCatalogUpdated: (CatalogPackage) -> Unit, onRestore: (List<CaseRecord>) -> Unit, onDeleteAllData: () -> Unit
) {
    val runtime = onDeviceAssistant
    val hasAssistant = runtime != null && (runtime.currentInventory().hasFiles ||
        remember(runtime, app) { runtime.supported(app).isNotEmpty() })
    var section by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    val sections = SettingsSection.entries.filter {
        when (it) {
            SettingsSection.Assistant -> hasAssistant
            SettingsSection.Downloads -> deliveryEnabled
            else -> true
        }
    }
    var tiles by rememberSaveable { mutableStateOf(false) }
    var report by rememberSaveable { mutableStateOf(false) }
    var privacy by rememberSaveable { mutableStateOf(false) }
    var showLicenses by rememberSaveable { mutableStateOf(false) }
    // Keep the exact snapshot for which the user opened the confirmation.
    var confirmErase by remember { mutableStateOf<(() -> Unit)?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(pageInsets),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings), style = fonts.headlineLarge,
                modifier = Modifier.padding(end = 8.dp).semantics { heading() })
            Button(onOpenPro, modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                if (isPro) {
                    Icon(Icons.Outlined.Check, if (isGreek) "Ενεργό" else tr("Unlocked"), Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (isGreek) "Δικαιώματα Pro" else "MyRightsGR Pro")
            }
        }
        SettingsGroup {
            LanguagePreference(onLanguageChanged)
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .toggleable(value = flagSecure, role = Role.Switch, onValueChange = onFlagSecureChanged),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!needsTextSpace) Token(Icons.Outlined.VisibilityOff)
                Text(if (isGreek) "Αποκλεισμός στιγμιοτύπων" else tr("Block screenshots"), Modifier.weight(1f), style = fonts.titleMedium)
                Switch(flagSecure, onCheckedChange = null)
            }
            if (app.settings.protectionNotSaved) {
                Text(if (isGreek) "Η αλλαγή δεν αποθηκεύτηκε. Τα στιγμιότυπα παραμένουν αποκλεισμένα για τώρα."
                    else tr("Screenshots are blocked for now. We couldn’t save this change for next time."),
                    color = colors.error)
                TextButton({ onFlagSecureChanged(true) }) { Text(if (isGreek) "Δοκιμάστε ξανά" else tr("Retry")) }
            } else if (!flagSecure) Text(
                if (isGreek) "Στα στιγμιότυπα μπορεί να φαίνονται προσωπικά στοιχεία."
                else tr("Screenshots may show personal details."),
                modifier = Modifier.padding(start = if (needsTextSpace) 0.dp else tokenSize + 12.dp, bottom = 4.dp),
                style = fonts.bodySmall, color = colors.onSurfaceVariant,
            )
        }
        SettingsGroup {
            sections.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = colors.outlineVariant)
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .clickable(role = Role.Button) { section = item }.padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (!needsTextSpace) Token(item.icon)
                    Text(stringResource(item.title), Modifier.weight(1f), style = fonts.titleMedium)
                    Icon(Icons.Outlined.ChevronRight, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
    section?.takeIf { it in sections }?.let { page ->
        PageDialog(stringResource(page.title), isGreek, { section = null }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(pageInsets),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (page) {
                    SettingsSection.Appearance, SettingsSection.Home, SettingsSection.Guides ->
                        Personalization(isGreek, page) { tiles = true }
                    SettingsSection.Downloads -> DownloadSettings { section = SettingsSection.Assistant }
                    SettingsSection.Assistant -> runtime?.let { AssistantSettings(it, isGreek) }
                    SettingsSection.Support -> Panel {
                        FilledTonalButton({ report = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.report_problem)) }
                        ReportOptionsButton(Modifier.fillMaxWidth())
                    }
                    SettingsSection.Privacy -> {
                        OutlinedButton({ privacy = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.privacy_title)) }
                        val options = LocalOptions.current
                        val set = LocalChange.current
                        Panel {
                            PreferenceSwitch(stringResource(R.string.voice_control), options.voice) { set { current -> current.copy(voice = it) } }
                            PreferenceSwitch(stringResource(R.string.clear_exit), options.clearChat) { set { current -> current.copy(clearChat = it) } }
                        }
                        CrashControls(app.crashConsent)
                        Panel {
                            Text(stringResource(R.string.report_android), style = fonts.titleMedium)
                            Text(stringResource(R.string.report_play))
                        }
                    }
                    SettingsSection.Storage -> {
                        Panel {
                            Text(if (isGreek) "Αντίγραφα ασφαλείας" else tr("Backups"), style = fonts.titleMedium)
                            Text(
                                if (isGreek) "Ο κωδικός που θα ορίσετε προστατεύει το αντίγραφο. Θα τον χρειαστείτε για την επαναφορά."
                                else tr("Choose a password to encrypt your backup. You’ll need it to restore your cases."),
                                style = fonts.bodyMedium,
                            )
                            BackupControls(app.vaultStore, isGreek, isPro, { section = null; onOpenPro() }, onRestore)
                        }
                        TextButton({ confirmErase = onDeleteAllData }, Modifier.fillMaxWidth(), colors = ButtonDefaults.textButtonColors(contentColor = colors.error)) {
                            Text(if (isGreek) "Διαγραφή δεδομένων από τη συσκευή" else tr("Erase data from this device"))
                        }
                    }
                    SettingsSection.About -> {
                        Panel {
                            Text(if (isGreek) "Πώς λειτουργεί η εφαρμογή" else tr("How the app works"), style = fonts.titleMedium)
                            Text(stringResource(R.string.disclaimer_short), style = fonts.bodyLarge)
                            HorizontalDivider(color = colors.outlineVariant)
                            Text(stringResource(R.string.ai_act_notice), style = fonts.bodyLarge)
                        }
                        Panel {
                            CatalogImport(app.catalogRepository, isGreek, onCatalogUpdated)
                            OutlinedButton({ showLicenses = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                shape = MaterialTheme.shapes.medium) {
                                Text(if (isGreek) "Άδειες λογισμικού" else tr("Software licenses"), Modifier.weight(1f))
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(20.dp))
                            }
                            val status = when (catalog.status) {
                                CatalogStatus.draft -> if (isGreek) "Σε αναμονή νομικού ελέγχου" else tr("Awaiting legal review")
                                CatalogStatus.reviewed -> if (isGreek) "Έχει ελεγχθεί" else tr("Reviewed")
                                CatalogStatus.published -> if (isGreek) "Δημοσιευμένος κατάλογος" else tr("Published directory")
                                CatalogStatus.suspended -> if (isGreek) "Σε αναστολή" else tr("Suspended")
                                CatalogStatus.retired -> if (isGreek) "Έχει αποσυρθεί" else tr("Withdrawn")
                            }
                            Text((if (isGreek) "Έκδοση " else tr("Version ")) + BuildConfig.VERSION_NAME + "\n" +
                                (if (isGreek) "Κατάλογος " else tr("Directory ")) + catalog.catalogVersion + " · " + status,
                                style = fonts.labelSmall, color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    if (tiles) TileEditor(isGreek) { tiles = false }
    if (report) ProblemReport(isGreek, catalog.catalogVersion) { report = false }
    if (privacy) PrivacyPolicy(isGreek) { privacy = false }
    if (showLicenses) LicenseReader(isGreek) { showLicenses = false }
    val erase = confirmErase
    if (erase != null) DecisionDialog(
        onDismissRequest = { confirmErase = null },
        title = { Text(if (isGreek) "Να διαγραφούν όλα τα δεδομένα;" else tr("Delete all app data?")) },
        text = { Text(if (isGreek) "Το Android θα κλείσει την εφαρμογή και θα διαγράψει οριστικά τις υποθέσεις, τα συνημμένα, τις υπενθυμίσεις και τις ρυθμίσεις σας. Θα αφαιρεθούν επίσης οι ενημερώσεις των οδηγών και το αντίγραφο του μοντέλου AI που τυχόν προσθέσατε. Τα αρχεία που αποθηκεύσατε αλλού και οι αγορές σας στο Google Play θα παραμείνουν."
            else tr("Android will close the app and permanently erase your cases, attachments, reminders and settings. This also removes guide updates and the app’s copy of any AI model you added. Files saved elsewhere and Google Play purchases are unaffected.")) },
        confirmButton = {
            Button({ confirmErase = null; erase() }, colors = ButtonDefaults.buttonColors(containerColor = colors.error)) {
                Text(if (isGreek) "Διαγραφή" else tr("Delete"))
            }
        },
        dismissButton = { TextButton({ confirmErase = null }) { Text(if (isGreek) "Άκυρο" else tr("Cancel")) } }
    )
}

@Composable
internal fun PrivacyPolicy(greek: Boolean, close: () -> Unit) {
    val topics = remember {
        listOf(
            R.string.privacy_device_title to R.string.privacy_device_body,
            R.string.voice_title to R.string.voice_intro,
            R.string.privacy_cases_title to R.string.privacy_cases_body,
            R.string.privacy_billing_title to R.string.privacy_billing_body,
            R.string.privacy_sharing_title to R.string.privacy_sharing_body,
            R.string.privacy_report_title to R.string.privacy_report_body,
            R.string.report_choices to R.string.report_count_info,
            R.string.crash_title to R.string.crash_body,
            R.string.report_android to R.string.report_play,
            R.string.privacy_erase_title to R.string.privacy_erase_body,
            R.string.privacy_authority_title to R.string.privacy_authority_body
        )
    }
    PageDialog(stringResource(R.string.privacy_title), greek, close) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pageInsets, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { Notice(stringResource(R.string.privacy_preview)) }
            items(topics, key = { it.first }) { (title, body) ->
                Panel {
                    Text(stringResource(title), Modifier.semantics { heading() }, style = fonts.titleMedium)
                    Text(stringResource(body), style = fonts.bodyLarge)
                    if (title == R.string.crash_title) {
                        Text(stringResource(R.string.crash_period))
                        if (!BuildConfig.CRASH_REPORTS_CONFIGURED) Text(stringResource(R.string.crash_offline))
                    }
                }
            }
        }
    }
}

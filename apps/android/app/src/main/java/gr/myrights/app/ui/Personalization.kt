package gr.myrights.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import gr.myrights.app.R
import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class DisplayOptions(
    val theme: Int = 0,
    val palette: Int = 0,
    val large: Boolean = false,
    val list: Boolean = false,
    val reduceMotion: Boolean = false,
    val icons: Boolean = true,
    val examples: Boolean = true,
    val showSearch: Boolean = true,
    val showChat: Boolean = true,
    val voice: Boolean = true,
    val clearChat: Boolean = false,
    val assistantEnabled: Boolean = true,
    val checkOnOpen: Boolean = false,
    val details: Boolean = false,
    val showLabels: Boolean = true,
    val showProgress: Boolean = true,
    val alphabetical: Boolean = false,
    val newest: Boolean = true,
    val shortcuts: List<String> = sectors.take(6).map { it.key }
) {
    fun resetAppearance() = DisplayOptions(
        voice = voice, clearChat = clearChat, assistantEnabled = assistantEnabled, checkOnOpen = checkOnOpen
    )

    fun clean() = copy(theme = theme.coerceIn(0, 2), palette = palette.coerceIn(0, 2),
        shortcuts = shortcuts.distinct().filter { key -> sectors.any { it.key == key } })

    fun move(key: String, delta: Int): DisplayOptions {
        val i = shortcuts.indexOf(key)
        if (i < 0 || i + delta !in shortcuts.indices) return this
        return copy(shortcuts = shortcuts.toMutableList().apply { add(i + delta, removeAt(i)) })
    }

    fun topics(matches: List<Sector>, all: Boolean): List<Sector> {
        val pinned = shortcuts.mapNotNull { key -> sectors.find { it.key == key } }
        return (matches + pinned + if (all) sectors else emptyList()).distinctBy { it.key }
    }

    companion object {
        private val codec = Json { ignoreUnknownKeys = true }
        fun read(raw: String?) = runCatching { codec.decodeFromString<DisplayOptions>(raw.orEmpty()).clean() }
            .getOrDefault(DisplayOptions())
        fun encode(value: DisplayOptions) = codec.encodeToString(value.clean())
    }
}

internal val LocalOptions = compositionLocalOf { DisplayOptions() }
internal val LocalChange = staticCompositionLocalOf<((DisplayOptions) -> DisplayOptions) -> Unit> { {} }
internal val LocalLanguage = compositionLocalOf { "el" }

private data class Language(val code: String, val flag: String, val name: String)
private val languages = listOf(
    Language("el","🇬🇷","Ελληνικά"), Language("en","🇬🇧","English"),
    Language("sq","🇦🇱","Shqip"), Language("ro","🇷🇴","Română"),
    Language("bg","🇧🇬","Български"), Language("sr","🇷🇸","Српски"),
    Language("tr","🇹🇷","Türkçe")
)

@Composable
internal fun LanguageMenu(change: (String) -> Unit, full: Boolean = false) {
    val code = LocalLanguage.current
    val current = languages.firstOrNull { it.code == code } ?: languages.first()
    var open by remember { mutableStateOf(false) }
    val description = stringResource(R.string.language) + " · " + current.name
    Box {
        FilledTonalButton({ open = true }, contentPadding = PaddingValues(horizontal = 10.dp),
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = description }) {
            Text(current.flag + " " + if (full) current.name else current.code.uppercase(), style = fonts.labelLarge)
            DisclosureArrow(open, Modifier.size(18.dp))
        }
        DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.large,
            properties = androidx.compose.ui.window.PopupProperties(focusable = true, securePolicy = screenPolicy()),
            containerColor = colors.surface, modifier = Modifier.widthIn(min = 214.dp, max = 260.dp)) {
            languages.forEach { entry ->
                val selected = entry.code == code
                DropdownMenuItem(
                    text = { Text(entry.name, style = fonts.titleSmall) },
                    leadingIcon = { Text(entry.flag, style = fonts.titleLarge) },
                    trailingIcon = { if (selected) Icon(Icons.Outlined.Check, null, tint = colors.primary) },
                    modifier = Modifier.background(if (selected) colors.secondaryContainer else Color.Transparent)
                        .semantics { this.selected = selected },
                    onClick = { open = false; if (!selected) change(entry.code) })
            }
        }
    }
}

@Composable
internal fun PreferenceSwitch(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
        .toggleable(on, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = fonts.bodyLarge)
        Switch(on, null)
    }
}

@Composable
private fun Options(title: Int, options: List<Int>, selected: Int, update: (Int) -> Unit) {
    Text(stringResource(title), style = fonts.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { index, id ->
            FilterChip(selected == index, { update(index) }, { Text(stringResource(id)) })
        }
    }
}

@Composable
internal fun Personalization(greek: Boolean, page: SettingsSection, editTiles: () -> Unit) {
    val o = LocalOptions.current
    val set = LocalChange.current
    var reset by remember { mutableStateOf(false) }
    if (page == SettingsSection.Appearance) Panel {
        Options(R.string.theme, listOf(R.string.system_ui, R.string.light_ui, R.string.dark_ui), o.theme) { set { current -> current.copy(theme = it) } }
        Options(R.string.palette, listOf(R.string.teal, R.string.blue, R.string.plum), o.palette) { set { current -> current.copy(palette = it) } }
        PreferenceSwitch(stringResource(R.string.large_text), o.large) { set { current -> current.copy(large = it) } }
        PreferenceSwitch(stringResource(R.string.less_motion), o.reduceMotion) { set { current -> current.copy(reduceMotion = it) } }
    }
    if (page == SettingsSection.Home) Panel {
        FilledTonalButton(editTiles, Modifier.fillMaxWidth()) { Text(stringResource(R.string.choose_tiles)) }
        PreferenceSwitch(stringResource(R.string.list_layout), o.list) { set { current -> current.copy(list = it) } }
        PreferenceSwitch(if (greek) "Εικονίδια κατηγοριών" else tr("Topic icons"), o.icons) { set { current -> current.copy(icons = it) } }
        PreferenceSwitch(if (greek) "Πεδίο αναζήτησης" else tr("Search box"), o.showSearch) { set { current -> current.copy(showSearch = it) } }
        if (o.showSearch) PreferenceSwitch(if (greek) "Παράδειγμα στο πεδίο αναζήτησης" else tr("Example in search box"), o.examples) { set { current -> current.copy(examples = it) } }
        PreferenceSwitch(stringResource(R.string.ask), o.showChat) { set { current -> current.copy(showChat = it) } }
    }
    if (page == SettingsSection.Guides) Panel {
        PreferenceSwitch(if (greek) "Αυτόματη εμφάνιση εγγράφων και πηγών" else tr("Expand documents and sources"), o.details) { set { current -> current.copy(details = it) } }
        PreferenceSwitch(if (greek) "Αλφαβητική ταξινόμηση φορέων" else tr("Sort directory by name"), o.alphabetical) { set { current -> current.copy(alphabetical = it) } }
        PreferenceSwitch(if (greek) "Πρώτα οι πρόσφατα ενημερωμένες υποθέσεις" else tr("Most recently updated first"), o.newest) { set { current -> current.copy(newest = it) } }
        PreferenceSwitch(if (greek) "Εμφάνιση τίτλων στη λίστα υποθέσεων" else tr("Show private case names in list"), o.showLabels) { set { current -> current.copy(showLabels = it) } }
        PreferenceSwitch(if (greek) "Πρόοδος συγκέντρωσης εγγράφων" else tr("Show checklist progress"), o.showProgress) { set { current -> current.copy(showProgress = it) } }
    }
    TextButton({ reset = true }) { Text(stringResource(R.string.reset_ui)) }
    if (reset) DecisionDialog(onDismissRequest = { reset = false },
        title = { Text(stringResource(R.string.reset_ui)) },
        text = { Text(if (greek) "Θα επανέλθουν οι αρχικές ρυθμίσεις εμφάνισης, διάταξης και κατηγοριών. Η γλώσσα και οι υποθέσεις σας δεν θα αλλάξουν."
            else tr("Reset colours, layout and favourite topics? Your language and cases will stay as they are.")) },
        confirmButton = { TextButton({ set { it.resetAppearance() }; reset = false }) { Text(if (greek) "Επαναφορά" else tr("Reset")) } },
        dismissButton = { TextButton({ reset = false }) { Text(if (greek) "Άκυρο" else tr("Cancel")) } })
}

@Composable
internal fun TileEditor(greek: Boolean, dismiss: () -> Unit) {
    val o = LocalOptions.current
    val set = LocalChange.current
    val sorted = o.topics(emptyList(), true)
    PageDialog(stringResource(R.string.choose_tiles), greek, dismiss) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = pageInsets, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text(if (greek) "Επιλέξτε ποιες κατηγορίες θα εμφανίζονται στην αρχική οθόνη και με ποια σειρά. Οι υπόλοιπες παραμένουν διαθέσιμες στην αναζήτηση και στην ενότητα «Όλες οι κατηγορίες»."
                    else tr("Pick the topics you want on Home. You can still find the rest in All topics and search."))
                TextButton({ set { it.copy(shortcuts = DisplayOptions().shortcuts) } }) {
                    Text(if (greek) "Επαναφορά προεπιλεγμένων κατηγοριών" else tr("Restore default topics"))
                }
            }
            itemsIndexed(sorted, key = { _, sector -> sector.key }) { index, sector ->
                val shown = sector.key in o.shortcuts
                val name = sector.localized()
                Surface(Modifier.fillMaxWidth().then(if (o.reduceMotion) Modifier else Modifier.animateItem()), shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(shown, role = Role.Checkbox) {
                            set { current -> current.copy(shortcuts = if (it) current.shortcuts + sector.key else current.shortcuts - sector.key) }
                        }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(shown, null)
                            Text(name, Modifier.padding(start = 8.dp).weight(1f, fill = false), style = fonts.titleSmall)
                        }
                        if (shown) Row(Modifier.align(Alignment.End)) {
                            IconButton({ set { it.move(sector.key, -1) } }, enabled = index > 0) {
                                Icon(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.move_up) + " · " + name)
                            }
                            IconButton({ set { it.move(sector.key, 1) } }, enabled = index < o.shortcuts.lastIndex) {
                                Icon(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.move_down) + " · " + name)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Sector.localized(): String = stringResource(when (key) {
    "consumer" -> R.string.topic_consumer
    "courier" -> R.string.topic_courier
    "telecom" -> R.string.topic_telecom
    "energy" -> R.string.topic_energy
    "banking" -> R.string.topic_banking
    "labour" -> R.string.topic_labour
    "water" -> R.string.topic_water
    "privacy" -> R.string.topic_privacy
    "insurance" -> R.string.topic_insurance
    "flight" -> R.string.topic_flight
    "public_admin" -> R.string.topic_public_admin
    "tax" -> R.string.topic_tax
    "social_security" -> R.string.topic_social_security
    "food_health" -> R.string.topic_food_health
    "property_environment" -> R.string.topic_property_environment
    "fraud_criminal" -> R.string.topic_fraud_criminal
    "ferry" -> R.string.topic_ferry
    "rail" -> R.string.topic_rail
    "bus" -> R.string.topic_bus
    "tour" -> R.string.topic_tour
    "lease" -> R.string.topic_lease
    "health" -> R.string.topic_health
    "terms" -> R.string.topic_terms
    "geo" -> R.string.topic_geo
    "debt" -> R.string.topic_debt
    "bank_supervision" -> R.string.topic_bank_supervision
    else -> R.string.topics
})

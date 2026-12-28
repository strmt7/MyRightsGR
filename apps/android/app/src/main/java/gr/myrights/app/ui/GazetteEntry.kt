package gr.myrights.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import gr.myrights.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val shortDate = DateTimeFormatter.ofPattern("dd/MM/uuuu", java.util.Locale.ROOT)
private fun LocalDate.short() = format(shortDate)

internal sealed interface GazetteState {
    data object Disabled : GazetteState
    data object Loading : GazetteState
    data object Failed : GazetteState
    data class Ready(val index: Gazette) : GazetteState
}

private object Publications {
    @Volatile private var loaded: GazetteState.Ready? = null

    @Synchronized
    fun load(assets: android.content.res.AssetManager): GazetteState.Ready =
        loaded ?: GazetteState.Ready(assets.open("gazette.mrg").use(Gazette::read)).also { loaded = it }
}

@Composable
internal fun rememberGazette(): GazetteState {
    if (!BuildConfig.PRIVATE_GAZETTE) return GazetteState.Disabled
    val assets = LocalContext.current.applicationContext.assets
    return produceState<GazetteState>(GazetteState.Loading, assets) {
        value = withContext(Dispatchers.IO) {
            try {
                Publications.load(assets)
            } catch (_: java.io.IOException) {
                GazetteState.Failed
            } catch (_: IllegalArgumentException) {
                GazetteState.Failed
            } catch (_: java.time.DateTimeException) {
                GazetteState.Failed
            }
        }
    }.value
}

@Composable
internal fun GazetteStatus(state: GazetteState, greek: Boolean) {
    when (state) {
        GazetteState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
        GazetteState.Failed -> Text(if (greek) "Δεν ήταν δυνατό το άνοιγμα του ευρετηρίου νόμων."
            else tr("The law index couldn’t be opened."), color = colors.error)
        else -> Unit
    }
}

@Composable
internal fun GazetteScope(index: Gazette, greek: Boolean) {
    val first = index.firstCitation
    val last = index.lastCitation
    Text(if (greek) "Από τον ν. $first έως τον ν. $last. Δημοσιεύσεις έως και τις ${index.cutoff.short()}."
        else tr("Laws {0} to {1}, published on or before {2}.", first, last, index.cutoff.short()),
        style = fonts.bodySmall, color = colors.onSurfaceVariant)
}

@Composable
internal fun GazetteEntry(law: GazetteLaw, greek: Boolean, showDetails: Boolean) {
    var expanded by remember(law, showDetails) { mutableStateOf(false) }
    val title = if (greek) "Νόμος ${law.citation}" else tr("Law {0}", law.citation)
    val separator = if (needsTextSpace) "\n" else " · "
    val issue = if (greek) "ΦΕΚ Α΄ ${law.issue}" else tr("Government Gazette A {0}", law.issue)
    if (showDetails) {
        Text(title, style = fonts.titleMedium)
    } else {
        TextButton({ expanded = !expanded }, Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics {
            stateDescription = if (expanded) (if (greek) "Αναπτυγμένο" else tr("Expanded"))
                else (if (greek) "Συμπτυγμένο" else tr("Collapsed"))
        }) {
            Column(Modifier.weight(1f)) {
                Text(title, style = fonts.titleMedium)
                Text("$issue$separator${law.published.short()}", style = fonts.bodyMedium, color = colors.onSurfaceVariant)
            }
            DisclosureArrow(expanded)
        }
    }
    Disclosure(showDetails || expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showDetails) Text("$issue$separator${law.published.short()}", style = fonts.bodyMedium)
            Text(if (greek) "PDF · Σελίδα ${law.page} από\u00a0${law.pages}"
                else tr("PDF · Page {0} of {1}", law.page, law.pages), style = fonts.labelLarge, color = colors.primary)
            Text(if (greek) "Το ΦΕΚ περιέχει το αρχικό κείμενο του νόμου. Ενδέχεται να έχουν γίνει αλλαγές από τότε."
                else tr("The original Greek text may have been amended since publication."),
                style = fonts.bodySmall, color = colors.onSurfaceVariant)
            GazetteLink(law, greek)
        }
    }
}

@Composable
internal fun GazetteCitations(result: CitationResult, greek: Boolean) {
    val state = if (result.laws.isEmpty()) GazetteState.Disabled else rememberGazette()
    GazetteStatus(state, greek)
    val index = (state as? GazetteState.Ready)?.index
    for (number in result.laws) {
        index?.find(number)?.let {
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            GazetteEntry(it, greek, showDetails = true)
        }
    }
    for (number in result.missing) {
        if (number in result.laws && (state == GazetteState.Loading || index?.find(number) != null)) continue
        Text(number + " · " + if (greek) "Δεν βρέθηκε στη βιβλιοθήκη" else tr("No matches"),
            style = fonts.bodyMedium)
    }
}

package gr.myrights.app.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import gr.myrights.app.MyRightsApplication
import gr.myrights.domain.CatalogPackage
import gr.myrights.domain.ProcedureRecord

@Composable
internal fun References(procedure: ProcedureRecord, catalog: CatalogPackage, greek: Boolean) {
    Text(if (greek) "Πηγές" else "Sources", style = fonts.titleSmall)
    Text(procedure.id + " · v" + catalog.catalogVersion, style = fonts.labelSmall, color = colors.onSurfaceVariant)
    for (id in procedure.sourceIds) catalog.sourceById(id)?.let { source ->
        HorizontalDivider()
        Text(if (greek) source.titleEl else source.titleEn, style = fonts.titleSmall)
        Text(source.legalReference, style = fonts.bodySmall, color = colors.onSurfaceVariant)
        Text(id + " · " + (if (greek) "Ανάκτηση " else "Retrieved ") + source.retrievedAt,
            style = fonts.labelSmall, color = colors.onSurfaceVariant)
        ReferenceLink(id, catalog, greek)
    }
}

@Composable
internal fun ReferenceLink(id: String, catalog: CatalogPackage, greek: Boolean) {
    val context = LocalContext.current
    val repository = (context.applicationContext as MyRightsApplication).catalogRepository
    catalog.sourceById(id)?.let { source ->
        val url = remember(repository, source) { repository.readingLink(source) }
        if (url != null) {
            FilledTonalButton(onClick = {
                // A fixed reference link only. No case, query, attachment or recipient.
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toASCIIString().toUri())) }
                    .onFailure {
                        Toast.makeText(context, if (greek) "Η πηγή δεν άνοιξε" else "Could not open source",
                            Toast.LENGTH_SHORT).show()
                    }
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(url.host, Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Outlined.OpenInNew,
                    if (greek) "Άνοιγμα εξωτερικής πηγής" else "Open external source", Modifier.size(18.dp))
            }
        } else {
            Text(if (greek) "Ο σύνδεσμος δεν είναι διαθέσιμος σε αυτή την έκδοση."
                else "This link is unavailable in this version.", style = fonts.bodySmall)
        }
    }
}

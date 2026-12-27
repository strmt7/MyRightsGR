package gr.myrights.app.ui

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import gr.myrights.app.BuildConfig
import gr.myrights.app.data.CatalogRepository
import gr.myrights.app.data.CatalogVerifier
import gr.myrights.domain.CatalogPackage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
internal fun CatalogImport(repository: CatalogRepository, greek: Boolean, installed: (CatalogPackage) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val files = result.data?.clipData
        if (result.resultCode == Activity.RESULT_OK && files != null && files.itemCount == 2) {
            busy = true
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    runCatching {
                        val parts = (0..1).map { index ->
                            requireNotNull(context.contentResolver.openInputStream(files.getItemAt(index).uri)).use { input ->
                                val buffer = ByteArray(8192)
                                val out = ByteArrayOutputStream()
                                while (true) {
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    require(count > 0 && out.size() + count <= CatalogVerifier.MAX_CATALOG)
                                    out.write(buffer, 0, count)
                                }
                                out.toByteArray()
                            }
                        }
                        val meta = parts.single { bytes ->
                            bytes.size <= CatalogVerifier.MAX_MANIFEST && runCatching {
                                CatalogVerifier.json.decodeFromString<gr.myrights.domain.CatalogManifest>(bytes.decodeToString())
                            }.isSuccess
                        }
                        repository.importSignedCatalog(parts.single { it !== meta }, meta, BuildConfig.VERSION_CODE).getOrThrow()
                    }
                }
                busy = false
                imported.onSuccess(installed).onFailure {
                    Toast.makeText(context, if (greek) "Ο κατάλογος δεν ενημερώθηκε. Ελέγξτε τα αρχεία και δοκιμάστε ξανά." else tr("Couldn’t update the directory. Check both files and try again."), Toast.LENGTH_LONG).show()
                }
            }
        } else if (result.resultCode == Activity.RESULT_OK) {
            Toast.makeText(context, "catalog.json + catalog_manifest.json", Toast.LENGTH_LONG).show()
        }
    }
    if (!repository.canImport) {
        Text(if (greek) "Ο κατάλογος περιλαμβάνεται στην εφαρμογή. Αυτή η έκδοση δεν δέχεται ενημερώσεις από αρχείο."
            else tr("The directory is built into this version of the app. You can’t update it from a file yet."))
    } else {
        OutlinedButton(enabled = !busy, onClick = {
            picker.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                type = "application/json"
            })
        }) { Text(if (greek) "Επιλογή καταλόγου και αρχείου υπογραφής" else tr("Choose the directory and its signature file")) }
    }
}

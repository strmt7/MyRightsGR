package gr.myrights.app.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.compose.runtime.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.android.play.core.assetpacks.AssetPackManager
import com.google.android.play.core.assetpacks.AssetPackManagerFactory
import com.google.android.play.core.splitcompat.SplitCompat
import com.google.android.play.core.splitinstall.SplitInstallManagerFactory
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val deliveryEnabled = true
internal const val ENGINE = "conversation"
private const val ENTRY_POINT = "gr.myrights.conversation.LiteRtEngine"

internal var engineAvailable by mutableStateOf(false)
    private set

internal fun installDelivery(app: Application) {
    // SplitCompat must attach before an activity accesses split code or resources.
    try {
        SplitCompat.install(app)
    } catch (_: RuntimeException) {
        // Keep the base guides usable if Play is unavailable.
    }
}

// An installed split can be used from the application context before the first activity.
internal fun restoreDelivery(app: Application) {
    refreshEngine(app)
}

internal fun attachDelivery(activity: Activity) {
    try {
        SplitCompat.installActivity(activity)
    } catch (_: RuntimeException) {
        // Availability is checked against the installed feature below.
    }
    refreshEngine(activity.applicationContext)
}

internal fun refreshEngine(context: Context): Boolean {
    engineAvailable = try {
        ENGINE in SplitInstallManagerFactory.create(context).installedModules &&
            ConversationEngine::class.java.isAssignableFrom(Class.forName(ENTRY_POINT, false, context.classLoader))
    } catch (_: Exception) {
        false
    } catch (_: LinkageError) {
        false
    }
    return engineAvailable
}

internal fun newConversationEngine(context: Context): ConversationEngine {
    check(engineAvailable)
    return Class.forName(ENTRY_POINT, true, context.classLoader)
        .asSubclass(ConversationEngine::class.java).getDeclaredConstructor().newInstance()
}

internal fun Context.playItems(): List<PlayItem> {
    if (assets.list("")?.contains("delivery.json") != true) return emptyList()
    return assets.open("delivery.json").use { PlayIndex.read(it).content }
}

internal fun AssetPackManager.openPart(part: PlayPart): InputStream {
    val directory = getPackLocation(part.pack)?.assetsPath() ?: throw IOException("Pack unavailable")
    val file = File(directory, part.pack + ".bin")
    if (!file.isFile || file.length() != part.bytes) throw IOException("Unexpected asset")
    return file.inputStream().buffered()
}

internal fun AssetPackManager.readGazette(item: PlayItem): Gazette {
    require(item.id == "laws")
    return PlayParts(item.parts, ::openPart).use(Gazette::read)
}

internal var publicationRevision by mutableLongStateOf(0L)

@Composable
internal fun rememberPlayGazette(): GazetteState {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val current = publicationRevision
    var reload by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(context) {
        reload++
        onPauseOrDispose { }
    }
    return key(current, reload) {
        produceState<GazetteState>(GazetteState.Loading, context) {
            value = withContext(Dispatchers.IO) {
                try {
                    val item = context.playItems().singleOrNull { it.id == "laws" }
                        ?: return@withContext GazetteState.Disabled
                    val manager = AssetPackManagerFactory.getInstance(context)
                    if (manager.getPackLocation(item.parts.single().pack) == null) GazetteState.Disabled
                    else GazetteState.Ready(manager.readGazette(item))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    GazetteState.Failed
                }
            }
        }.value
    }
}

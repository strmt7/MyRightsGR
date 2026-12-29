package gr.myrights.app.ui

import android.app.Application
import android.os.StatFs
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.google.android.gms.tasks.Task
import com.google.android.play.core.assetpacks.*
import com.google.android.play.core.assetpacks.model.AssetPackErrorCode as PackError
import com.google.android.play.core.assetpacks.model.AssetPackStatus as Pack
import com.google.android.play.core.splitinstall.*
import com.google.android.play.core.splitinstall.model.SplitInstallErrorCode as SplitError
import com.google.android.play.core.splitinstall.model.SplitInstallSessionStatus as Split
import gr.myrights.app.R
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.*

private suspend fun <T> Task<T>.resultOrThrow(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (task.isSuccessful) continuation.resume(task.result)
        else continuation.resumeWithException(task.exception ?: IllegalStateException("Play task stopped"))
    }
}

private fun assetProblem(code: Int): Int = when (code) {
    PackError.INSUFFICIENT_STORAGE -> R.string.delivery_space
    PackError.NETWORK_ERROR -> R.string.delivery_network
    PackError.APP_UNAVAILABLE, PackError.PACK_UNAVAILABLE, PackError.API_NOT_AVAILABLE,
    PackError.ACCESS_DENIED, PackError.APP_NOT_OWNED, PackError.UNRECOGNIZED_INSTALLATION ->
        R.string.delivery_unavailable
    else -> R.string.delivery_failure
}

private fun moduleProblem(code: Int): Int = when (code) {
    SplitError.INSUFFICIENT_STORAGE -> R.string.delivery_space
    SplitError.NETWORK_ERROR -> R.string.delivery_network
    SplitError.MODULE_UNAVAILABLE, SplitError.API_NOT_AVAILABLE, SplitError.ACCESS_DENIED,
    SplitError.APP_NOT_OWNED, SplitError.PLAY_STORE_NOT_FOUND -> R.string.delivery_unavailable
    else -> R.string.delivery_failure
}

/** One user request at a time. This owner survives rotation and never holds the activity.
 * Opening the menu can reconcile existing downloads. Only request() may start one.
 */
internal class PlayDownloads(private val app: Application, private val saved: SavedStateHandle) :
    AndroidViewModel(app) {
    private val modules by lazy { SplitInstallManagerFactory.create(app) }
    private val packs by lazy { AssetPackManagerFactory.getInstance(app) }
    private val featureListener = SplitInstallStateUpdatedListener { onFeature(it) }
    private val dataListener = AssetPackStateUpdateListener { onPart(it) }
    val supported = LocalModels.supported(app)
    var items by mutableStateOf<List<PlayItem>>(emptyList())
        private set
    var fetched by mutableStateOf(emptySet<String>())
        private set
    var removable by mutableStateOf(emptySet<String>())
        private set
    var active by mutableStateOf<String?>(null)
        private set
    var progress by mutableStateOf(DownloadProgress(DeliveryPhase.Queued))
        private set
    var notice by mutableIntStateOf(0)
        private set
    var loaded by mutableStateOf(false)
        private set
    private var generation = 0L
    private var session = 0
    private var approval: SplitInstallSessionState? = null
    private var tracker: PackProgress? = null
    private var activation: Job? = null
    private var stopping = false
    private var awaitingFetch = false
    private var interrupted = false
    private var alreadyRestored = false
    private var closed = false
    private var refreshJob: Job? = null

    private var listening: String? = null
    private var confirmation: Long? = null

    private fun listen(id: String) {
        if (listening == id) return
        check(listening == null)
        if (id == ENGINE) modules.registerListener(featureListener) else packs.registerListener(dataListener)
        listening = id
    }

    private fun stopListening() {
        val id = listening ?: return
        listening = null
        if (id == ENGINE) modules.unregisterListener(featureListener) else packs.unregisterListener(dataListener)
    }

    override fun onCleared() {
        closed = true
        generation++
        stopListening()
    }

    private fun begin(id: String) {
        generation++
        active = id
        saved["delivery"] = id
        awaitingFetch = false
        interrupted = false
        notice = 0
        progress = DownloadProgress(DeliveryPhase.Queued)
        stopping = false
        session = 0
        approval = null
        tracker = items.singleOrNull { it.id == id }?.let { PackProgress(it.names) }
    }

    private fun finish(message: Int = 0) {
        generation++
        stopListening()
        active = null
        saved.remove<String>("delivery")
        awaitingFetch = false
        notice = message
        tracker = null
        approval = null
        activation = null
        stopping = false
        session = 0
    }

    private suspend fun present(item: PlayItem) = withContext(Dispatchers.IO) {
        item.names.all { packs.getPackLocation(it)?.assetsPath() != null }
    }

    private suspend fun verifiedIndex(item: PlayItem): Boolean = withContext(Dispatchers.IO) {
        try {
            packs.readGazette(item)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    fun refresh() {
        if (closed || refreshJob?.isActive == true || activation != null ||
            active != null && progress.phase == DeliveryPhase.Removing) return
        var ticket = generation
        refreshJob = viewModelScope.launch {
            try {
                refreshEngine(app)
                val available = withContext(Dispatchers.IO) { app.playItems() }
                val stored = withContext(Dispatchers.IO) {
                    storedPacks(available) { packs.getPackLocation(it) != null }
                }
                val here = stored.complete.toMutableSet()
                val damaged = available.singleOrNull { it.id == "laws" && it.id in here && !verifiedIndex(it) }
                if (ticket != generation) return@launch
                if (damaged != null && active == null) {
                    here -= damaged.id
                    notice = R.string.delivery_invalid
                }
                items = available
                fetched = here
                removable = stored.removable
                loaded = true
                // Restore an in-flight session after process death. Never restart a
                // cancelled request or replace a local model on an unsolicited event.
                if (!alreadyRestored) {
                    alreadyRestored = true
                    val pending = saved.remove<String>("delivery")
                    if (pending == ENGINE && !engineAvailable ||
                        pending != null && pending !in here && available.any { it.id == pending }) {
                        begin(checkNotNull(pending))
                        interrupted = true
                        ticket = generation
                    }
                }
                // Do not query Play about downloadable content just because
                // someone opens Settings. Check only a previously requested item.
                val requested = active ?: return@launch
                if (awaitingFetch || stopping) return@launch
                listen(requested)
                if (requested == ENGINE) {
                    val running = try {
                        if (session != 0) modules.getSessionState(session).resultOrThrow()
                        else modules.sessionStates.resultOrThrow().firstOrNull {
                            ENGINE in it.moduleNames() && !it.hasTerminalStatus()
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) { null }
                    if (ticket != generation) return@launch
                    if (running != null) {
                        session = running.sessionId()
                        if (stopping) cancelModule(session, ticket) else onFeature(running)
                        return@launch
                    }
                    if (engineAvailable) finish()
                    else finish(if (stopping) R.string.delivery_stop_failed else R.string.delivery_failure)
                    return@launch
                }
                val current = available.singleOrNull { it.id == active } ?: return@launch
                val names = current.names
                val known = try {
                    packs.getPackStates(names).resultOrThrow().packStates().values
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (ticket == generation && interrupted) finish(R.string.delivery_failure)
                    return@launch
                }
                if (ticket != generation) return@launch
                if (interrupted && (known.isEmpty() || known.any {
                    it.status() == Pack.UNKNOWN || it.status() == Pack.NOT_INSTALLED
                })) return@launch finish(R.string.delivery_failure)
                known.forEach(::onPart)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (generation == ticket) {
                    if (interrupted && active != null) finish(R.string.delivery_unavailable)
                    else notice = R.string.delivery_unavailable
                }
            }
        }
    }

    fun request(id: String) {
        if (closed || !loaded || active != null) return
        val item = items.singleOrNull { it.id == id }
        if (id == ENGINE) {
            if (engineAvailable || supported.isEmpty()) return
        } else if (item == null || item.model != null && (!engineAvailable || item.model !in supported)) return
        begin(id)
        awaitingFetch = true
        val ticket = generation
        viewModelScope.launch {
            try {
                if (item == null) {
                    val request = SplitInstallRequest.newBuilder().addModule(ENGINE).build()
                    listen(id)
                    val number = modules.startInstall(request).resultOrThrow()
                    if (ticket != generation) return@launch
                    awaitingFetch = false
                    session = number
                    if (number == 0) {
                        finish(if (refreshEngine(app)) 0 else R.string.delivery_unavailable)
                    } else if (stopping) {
                        cancelModule(number, ticket)
                    } else {
                        onFeature(modules.getSessionState(number).resultOrThrow())
                    }
                } else {
                    var cached = present(item)
                    if (cached && item.model == null && !verifiedIndex(item)) {
                        if (!discard(item)) return@launch finish(R.string.delivery_cleanup)
                        publicationRevision++
                        cached = false
                    }
                    val available = withContext(Dispatchers.IO) { StatFs(app.noBackupFilesDir.path).availableBytes }
                    if (ticket != generation) return@launch
                    if (stopping) return@launch finish(R.string.delivery_cancelled)
                    if (available < item.roomNeeded() - (if (cached) item.bytes else 0)) {
                        return@launch finish(R.string.delivery_space)
                    }
                    if (cached) {
                        awaitingFetch = false
                        return@launch activate(item)
                    }
                    listen(id)
                    val initial = packs.fetch(item.names).resultOrThrow()
                    if (generation == ticket) {
                        awaitingFetch = false
                        if (stopping) stopPacks(item) else initial.packStates().values.forEach(::onPart)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (ticket == generation && activation == null) finish(when (failure) {
                    is SplitInstallException -> moduleProblem(failure.errorCode)
                    is AssetPackException -> assetProblem(failure.errorCode)
                    else -> R.string.delivery_failure
                })
            }
        }
    }

    private fun onFeature(state: SplitInstallSessionState) {
        if (closed || active != ENGINE || ENGINE !in state.moduleNames() ||
            session != 0 && state.sessionId() != session) return
        session = state.sessionId()
        when (state.status()) {
            Split.INSTALLED -> {
                installDelivery(app)
                finish(if (refreshEngine(app)) 0 else R.string.delivery_unavailable)
            }
            Split.CANCELED -> finish(R.string.delivery_cancelled)
            Split.FAILED -> finish(moduleProblem(state.errorCode()))
            else -> {
                if (stopping) return
                approval = state.takeIf { it.status() == Split.REQUIRES_USER_CONFIRMATION }
                progress = DownloadProgress(splitPhase(state.status()), state.bytesDownloaded(), state.totalBytesToDownload())
            }
        }
    }

    private fun onPart(state: AssetPackState) {
        if (closed || activation != null) return
        val current = items.singleOrNull { it.id == active && state.name() in it.names } ?: return
        val download = tracker ?: return
        when (state.status()) {
            Pack.CANCELED, Pack.FAILED -> {
                finish(if (state.status() == Pack.CANCELED) R.string.delivery_cancelled else assetProblem(state.errorCode()))
                try { packs.cancel(current.names) } catch (_: RuntimeException) { /* Already stopped. */ }
                refresh()
            }
            else -> {
                if (stopping) return
                download.record(state.name(), PartProgress(state.status(), state.bytesDownloaded(), state.totalBytesToDownload()))
                progress = download.current()
                if (download.complete) {
                    // A detached user decision cannot authorize replacement after process death.
                    if (interrupted && current.model != null) {
                        fetched += current.id
                        removable += current.id
                        finish()
                    } else activate(current)
                }
            }
        }
    }

    private suspend fun discard(item: PlayItem): Boolean {
        var complete = true
        for (name in item.names) {
            try {
                packs.removePack(name).resultOrThrow()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                complete = false
            }
        }
        return complete && withContext(Dispatchers.IO) {
            try { item.names.none { packs.getPackLocation(it) != null } }
            catch (_: RuntimeException) { false }
        }
    }

    private fun activate(item: PlayItem) {
        if (closed || stopping || activation != null || active != item.id) return
        val ticket = generation
        progress = DownloadProgress(DeliveryPhase.Installing)
        awaitingFetch = false
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            var message = 0
            try {
                check(present(item))
                val tier = item.model
                if (tier == null) {
                    withContext(Dispatchers.IO) { packs.readGazette(item) }
                    fetched += item.id
                    removable += item.id
                    publicationRevision++
                } else {
                    val installed = LocalModels.installFrom(app, tier) { PlayParts(item.parts, packs::openPart) }
                    if (installed != tier) {
                        message = if (StatFs(app.noBackupFilesDir.path).availableBytes < item.roomNeeded() - item.bytes)
                            R.string.delivery_space else R.string.delivery_invalid
                    }
                    // Release the raw parts only after the importer closed its streams.
                    progress = DownloadProgress(DeliveryPhase.Removing)
                    if (discard(item)) {
                        fetched -= item.id
                        removable -= item.id
                    } else message = R.string.delivery_cleanup
                }
            } catch (cancelled: CancellationException) {
                message = R.string.delivery_cancelled
                throw cancelled
            } catch (_: Exception) {
                message = R.string.delivery_invalid
                if (discard(item)) fetched -= item.id
                if (item.model == null) publicationRevision++
            } finally {
                if (generation == ticket) {
                    finish(message)
                    if (message != 0) refresh()
                }
            }
        }
        activation = job
        job.start()
    }

    fun remove(item: PlayItem) {
        if (active != null || item !in items || closed) return
        begin(item.id)
        saved.remove<String>("delivery")
        progress = DownloadProgress(DeliveryPhase.Removing)
        tracker = null
        viewModelScope.launch {
            if (discard(item)) {
                fetched -= item.id
                removable -= item.id
                finish()
            } else {
                finish(R.string.delivery_cleanup)
                refresh()
            }
            if (item.model == null) publicationRevision++
        }
    }

    fun confirm(launcher: ActivityResultLauncher<IntentSenderRequest>) {
        if (active == null || !progress.canConfirm || closed || confirmation != null) return
        confirmation = generation
        val shown = try {
            if (active == ENGINE) approval?.let { modules.startConfirmationDialogForResult(it, launcher) } == true
            else packs.showConfirmationDialog(launcher)
        } catch (_: Exception) { false }
        if (!shown) {
            confirmation = null
            notice = R.string.delivery_failure
            refresh()
        }
    }

    fun confirmationResult(accepted: Boolean) {
        val ticket = confirmation
        confirmation = null
        if (closed || active == null || ticket != generation) return
        if (!accepted && progress.canConfirm) cancel() else refresh()
    }

    fun cancel() {
        val id = active ?: return
        if (closed || stopping || !progress.canCancel) return
        stopping = true
        saved.remove<String>("delivery")
        progress = DownloadProgress(DeliveryPhase.Cancelling)
        val job = activation
        if (job != null) {
            job.cancel()
        } else if (awaitingFetch) {
            // Wait until Play returns the session or acknowledges the request.
            return
        } else if (id == ENGINE) {
            if (session != 0) cancelModule(session, generation)
        } else {
            stopPacks(items.single { it.id == id })
        }
    }

    private fun cancelModule(number: Int, ticket: Long) {
        viewModelScope.launch {
            try {
                modules.cancelInstall(number).resultOrThrow()
                if (generation == ticket) onFeature(modules.getSessionState(number).resultOrThrow())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (generation == ticket) {
                    stopping = false
                    notice = R.string.delivery_stop_failed
                    refresh()
                }
            }
        }
    }

    private fun stopPacks(item: PlayItem) {
        try {
            val result = packs.cancel(item.names)
            if (active == item.id) {
                if (result.packStates().values.all { it.status() == Pack.CANCELED || it.status() == Pack.NOT_INSTALLED }) {
                    finish(R.string.delivery_cancelled)
                    refresh()
                } else {
                    interrupted = true
                    stopping = false
                    notice = R.string.delivery_stop_failed
                    result.packStates().values.forEach(::onPart)
                    refresh()
                }
            }
        } catch (_: RuntimeException) {
            interrupted = true
            stopping = false
            notice = R.string.delivery_stop_failed
            refresh()
        }
    }
}

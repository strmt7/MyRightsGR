package gr.myrights.app.ui

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.system.OsConstants
import android.os.StatFs
import android.system.Os
import com.google.ai.edge.litertlm.*
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal val onDeviceAssistant: AssistantRuntime? = LocalModels

// Process-local, short-lived receipt for a verified private file. Never persist it.
// Android 8.0 exposes only whole seconds, so always read the full file on that API.
internal data class ModelIdentity(
    val device: Long, val inode: Long, val size: Long,
    val changed: Long, val changedNs: Long, val modified: Long, val modifiedNs: Long
) {
    companion object {
        fun read(file: File): ModelIdentity? {
            if (Build.VERSION.SDK_INT < 27) return null
            val stat = Os.lstat(file.absolutePath)
            require(OsConstants.S_ISREG(stat.st_mode) && stat.st_uid == Process.myUid())
            return ModelIdentity(stat.st_dev, stat.st_ino, stat.st_size,
                stat.st_ctim.tv_sec, stat.st_ctim.tv_nsec, stat.st_mtim.tv_sec, stat.st_mtim.tv_nsec)
        }
    }
}

internal class VerifiedModel(val pack: ModelPack, val identity: ModelIdentity, private val checked: Long) {
    fun matches(current: ModelIdentity?, now: Long) =
        identity == current && now - checked in 0L until 600_000L
}

internal object LocalModels : AssistantRuntime {
    private val lock = Mutex()
    @Volatile private var startup = ModelStartup(0L, 0L)
    private val stage = MutableStateFlow<AssistantProgress>(AssistantProgress.Idle)
    override val progress = stage.asStateFlow()
    // Refresh all open screens, even if an operation outlives its initiating window.
    private val revision = MutableStateFlow(0L)
    override val storageRevision = revision.asStateFlow()
    // Guarded by lock. A new conversation is created from the visible transcript on every turn.
    private var engine: Engine? = null
    private var loaded: ModelPack? = null
    private var loadedThreads = 0
    private var receipt: VerifiedModel? = null

    private fun unload() {
        val old = engine
        engine = null
        loaded = null
        loadedThreads = 0
        old?.close()
    }

    override suspend fun release() {
        exclusive { unload() }
    }

    internal fun candidates(total: Long, available: Long, threshold: Long, low: Boolean, supported: Boolean): List<ModelPack> {
        if (low || !supported || available <= threshold) return emptyList()
        return ModelPack.entries.filter { total >= it.ram && available - threshold >= it.headroom }
    }

    private fun choices(context: Context, installing: Boolean = false): List<ModelPack> {
        val manager = context.getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        val abi = Process.is64Bit() && android.os.Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "x86_64" }
        return candidates(info.totalMem, if (installing) info.totalMem else info.availMem, info.threshold,
            manager.isLowRamDevice || (!installing && info.lowMemory), abi)
    }

    override fun supported(context: Context) = choices(context, installing = true).filter { it != ModelPack.Qwen }

    // Cache eviction by Android must not be a prerequisite for native initialization.
    private fun space(directory: File) = StatFs(directory.absolutePath).availableBytes

    private fun files(context: Context) = AssistantFiles(context.noBackupFilesDir, context.cacheDir)

    fun file(context: Context) = files(context).model

    override fun inventory(context: Context) = AssistantInventory(installed(context), files(context).hasFiles())

    override fun installed(context: Context): ModelPack? {
        val size = file(context).length()
        return ModelPack.entries.singleOrNull { it.size == size }
    }

    internal suspend fun verified(context: Context, bytesChecked: ((Long) -> Unit)? = null): ModelPack? {
        val eligible = choices(context)
        if (installed(context) !in eligible) return null
        return file(context).inputStream().use { checkPack(it, null, eligible, bytesChecked) }
    }

    // Caller holds lock. Import, removal, preparation and generation are serialized.
    private suspend fun verifyForLoad(context: Context, tier: ModelPack, mark: ((String) -> Unit)? = null): Boolean {
        val target = file(context)
        val before = ModelIdentity.read(target)
        val prior = receipt
        if (prior != null && prior.pack == tier && prior.matches(before, SystemClock.elapsedRealtime())) {
            mark?.invoke("reuse")
            return true
        }
        receipt = null
        mark?.invoke("verify")
        val began = SystemClock.elapsedRealtime()
        var percent = 0
        stage.value = AssistantProgress.Checking(0)
        val checked = verified(context) { bytes ->
            val next = (bytes * 100L / tier.size).coerceAtMost(99).toInt()
            if (next != percent) {
                percent = next
                startup = ModelStartup(began, SystemClock.elapsedRealtime())
                stage.value = AssistantProgress.Checking(next)
            }
        }
        startup = ModelStartup(began, SystemClock.elapsedRealtime())
        if (tier != checked) return false
        if (before != null) {
            if (ModelIdentity.read(target) != before) return false
            receipt = VerifiedModel(tier, before, SystemClock.elapsedRealtime())
        }
        mark?.invoke("verified")
        return true
    }

    override suspend fun prepare(context: Context) {
        if (Build.VERSION.SDK_INT < 27) return
        exclusive {
            // Speculative reads are optional, even when requested in settings.
            val power = context.getSystemService(PowerManager::class.java)
            if (power.isPowerSaveMode || (Build.VERSION.SDK_INT >= 29 &&
                power.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE)) return@exclusive
            val tier = installed(context)
            if (engine == null && tier != null && tier in supported(context) && tier in choices(context)) {
                verifyForLoad(context, tier)
            }
        }
    }

    private suspend fun <T> exclusive(answering: Boolean = false, block: suspend () -> T): T? =
        withContext(Dispatchers.IO) {
            // Use the clock of the worker running the native code, independent
            // of the UI frame clock. Waiting for the engine counts too.
            if (answering) awaitAssistant(SystemClock::elapsedRealtime, { startup }) { locked(block) }
            else locked(block)
        }

    private suspend fun <T> locked(block: suspend () -> T): T? = lock.withLock {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: LinkageError) {
            null
        } catch (_: Exception) {
            null
        } finally {
            stage.value = AssistantProgress.Idle
        }
    }

    override suspend fun install(context: Context, uri: Uri): ModelPack? = exclusive {
        if (uri.scheme != "content") return@exclusive null
        val files = files(context)
        val target = files.model
        val temp = files.partial
        try {
            java.nio.file.Files.deleteIfExists(temp.toPath())
            val pack = context.contentResolver.openInputStream(uri)?.use { source ->
                temp.outputStream().use { out ->
                    checkPack(source, out, supported(context)) { space(context.noBackupFilesDir) }
                        ?.also { out.fd.sync() }
                }
            } ?: return@exclusive null
            currentCoroutineContext().ensureActive()
            if (!canPrepare(pack, space(context.cacheDir))) return@exclusive null
            unload()
            if (!files.discardCache()) return@exclusive null
            receipt = null
            Os.rename(temp.absolutePath, target.absolutePath)
            pack
        } finally {
            temp.delete()
            revision.value++
        }
    }

    override suspend fun remove(context: Context): Boolean = exclusive {
        try {
            receipt = null
            unload()
            files(context).remove()
        } finally {
            revision.value++
        }
    } == true

    override suspend fun answer(context: Context, input: Dialogue, expected: ModelPack?): String? =
        generate(context, input, expected = expected)

    // Timing markers for opt-in device tests. No prompt or reply leaves this call.
    internal suspend fun generate(
        context: Context, input: Dialogue, cpuThreads: Int = 2, expected: ModelPack? = null,
        mark: ((String) -> Unit)? = null
    ): String? {
        // Only profiling builds can request a different CPU configuration.
        require(cpuThreads == 2 || (cpuThreads in 1..4 &&
            context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0))
        if (!input.fitsContext()) return null
        return exclusive(answering = true) {
            val tier = installed(context)
            if (tier == null || (expected != null && tier != expected) || tier !in choices(context) || tier !in supported(context)) {
                unload()
                return@exclusive null
            }
            if (loaded == tier && receipt != null && receipt?.identity != ModelIdentity.read(file(context))) {
                unload()
                receipt = null
            }
            if (loaded != tier || loadedThreads != cpuThreads) {
                unload()
                if (!verifyForLoad(context, tier, mark)) return@exclusive null
                val directory = files(context).cache
                if (!directory.isDirectory && !directory.mkdirs()) return@exclusive null
                if (tier !in choices(context) || !canPrepare(tier, space(directory))) return@exclusive null
                currentCoroutineContext().ensureActive()
                val settings = EngineConfig(modelPath = file(context).absolutePath,
                    backend = Backend.CPU(threadCount = cpuThreads),
                    cacheDir = directory.absolutePath, maxNumTokens = 2048)
                val starting = Engine(settings)
                try {
                    stage.value = AssistantProgress.Loading
                    mark?.invoke("init")
                    starting.initialize()
                    mark?.invoke("ready")
                    currentCoroutineContext().ensureActive()
                    startup = startup.copy(ready = SystemClock.elapsedRealtime())
                    engine = starting
                    loaded = tier
                    loadedThreads = cpuThreads
                } finally {
                    if (engine !== starting) starting.close()
                }
            }
            stage.value = AssistantProgress.Reading
            mark?.invoke("prepare")
            val history = input.previous.flatMap { listOf(Message.user(it.user), Message.model(it.reply)) }
            val config = ConversationConfig(
                systemInstruction = Contents.of(input.system),
                initialMessages = history,
                maxOutputToken = 192,
                samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.1, seed = 0),
                extraContext = mapOf("enable_thinking" to false),
                thinkingConfig = ThinkingConfig(enableThinking = false)
            )
            try {
                checkNotNull(engine).createConversation(config).use { session ->
                    val reply = StringBuilder()
                    try {
                        session.sendMessageStream(input.message).collect { token ->
                            currentCoroutineContext().ensureActive()
                            if (reply.isEmpty()) {
                                stage.value = AssistantProgress.Writing
                                mark?.invoke("first")
                            }
                            reply.append(token.contents.toString())
                        }
                    } catch (cancelled: CancellationException) {
                        try { session.cancelProcess() } catch (_: IllegalStateException) { /* Already closed. */ }
                        throw cancelled
                    }
                    reply.toString()
                }
            } catch (failure: Exception) {
                unload()
                throw failure
            }
        }
    }
}

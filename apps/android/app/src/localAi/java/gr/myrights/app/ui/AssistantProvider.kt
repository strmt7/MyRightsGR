package gr.myrights.app.ui

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Process
import android.os.StatFs
import android.system.Os
import com.google.ai.edge.litertlm.*
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal val onDeviceAssistant: AssistantRuntime? = LocalModels

internal object LocalModels : AssistantRuntime {
    private val lock = Mutex()
    // Guarded by lock. A new conversation is created from the visible transcript on every turn.
    private var engine: Engine? = null
    private var loaded: ModelPack? = null

    private fun unload() {
        val old = engine
        engine = null
        loaded = null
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

    private fun cache(context: Context) = File(context.cacheDir, "assistant-engine")

    private fun discardCache(context: Context) = cache(context).deleteRecursively()


    fun file(context: Context) = File(context.noBackupFilesDir, "assistant.litertlm")

    override fun installed(context: Context): ModelPack? {
        val size = file(context).length()
        return ModelPack.entries.singleOrNull { it.size == size }
    }

    internal suspend fun verified(context: Context): ModelPack? {
        val eligible = choices(context)
        if (installed(context) !in eligible) return null
        return file(context).inputStream().use { checkPack(it, null, eligible) }
    }

    private suspend fun <T> exclusive(block: suspend () -> T): T? = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: LinkageError) {
                null
            } catch (_: Exception) {
                null
            }
        }
    }

    override suspend fun install(context: Context, uri: Uri): ModelPack? = exclusive {
        if (uri.scheme != "content") return@exclusive null
        val target = file(context)
        val temp = File(context.noBackupFilesDir, "assistant.partial")
        try {
            val pack = context.contentResolver.openInputStream(uri)?.use { source ->
                temp.outputStream().use { out ->
                    checkPack(source, out, supported(context)) { space(context.noBackupFilesDir) }
                        ?.also { out.fd.sync() }
                }
            } ?: return@exclusive null
            currentCoroutineContext().ensureActive()
            if (!canPrepare(pack, space(context.cacheDir))) return@exclusive null
            unload()
            if (!discardCache(context)) return@exclusive null
            Os.rename(temp.absolutePath, target.absolutePath)
            pack
        } finally {
            temp.delete()
        }
    }

    override suspend fun remove(context: Context): Boolean = exclusive {
        val target = file(context)
        unload()
        File(context.noBackupFilesDir, "assistant.partial").delete()
        discardCache(context) && (!target.exists() || target.delete())
    } == true

    override suspend fun answer(context: Context, input: Dialogue): String? = withTimeoutOrNull(120_000L) {
        exclusive {
            val tier = installed(context)
            if (tier == null || tier !in choices(context) || tier !in supported(context)) {
                unload()
                return@exclusive null
            }
            if (loaded != tier) {
                unload()
                if (tier != verified(context)) return@exclusive null
                val directory = cache(context)
                if (!directory.isDirectory && !directory.mkdirs()) return@exclusive null
                if (tier !in choices(context) || !canPrepare(tier, space(directory))) return@exclusive null
                currentCoroutineContext().ensureActive()
                val settings = EngineConfig(modelPath = file(context).absolutePath,
                    backend = Backend.CPU(threadCount = 2),
                    cacheDir = directory.absolutePath, maxNumTokens = 2048)
                val starting = Engine(settings)
                try {
                    starting.initialize()
                    currentCoroutineContext().ensureActive()
                    engine = starting
                    loaded = tier
                } finally {
                    if (engine !== starting) starting.close()
                }
            }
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

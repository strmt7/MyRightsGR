package gr.myrights.app.ui

import android.app.ActivityManager
import android.content.Context
import com.google.ai.edge.litertlm.*
import java.io.File
import java.security.MessageDigest
import android.os.Process
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Local evaluation only. Never return free-form generated text or accept a proposed fact. */
internal object PhoneModel {
    internal enum class Model(
        val fileName: String, val size: Long, val sha: String, val ram: Long, val headroom: Long
    ) {
        Gemma("gemma-4-E2B-it.litertlm", 2_481_831_936L,
            "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415", 7_000_000_000L, 3_000_000_000L),
        Qwen("qwen-basic.litertlm", 343_490_560L,
            "bf1aba9ce8d963124407353c6aa4cbf72eba78db21ae133de983eac672ce83e0", 2_300_000_000L, 950_000_000L)
    }

    private val lock = Mutex()

    internal fun candidates(total: Long, available: Long, threshold: Long, low: Boolean, supported: Boolean): List<Model> {
        if (low || !supported || available <= threshold) return emptyList()
        return Model.entries.filter { total >= it.ram && available - threshold >= it.headroom }
    }

    private fun choices(context: Context): List<Model> {
        val manager = context.getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        val abi = Process.is64Bit() && android.os.Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "x86_64" }
        return candidates(info.totalMem, info.availMem, info.threshold, manager.isLowRamDevice || info.lowMemory, abi)
            .filter { File(context.noBackupFilesDir, it.fileName).length() == it.size }
    }

    fun weightsAvailable(context: Context) = choices(context).isNotEmpty()

    // The small supervised model needs no native runtime or downloaded weights.
    fun available(context: Context) = true
    private var trained: TopicClassifier? = null
    private var trainingFailed = false

    // A missing or malformed optional model must not disable guided chat.
    private fun classifier(context: Context): TopicClassifier? {
        if (trainingFailed) return null
        return trained ?: try {
            context.assets.open("topic-training.txt").bufferedReader().use {
                TopicClassifier.train(it.readLines())
            }.also { trained = it }
        } catch (_: java.io.IOException) {
            trainingFailed = true
            null
        } catch (_: IllegalArgumentException) {
            trainingFailed = true
            null
        }
    }

    private suspend fun verify(model: File, expected: String): Boolean {
        val hash = MessageDigest.getInstance("SHA-256")
        model.inputStream().use { input ->
            val chunk = ByteArray(256 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(chunk)
                if (n < 0) break
                hash.update(chunk, 0, n)
            }
        }
        return hash.digest().toHexString() == expected
    }

    suspend fun topic(context: Context, history: List<String>, topics: List<Sector>): String? =
        withContext(Dispatchers.Default) {
            val text = history.lastOrNull() ?: return@withContext null
            lock.withLock {
                val key = classifier(context)?.suggest(text)
                key?.takeIf { proposed -> topics.any { it.key == proposed } }
            }
        }

    // A single verified engine for a bounded synthetic suite. Each sample has an empty context.
    internal suspend fun classify(context: Context, messages: List<String>, topics: List<Sector>): List<String?>? =
        withContext(Dispatchers.IO) {
            require(messages.size in 1..128)
            lock.withLock {
                try {
                    val tier = choices(context).firstOrNull {
                        verify(File(context.noBackupFilesDir, it.fileName), it.sha)
                    } ?: return@withLock null
                    if (tier !in choices(context)) return@withLock null
                    val model = File(context.noBackupFilesDir, tier.fileName)
                    currentCoroutineContext().ensureActive()
                    Engine(EngineConfig(modelPath = model.absolutePath, backend = Backend.CPU(threadCount = if (tier == Model.Qwen) 1 else 2),
                        cacheDir = context.cacheDir.absolutePath, maxNumTokens = 2048)).use { engine ->
                        engine.initialize()
                        messages.map { sample ->
                            currentCoroutineContext().ensureActive()
                            val message = sample.trim().ifEmpty { return@map null }
                            val classes = topics.joinToString(", ") { it.en }
                            val prompt = "Choose one category for this customer message. " +
                                "Output the category alone. If unclear, answer unknown.\nCategories: $classes\n" +
                                "Customer: ${message.take(500)}\nCategory:"
                            engine.createConversation(ConversationConfig(maxOutputToken = 25,
                                samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.1, seed = 0),
                                extraContext = mapOf("enable_thinking" to false), thinkingConfig = ThinkingConfig(enableThinking = false))).use { conversation ->
                                val key = conversation.sendMessage(prompt).contents.toString()
                                    .substringAfter("</think>").trim().removePrefix("Category:").trim().removeSuffix(".")
                                topics.singleOrNull { it.key == key || it.en.equals(key, ignoreCase = true) }?.key
                            }
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: LinkageError) {
                    null
                } catch (_: Exception) {
                    null
                }
            }
        }
}

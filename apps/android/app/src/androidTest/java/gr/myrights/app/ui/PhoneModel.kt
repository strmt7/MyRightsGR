package gr.myrights.app.ui

import android.app.ActivityManager
import android.content.Context
import com.google.ai.edge.litertlm.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Local evaluation only. Never return free-form generated text or accept a proposed fact. */
internal object PhoneModel {
    private val lock = Mutex()

    fun weightsAvailable(context: Context) = LocalModels.installed(context) != null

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
                    val tier = LocalModels.verified(context) ?: return@withLock null
                    val model = LocalModels.file(context)
                    currentCoroutineContext().ensureActive()
                    Engine(EngineConfig(modelPath = model.absolutePath, backend = Backend.CPU(threadCount = if (tier == ModelPack.Qwen) 1 else 2),
                        cacheDir = ":nocache", maxNumTokens = 2048)).use { engine ->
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

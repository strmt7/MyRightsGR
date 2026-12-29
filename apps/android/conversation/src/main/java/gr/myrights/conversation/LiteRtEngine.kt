package gr.myrights.conversation

import com.google.ai.edge.litertlm.*
import gr.myrights.app.ui.ConversationEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** One engine per loaded model. Reconstruct the visible history for each request. */
class LiteRtEngine : ConversationEngine {
    private var engine: Engine? = null

    override fun initialize(modelPath: String, cachePath: String, threads: Int) {
        check(engine == null)
        // The JNI entry point depends on libLiteRt. SplitCompat can expose the
        // entry point before the linker sees sibling libraries in this split.
        System.loadLibrary("LiteRt")
        val settings = EngineConfig(
            modelPath = modelPath, cacheDir = cachePath, backend = Backend.CPU(threadCount = threads),
            maxNumTokens = 2048
        )
        val starting = Engine(settings)
        engine = starting
        starting.initialize()
    }

    override suspend fun complete(
        instruction: String, history: List<Pair<String, String>>, message: String, firstToken: () -> Unit
    ): String {
        val config = ConversationConfig(
            systemInstruction = Contents.of(instruction),
            initialMessages = history.flatMap { listOf(Message.user(it.first), Message.model(it.second)) },
            maxOutputToken = 192,
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.1, seed = 0),
            extraContext = mapOf("enable_thinking" to false),
            thinkingConfig = ThinkingConfig(enableThinking = false)
        )
        return checkNotNull(engine).createConversation(config).use { session ->
            val reply = StringBuilder()
            try {
                session.sendMessageStream(message).collect { token ->
                    currentCoroutineContext().ensureActive()
                    if (reply.isEmpty()) firstToken()
                    reply.append(token.contents.toString())
                }
            } catch (cancelled: CancellationException) {
                try { session.cancelProcess() } catch (_: IllegalStateException) { /* Already closed. */ }
                throw cancelled
            }
            reply.toString()
        }
    }

    override fun close() {
        val old = engine
        engine = null
        old?.close()
    }
}

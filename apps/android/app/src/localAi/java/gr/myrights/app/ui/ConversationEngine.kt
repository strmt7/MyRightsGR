package gr.myrights.app.ui

/** The only types crossing the optional code split come from the base or Kotlin. */
interface ConversationEngine : AutoCloseable {
    fun initialize(modelPath: String, cachePath: String, threads: Int)
    suspend fun complete(
        instruction: String, history: List<Pair<String, String>>, message: String, firstToken: () -> Unit
    ): String
}

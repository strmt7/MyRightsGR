package gr.myrights.app.ui

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

internal const val ASSISTANT_TIMEOUT_MS = 120_000L
private const val MAX_STARTUP_CREDIT_MS = 180_000L
private const val COLD_INFERENCE_MS = 60_000L
internal const val ASSISTANT_MAX_WAIT_MS = ASSISTANT_TIMEOUT_MS + MAX_STARTUP_CREDIT_MS

// Include only the check that overlaps Send. The native backend also faults
// in packed weights on the first inference after initialization. Allow that
// step once, inside the same cap. These timestamps are not integrity receipts.
internal data class ModelStartup(val began: Long, val advanced: Long, val ready: Long = -1L) {
    fun remaining(start: Long, now: Long): Long {
        val reading = (minOf(advanced, now) - maxOf(began, start)).coerceAtLeast(0L)
        val cold = if (ready > start && ready <= now) COLD_INFERENCE_MS else 0L
        val credit = minOf(reading + cold, MAX_STARTUP_CREDIT_MS)
        return ASSISTANT_TIMEOUT_MS + credit - (now - start)
    }
}

// One worker. Check progress only at the deadline, never repeat a partial read.
// The caller's cancellation still reaches the worker, including native cleanup.
internal suspend fun <T> awaitAssistant(
    clock: () -> Long,
    progress: () -> ModelStartup,
    work: suspend () -> T?
): T? = coroutineScope {
    val start = clock()
    val result = async { work() }
    try {
        while (!result.isCompleted) {
            val remaining = progress().remaining(start, clock())
            if (remaining <= 0L) return@coroutineScope null
            withTimeoutOrNull(remaining) { result.join() }
        }
        if (progress().remaining(start, clock()) > 0L) result.await() else null
    } finally {
        result.cancel()
    }
}

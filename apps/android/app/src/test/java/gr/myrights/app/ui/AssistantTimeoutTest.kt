package gr.myrights.app.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class AssistantTimeoutTest {
    @Test fun onlyTimeReadingAfterSendIsCredited() {
        val sent = 100_000L
        val now = sent + ASSISTANT_TIMEOUT_MS
        assertEquals(0L, ModelStartup(0L, sent).remaining(sent, now))
        assertEquals(0L, ModelStartup(sent, sent).remaining(sent, now))
        assertEquals(5_000L, ModelStartup(sent - 20_000, sent + 5_000).remaining(sent, now))
        assertEquals(70_000L, ModelStartup(sent + 20_000, sent + 90_000).remaining(sent, now))
        assertEquals(0L, ModelStartup(sent, now).remaining(sent, now + ASSISTANT_TIMEOUT_MS))
        val limit = sent + ASSISTANT_MAX_WAIT_MS
        assertEquals(0L, ModelStartup(sent, limit).remaining(sent, limit))
    }

    @Test fun oneColdInferenceCanReadPackedWeightsWithinTheSharedCap() {
        val sent = 200_000L
        val cold = ModelStartup(sent, sent + 14_000, sent + 15_000)
        assertTrue(cold.remaining(sent, sent + 155_000) > 0L)
        assertTrue(cold.remaining(sent, sent + 195_000) < 0L)
        val warm = sent + 160_000
        assertEquals(0L, cold.remaining(warm, warm + ASSISTANT_TIMEOUT_MS))
        val slow = ModelStartup(sent, sent + 170_000, sent + 175_000)
        assertEquals(0L, slow.remaining(sent, sent + ASSISTANT_MAX_WAIT_MS))
    }

    @Test fun aSlowCheckCanFinishWithoutRestartingTheRead() = runBlocking {
        var time = 0L
        var read = ModelStartup(0L, 0L)
        var calls = 0
        val reachedDeadline = CompletableDeferred<Unit>()
        val reply = withTimeout(5_000L) {
            awaitAssistant(clock = {
                if (time > ASSISTANT_TIMEOUT_MS) reachedDeadline.complete(Unit)
                time.also { if (time == 0L) time = ASSISTANT_TIMEOUT_MS - 25 }
            }, progress = { read }) {
                calls++
                read = ModelStartup(30, 95_000)
                time = ASSISTANT_TIMEOUT_MS + 5
                reachedDeadline.await()
                time = ASSISTANT_TIMEOUT_MS + 80_000
                "answer"
            }
        }
        assertEquals("answer", reply)
        assertEquals(1, calls)
    }

    @Test fun stalledReadStopsAndReleasesResources() = runBlocking {
        var time = 0L
        var released = false
        val reply = withTimeout(5_000L) {
            awaitAssistant<String>({ time.also { if (time == 0L) time = ASSISTANT_TIMEOUT_MS - 25 } }, { ModelStartup(0, 0) }) {
                time = ASSISTANT_TIMEOUT_MS
                try { awaitCancellation() } finally { released = true }
            }
        }
        assertNull(reply)
        assertTrue(released)
    }

    @Test fun leavingCancelsAnAdvancingRead() = runBlocking {
        val started = CompletableDeferred<Unit>()
        var released = false
        val job = launch {
            awaitAssistant<String>({ 25L }, { ModelStartup(0, 25) }) {
                started.complete(Unit)
                try { awaitCancellation() } finally { released = true }
            }
        }
        started.await()
        job.cancelAndJoin()
        assertTrue(released)
    }
}

package gr.myrights.app

import gr.myrights.app.diagnostics.*
import org.junit.Assert.*
import org.junit.Test

class CrashConsentTest {
    private var stored: String? = null
    private var sent = 0
    private var deleted = 0
    private var starts = 0
    private var writable = true
    private lateinit var complete: (Boolean?) -> Unit
    private fun boot(scope: String? = "revision:project") = CrashConsent(scope, stored, {
        if (writable) stored = it
        writable
    }) {
        starts++
        object : CrashQueue {
            override fun pending(ready: (Boolean?) -> Unit) { complete = ready }
            override fun send() { sent++ }
            override fun discard() { deleted++ }
        }
    }.also { it.start() }

    @Test fun noProjectNoChoiceAndRefusalNeverInitialize() {
        boot(null).decide(true)
        assertEquals(Sharing.Undecided, boot().choice)
        boot().decide(false)
        assertEquals(Sharing.Declined, boot().choice)
        assertEquals(0, starts)
    }

    @Test fun discardOldReportsAndRequireCleanLaunchBeforeSendingOnce() {
        boot().decide(true)
        complete(true)
        assertEquals(1, deleted)
        boot()
        complete(false)
        assertEquals(0, sent)
        boot().start()
        complete(true)
        complete(true)
        assertEquals(1, sent)
        assertEquals(3, starts)
    }

    @Test fun withdrawalInvalidatesCallbacksAndRegrantDoesNotInheritQueue() {
        boot().decide(true)
        complete(false)
        val active = boot()
        active.decide(false)
        complete(true)
        assertEquals(Sharing.Declined, boot().choice)
        active.decide(true)
        boot()
        complete(true)
        assertEquals(0, sent)
        assertEquals(2, deleted)
    }

    @Test fun projectChangeAndErasureInvalidateConsent() {
        boot().decide(true)
        complete(false)
        assertEquals(Sharing.Undecided, boot("other:project").choice)
        assertEquals(Sharing.Unavailable, boot(null).choice)
        val active = boot()
        stored = null
        active.erased()
        complete(true)
        assertEquals(0, sent)
        assertEquals(Sharing.Undecided, boot().choice)
    }

    @Test fun failuresNeverOptAnyoneInOrAssumeAnEmptyQueue() {
        val choice = boot()
        writable = false
        choice.decide(true)
        assertTrue(choice.failed)
        assertEquals(0, starts)
        writable = true
        choice.decide(true)
        complete(null)
        assertTrue(choice.failed)
        boot()
        complete(true)
        assertEquals(0, sent)
        val broken = CrashConsent("revision:project", stored, { true }) { error("Unavailable") }
        broken.start()
        assertTrue(broken.failed)
    }
}

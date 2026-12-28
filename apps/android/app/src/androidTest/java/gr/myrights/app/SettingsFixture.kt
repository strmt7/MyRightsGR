package gr.myrights.app

import android.os.Looper
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse

// Tests wait for the real store, not a sleep, a UI frame or an in-memory preference.
internal fun MyRightsApplication.committed(): UserSettings {
    check(Looper.myLooper() != Looper.getMainLooper())
    return runBlocking(Dispatchers.Main) {
        withTimeout(15_000) {
            val value = settings.readCommitted()
            assertFalse(settings.readFailed || settings.writeFailed)
            assertEquals(value, settings.current)
            value
        }
    }
}

internal fun MyRightsApplication.setFixture(change: (UserSettings) -> UserSettings) {
    val inst = InstrumentationRegistry.getInstrumentation()
    check(BuildConfig.DEBUG && packageName == "gr.myrights.app.debug" &&
        InstrumentationRegistry.getArguments().getString("disposableVault") == "true")
    val expected = change(committed())
    inst.runOnMainSync { settings.edit(change = change) }
    assertEquals(expected, committed())
}

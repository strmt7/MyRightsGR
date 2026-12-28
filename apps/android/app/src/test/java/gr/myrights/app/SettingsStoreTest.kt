package gr.myrights.app

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import gr.myrights.app.ui.DisplayOptions
import gr.myrights.app.ui.ReportDiagnostics
import gr.myrights.app.ui.ReportOptions
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class SettingsStoreTest {
    private class Storage : DataStore<UserSettings> {
        var value = UserSettings(UserSettings.VERSION)
        var fail = false
        var gate: CompletableDeferred<Unit>? = null

        override val data = flow {
            if (fail) throw IOException()
            emit(value)
        }

        override suspend fun updateData(transform: suspend (UserSettings) -> UserSettings): UserSettings {
            val next = transform(value)
            gate?.await()
            if (fail) throw IOException()
            value = next
            return value
        }
    }

    @Test fun onlyTheFourLegacySettingsMigrateAndKeepExplicitFalseValues() {
        val options = DisplayOptions(voice = false, clearChat = true, shortcuts = listOf("banking", "tax"))
        val reports = ReportOptions(false, true, true)
        val old = mapOf(
            "onboarding_accepted" to true, "block_screenshots" to false,
            "display" to DisplayOptions.encode(options), "report_options_v1" to reports.encode(),
            "crash_choice" to "independent", "pro_unlocked_cache" to true
        )
        val expected = UserSettings(1, true, false, options, reports)
        assertEquals(expected, UserSettings.migrate(old))
        assertEquals(UserSettings(1), UserSettings.migrate(old.mapValues { 0 }))
        assertEquals(UserSettings(1), UserSettings.migrate(emptyMap<String, Any>()))
    }

    @Test fun corruptionAndFutureVersionsAreDifferent() {
        val bytes = ByteArrayOutputStream()
        val settings = UserSettings(1, true, false, DisplayOptions(details = true), ReportOptions(counters = true))
        runBlocking {
            SettingsSerializer.writeTo(settings, bytes)
            assertEquals(settings, SettingsSerializer.readFrom(bytes.toByteArray().inputStream()))
        }
        assertThrows(CorruptionException::class.java) {
            runBlocking { SettingsSerializer.readFrom("{".byteInputStream()) }
        }
        val error = assertThrows(IOException::class.java) {
            runBlocking { SettingsSerializer.readFrom("""{"version":2,"protectScreen":{"foreground":true}}""".byteInputStream()) }
        }
        assertFalse(error is CorruptionException)
        val recovery = UserSettings.recover()
        assertTrue(recovery.protectScreen && recovery.recovered)
        assertFalse(recovery.onboarding || recovery.display.showLabels || recovery.reports.counters)
    }

    @Test fun noChangeIsAnnouncedBeforeTheWriteAndOverlappingEditsCompose() = runBlocking {
        withTimeout(5_000) {
            val storage = Storage()
            val diagnostics = ReportDiagnostics()
            val state = SettingsStore(storage, diagnostics, this)
            val gate = CompletableDeferred<Unit>()
            storage.gate = gate
            state.load()
            yield()
            val before = state.current
            var saved = 0
            state.protect(false)
            state.changeDisplay { it.copy(voice = false) }
            state.changeDisplay { it.copy(clearChat = true) }
            state.acknowledge()
            state.saveReports(ReportOptions(counters = true)) { saved++ }
            yield()
            assertEquals(before, state.current)
            assertTrue(state.protectScreen)
            assertFalse(diagnostics.options.counters)
            assertEquals(0, saved)
            gate.complete(Unit)
            val after = state.readCommitted()
            assertEquals(after, state.current)
            assertEquals(DisplayOptions(voice = false, clearChat = true), after.display)
            assertTrue(after.onboarding && diagnostics.options.counters)
            assertFalse(state.protectScreen)
            assertEquals(1, saved)
        }
    }

    @Test fun failedReadOrWriteCannotDisableProtectionOrApproveAnything() = runBlocking {
        val storage = Storage()
        val state = SettingsStore(storage, ReportDiagnostics(), this)
        storage.fail = true
        state.load()
        yield()
        assertTrue(state.readFailed && state.protectScreen)
        assertNull(state.current)
        storage.fail = false
        state.load()
        yield()
        assertFalse(state.readFailed)
        val before = state.current
        storage.fail = true
        state.protect(false)
        state.acknowledge()
        state.saveReports(ReportOptions(device = true)) { fail("Unexpected success") }
        yield()
        assertTrue(state.writeFailed && state.protectScreen)
        assertEquals(before, state.current)
        storage.fail = false
        state.dismissFailure()
        state.protect(false)
        yield()
        assertFalse(state.protectScreen || state.writeFailed)
        storage.fail = true
        state.protect(true)
        assertTrue(state.protectScreen)
        yield()
        assertTrue(state.protectScreen && state.protectionNotSaved)
        assertFalse(storage.value.protectScreen)
        storage.fail = false
        state.protect(true)
        yield()
        assertTrue(storage.value.protectScreen && state.protectScreen)
        assertFalse(state.protectionNotSaved)
    }
}

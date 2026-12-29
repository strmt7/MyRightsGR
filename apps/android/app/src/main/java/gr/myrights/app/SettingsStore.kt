package gr.myrights.app

import android.content.Context
import androidx.annotation.MainThread
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import gr.myrights.app.ui.DisplayOptions
import gr.myrights.app.ui.DisplayMigration
import gr.myrights.app.ui.ReportDiagnostics
import gr.myrights.app.ui.ReportOptions
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull

// No case data, chat, purchase state or permission to send crash reports.
@Serializable
internal data class UserSettings(
    val version: Int,
    val onboarding: Boolean = false,
    val protectScreen: Boolean = true,
    @Serializable(with = DisplayMigration::class) val display: DisplayOptions = DisplayOptions(),
    val reports: ReportOptions = ReportOptions(),
    val recovered: Boolean = false
) {
    companion object {
        const val VERSION = 1

        fun migrate(old: Map<String, *>) = UserSettings(
            VERSION,
            onboarding = old["onboarding_accepted"] as? Boolean ?: false,
            protectScreen = old["block_screenshots"] as? Boolean ?: true,
            display = DisplayOptions.read(old["display"] as? String),
            reports = ReportOptions.read(old["report_options_v1"] as? String)
        )

        fun recover() = UserSettings(
            VERSION, recovered = true, reports = ReportOptions(version = false),
            display = DisplayOptions(voice = false, clearChat = true, assistantEnabled = false, showLabels = false)
        )
    }
}

internal object SettingsSerializer : Serializer<UserSettings> {
    // Only a missing file has version 0. Never replace an unsupported file on downgrade.
    override val defaultValue = UserSettings(0)
    private val format = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    override suspend fun readFrom(input: InputStream): UserSettings {
        val value = try {
            val fields = format.parseToJsonElement(input.readBytes().decodeToString(throwOnInvalidSequence = true))
                as? JsonObject ?: throw CorruptionException("Expected settings object")
            val version = (fields["version"] as? JsonPrimitive)?.intOrNull
                ?: throw CorruptionException("Missing settings version")
            if (version != UserSettings.VERSION) throw IOException("Unsupported settings version")
            format.decodeFromJsonElement<UserSettings>(fields)
        } catch (e: SerializationException) {
            throw CorruptionException("Invalid settings", e)
        } catch (e: java.nio.charset.CharacterCodingException) {
            throw CorruptionException("Unreadable settings", e)
        }
        return value.copy(display = value.display.clean())
    }

    override suspend fun writeTo(t: UserSettings, output: OutputStream) {
        check(t.version == UserSettings.VERSION)
        output.write(format.encodeToString(t).encodeToByteArray())
    }
}

private class LegacySettings(private val app: Context) : DataMigration<UserSettings> {
    private val prefs by lazy { app.getSharedPreferences("myrights_prefs", Context.MODE_PRIVATE) }
    private val keys = listOf("onboarding_accepted", "block_screenshots", "display", "report_options_v1")

    override suspend fun shouldMigrate(currentData: UserSettings) =
        currentData.version == 0 || keys.any(prefs::contains)

    override suspend fun migrate(currentData: UserSettings): UserSettings =
        if (currentData.version == 0) UserSettings.migrate(prefs.all) else currentData

    // DataStore invokes this on its worker after the replacement is durable.
    // Retry cleanup on subsequent reads without ever importing the same choices twice.
    @Suppress("UseKtx")
    override suspend fun cleanUp() {
        if (keys.none(prefs::contains)) return
        val editor = prefs.edit()
        keys.forEach { editor.remove(it) }
        if (!editor.commit()) throw IOException("Could not retire legacy preferences")
    }
}

internal fun settingsDataStore(app: Context) = DataStoreFactory.create(
    serializer = SettingsSerializer,
    corruptionHandler = ReplaceFileCorruptionHandler { UserSettings.recover() },
    migrations = listOf(LegacySettings(app)),
    produceFile = { File(app.filesDir, "datastore/settings.json") }
)

/** One writer for the application's lifetime, including rotation, language changes and multiple windows. */
internal class SettingsStore(
    private val store: DataStore<UserSettings>,
    private val diagnostics: ReportDiagnostics,
    private val scope: CoroutineScope = MainScope()
) {
    private val writes = Mutex()
    var current by mutableStateOf<UserSettings?>(null)
        private set
    var readFailed by mutableStateOf(false)
        private set
    var writeFailed by mutableStateOf(false)
        private set
    private var protectionRequest = 0L
    private var forceProtection by mutableStateOf(false)
    val protectScreen get() = forceProtection || current?.protectScreen != false
    var protectionNotSaved by mutableStateOf(false)
        private set

    @MainThread fun load() {
        if (current != null) return
        readFailed = false
        scope.launch {
            writes.withLock {
                if (current != null) return@withLock
                try {
                    publish(store.data.first())
                } catch (_: IOException) {
                    readFailed = true
                }
            }
        }
    }

    @MainThread fun changeDisplay(change: (DisplayOptions) -> DisplayOptions) {
        edit { it.copy(display = change(it.display).clean()) }
    }

    @MainThread fun protect(enabled: Boolean) {
        // Never open a capture window while disabling protection is still pending.
        val request = ++protectionRequest
        if (enabled) forceProtection = true
        protectionNotSaved = false
        edit(saved = {
            if (request == protectionRequest) forceProtection = false
        }, failed = {
            if (request == protectionRequest && forceProtection && current?.protectScreen == false) {
                protectionNotSaved = true
            } else writeFailed = true
        }) {
            it.copy(protectScreen = enabled)
        }
    }

    @MainThread fun acknowledge() {
        edit { it.copy(onboarding = true, recovered = false) }
    }

    @MainThread fun saveReports(value: ReportOptions, saved: () -> Unit) {
        edit(saved = saved) { it.copy(reports = value) }
    }

    @MainThread fun dismissFailure() { writeFailed = false }

    @MainThread internal fun edit(
        saved: () -> Unit = {}, failed: () -> Unit = { writeFailed = true }, change: (UserSettings) -> UserSettings
    ) {
        check(current != null)
        scope.launch {
            writes.withLock {
                // Transform the most recent committed state, never a captured Compose frame.
                val value = try {
                    store.updateData { change(it) }
                } catch (_: IOException) {
                    diagnostics.saveFailed()
                    failed()
                    return@withLock
                }
                publish(value)
                saved()
            }
        }
    }

    private fun publish(value: UserSettings) {
        diagnostics.configure(value.reports)
        current = value
    }

    // Instrumentation uses this barrier before killing the process. It never sleeps on the main thread.
    @androidx.annotation.VisibleForTesting
    internal suspend fun readCommitted() = writes.withLock { store.data.first() }
}

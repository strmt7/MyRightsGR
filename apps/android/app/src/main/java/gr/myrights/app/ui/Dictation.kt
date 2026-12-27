package gr.myrights.app.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal enum class VoiceStep {
    Intro, Permission, Starting, Listening, Finishing, Review, Unavailable, Denied, Retry, TooLong, Closed
}

internal fun speechTag(language: String): String? = when (language) {
    "el" -> "el-GR"
    "en" -> "en-GB"
    "bg" -> "bg-BG"
    "sq" -> "sq-AL"
    "ro" -> "ro-RO"
    "sr" -> "sr-RS"
    "tr" -> "tr-TR"
    else -> null
}

internal interface DictationEngine {
    fun start(tag: String, listener: RecognitionListener)
    fun finish()
    fun release()
}

internal class OnDeviceDictation(private val context: Context) : DictationEngine {
    private var service: SpeechRecognizer? = null

    companion object {
        fun available(context: Context): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && runCatching {
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            }.getOrDefault(false)
    }

    override fun start(tag: String, listener: RecognitionListener) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            throw UnsupportedOperationException("On-device dictation requires Android 12")
        }
        check(available(context))
        // EXTRA_PREFER_OFFLINE alone cannot guarantee on-device processing.
        val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        service = recognizer
        recognizer.setRecognitionListener(listener)
        recognizer.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        })
    }

    override fun finish() { service?.stopListening() }

    override fun release() {
        val active = service ?: return
        service = null
        try { active.cancel() } finally { active.destroy() }
    }
}

/** Main-thread, one utterance per session. A late callback never edits the prompt. */
internal class Dictation(
    private val engine: DictationEngine, private val tag: String?,
    available: Boolean, private val limit: Int
) {
    var step by mutableStateOf(if (available && tag != null) VoiceStep.Intro else VoiceStep.Unavailable)
        private set
    var transcript by mutableStateOf("")
        private set
    private var attempt = 0
    val active get() = step == VoiceStep.Starting || step == VoiceStep.Listening || step == VoiceStep.Finishing

    fun requestPermission() {
        if (step == VoiceStep.Intro || step == VoiceStep.Retry) step = VoiceStep.Permission
    }

    // Returning from a system dialog never activates the microphone.
    fun permissionResult(granted: Boolean) {
        if (step == VoiceStep.Permission) step = if (granted) VoiceStep.Intro else VoiceStep.Denied
    }

    fun start() {
        if (tag == null || step !in listOf(VoiceStep.Intro, VoiceStep.Retry)) return
        step = VoiceStep.Starting
        val id = ++attempt
        try {
            engine.start(tag, object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (id == attempt && step == VoiceStep.Starting) step = VoiceStep.Listening
                }
                override fun onBeginningOfSpeech() = onReadyForSpeech(null)
                override fun onEndOfSpeech() {
                    if (id == attempt && active) step = VoiceStep.Finishing
                }
                override fun onError(error: Int) {
                    if (id == attempt) complete(when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceStep.Denied
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> VoiceStep.Unavailable
                        else -> VoiceStep.Retry
                    })
                }
                override fun onResults(results: Bundle?) {
                    if (id == attempt) result(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
                }
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        } catch (_: SecurityException) {
            complete(VoiceStep.Denied)
        } catch (_: RuntimeException) {
            complete(VoiceStep.Retry)
        }
    }

    fun finish() {
        if (step != VoiceStep.Listening) return
        step = VoiceStep.Finishing
        try { engine.finish() } catch (_: RuntimeException) { complete(VoiceStep.Retry) }
    }

    fun result(raw: String?) {
        if (!active) return
        val words = raw?.trim().orEmpty()
        if (words.isEmpty()) return complete(VoiceStep.Retry)
        if (words.length > limit) return complete(VoiceStep.TooLong)
        transcript = words
        complete(VoiceStep.Review)
    }

    fun accept(current: String): String? {
        if (step != VoiceStep.Review) return null
        val joined = current + (if (current.isEmpty() || current.last().isWhitespace()) "" else " ") + transcript
        if (joined.length > limit) {
            transcript = ""
            step = VoiceStep.TooLong
            return null
        }
        close()
        return joined
    }

    fun timeout() { if (active) complete(VoiceStep.Retry) }

    fun close() {
        transcript = ""
        complete(VoiceStep.Closed)
    }

    private fun complete(next: VoiceStep) {
        val started = active
        attempt++
        step = next
        if (started) try { engine.release() } catch (_: RuntimeException) { /* Already detached by Android. */ }
    }
}

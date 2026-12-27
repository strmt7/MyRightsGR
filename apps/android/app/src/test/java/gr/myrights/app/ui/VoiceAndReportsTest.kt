package gr.myrights.app.ui

import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import org.junit.Assert.*
import org.junit.Test

class VoiceAndReportsTest {
    private class Fake : DictationEngine {
        lateinit var listener: RecognitionListener
        var released = 0
        var finishes = 0
        override fun start(tag: String, listener: RecognitionListener) {
            assertEquals("el-GR", tag)
            this.listener = listener
        }
        override fun finish() { finishes++ }
        override fun release() { released++ }
    }

    @Test fun onlyAnExplicitReviewCanAppendAndItPreservesTheDraft() {
        val device = Fake()
        val voice = Dictation(device, speechTag("el"), true, 28)
        voice.requestPermission()
        voice.permissionResult(true)
        assertEquals(VoiceStep.Intro, voice.step)
        voice.start()
        device.listener.onReadyForSpeech(null)
        assertEquals(VoiceStep.Listening, voice.step)
        voice.finish()
        voice.finish()
        assertEquals(1, device.finishes)
        voice.result("  χάθηκε  ")
        assertEquals(VoiceStep.Review, voice.step)
        assertEquals(1, device.released)
        assertEquals("Το δέμα χάθηκε", voice.accept("Το δέμα"))
        assertNull(voice.accept(""))
        assertTrue(voice.transcript.isEmpty())
    }

    @Test fun permissionDenialAndUnknownLanguageNeverListen() {
        val device = Fake()
        val denied = Dictation(device, "el-GR", true, 20)
        denied.requestPermission()
        denied.permissionResult(false)
        denied.start()
        assertEquals(VoiceStep.Denied, denied.step)
        for (voice in listOf(Dictation(device, "el-GR", false, 20), Dictation(device, speechTag("xx"), true, 20))) {
            voice.start()
            assertEquals(VoiceStep.Unavailable, voice.step)
        }
        assertEquals(7, listOf("el", "en", "ro", "sq", "sr", "bg", "tr").mapNotNull(::speechTag).distinct().size)
    }

    @Test fun lateSignalsCannotOverwriteAnotherSessionOrReopenClosedUi() {
        val device = Fake()
        val voice = Dictation(device, "el-GR", true, 10)
        voice.start()
        val stale = device.listener
        voice.timeout()
        voice.start()
        stale.onError(SpeechRecognizer.ERROR_NO_MATCH)
        assertEquals(VoiceStep.Starting, voice.step)
        voice.close()
        device.listener.onReadyForSpeech(null)
        voice.result("ignored")
        assertNull(voice.accept(""))
        assertEquals(VoiceStep.Closed, voice.step)
        assertEquals(2, device.released)
    }

    @Test fun noSilentTruncationOrAcceptanceOfEmptySpeech() {
        val voice = Dictation(Fake(), "el-GR", true, 6)
        voice.start()
        voice.result("   ")
        assertEquals(VoiceStep.Retry, voice.step)
        voice.start()
        voice.result("4.000")
        assertNull(voice.accept("€"))
        assertEquals(VoiceStep.TooLong, voice.step)
        assertEquals("", voice.transcript)
    }

    @Test fun countersAreVolatileOptionalAndClearedOnWithdrawal() {
        val data = ReportDiagnostics()
        data.voiceFailed()
        data.saveFailed()
        assertEquals(0, data.voice + data.save)
        val options = ReportOptions(device = true, counters = true)
        data.configure(ReportOptions.read(options.encode()))
        data.voiceFailed()
        data.saveFailed()
        assertEquals(2, data.voice + data.save)
        data.configure(ReportOptions.read("true,broken,true"))
        assertEquals(ReportOptions(), data.options)
        assertEquals(0, data.voice + data.save)
        val draft = ProblemDraft()
        draft.begin(options)
        assertFalse(draft.changed)
        draft.problem = draft.problem.copy(result = "test")
        assertTrue(draft.changed)
        assertTrue(draft.problem.preview(true, "device", "version", "counts").contains("counts"))
        draft.clear()
        draft.begin(ReportOptions())
        val plain = draft.problem.preview(true, "device", "version", "counts")
        assertTrue("version" in plain)
        assertTrue("counts" !in plain && "device" !in plain)
    }
}

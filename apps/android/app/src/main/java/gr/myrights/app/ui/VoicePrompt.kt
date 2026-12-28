package gr.myrights.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import gr.myrights.app.R
import kotlinx.coroutines.delay

@Composable
internal fun VoicePrompt(current: String, limit: Int, enabled: Boolean = true, insert: (String) -> Unit) {
    if (!LocalOptions.current.voice) return
    val context = LocalContext.current
    val language = LocalLanguage.current
    val focus = LocalFocusManager.current
    var session by remember(language) { mutableStateOf<Dictation?>(null) }
    IconButton({
        focus.clearFocus()
        session = Dictation(OnDeviceDictation(context), speechTag(language),
            OnDeviceDictation.available(context), limit)
    }, enabled = enabled && session == null, modifier = Modifier.size(48.dp)) {
        Icon(Icons.Outlined.Mic, stringResource(R.string.voice_title),
            tint = if (enabled) MaterialTheme.colorScheme.primary else LocalContentColor.current)
    }
    session?.let { voice ->
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            voice.permissionResult(it)
        }
        VoiceDialog(voice, current, onStart = {
            if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                voice.start()
            } else {
                voice.requestPermission()
                try { permission.launch(Manifest.permission.RECORD_AUDIO) }
                catch (_: RuntimeException) { voice.permissionResult(false) }
            }
        }, insert = insert, dismiss = { session = null })
    }
}

@Composable
internal fun VoiceDialog(voice: Dictation, current: String, onStart: () -> Unit,
                         insert: (String) -> Unit, dismiss: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lastDismiss by rememberUpdatedState(dismiss)
    fun close() { voice.close(); lastDismiss() }
    DisposableEffect(lifecycle, voice) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && voice.step != VoiceStep.Permission) close()
            if (event == Lifecycle.Event.ON_STOP) close()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); voice.close() }
    }
    val diagnostics = (LocalContext.current.applicationContext as gr.myrights.app.MyRightsApplication).diagnostics
    val step = voice.step
    LaunchedEffect(voice, step) { if (step == VoiceStep.Retry) diagnostics.voiceFailed() }
    LaunchedEffect(voice, step) {
        if (voice.active) {
            delay(if (step == VoiceStep.Listening) 30_000L else 10_000L)
            if (voice.step == step) {
                if (step == VoiceStep.Listening) voice.finish() else voice.timeout()
            }
        }
    }
    val message = when (step) {
        VoiceStep.Intro, VoiceStep.Permission -> R.string.voice_intro
        VoiceStep.Starting -> R.string.voice_starting
        VoiceStep.Listening -> R.string.voice_listening
        VoiceStep.Finishing -> R.string.voice_finishing
        VoiceStep.Unavailable -> R.string.voice_unavailable
        VoiceStep.Denied -> R.string.voice_denied
        VoiceStep.Retry -> R.string.voice_retry
        VoiceStep.TooLong -> R.string.voice_too_long
        VoiceStep.Review -> R.string.voice_review
        VoiceStep.Closed -> return
    }
    val action = when (step) {
        VoiceStep.Intro, VoiceStep.Retry -> R.string.voice_start
        VoiceStep.Listening -> R.string.voice_stop
        VoiceStep.Review -> R.string.voice_insert
        else -> null
    }
    AppAlertDialog(
        onDismissRequest = ::close,
        icon = { Icon(Icons.Outlined.Mic, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.voice_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(message), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (step == VoiceStep.Review) Surface(color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium) {
                    Text(voice.transcript, Modifier.padding(12.dp))
                }
            }
        },
        confirmButton = {
            if (action != null) Button({
                if (lifecycle.currentState == Lifecycle.State.RESUMED && voice.step == step) when (step) {
                    VoiceStep.Listening -> voice.finish()
                    VoiceStep.Review -> voice.accept(current)?.let { insert(it); lastDismiss() }
                    VoiceStep.Intro, VoiceStep.Retry -> onStart()
                    else -> Unit
                }
            }) { Text(stringResource(action)) }
        },
        dismissButton = { TextButton(::close) { Text(stringResource(R.string.voice_close)) } }
    )
}

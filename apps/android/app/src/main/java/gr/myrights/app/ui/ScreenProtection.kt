package gr.myrights.app.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import gr.myrights.app.MainActivity

// Inherit reads a parent flag when Compose updates a window. An open child
// need not recompose when Android changes the parent flag. Set it at creation,
// observe changes, and let the activity protect visible children on pause.
@Composable
internal fun screenPolicy(): SecureFlagPolicy =
    if ((LocalActivity.current as? MainActivity)?.captureBlocked == false)
        SecureFlagPolicy.SecureOff else SecureFlagPolicy.SecureOn

@Composable
private fun BindDialogWindow() {
    val host = LocalActivity.current as? MainActivity ?: return
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    DisposableEffect(host, window) {
        val detach = host.followScreenProtection(window)
        onDispose(detach)
    }
}

@Composable
internal fun AppDialog(
    onDismissRequest: () -> Unit,
    usePlatformDefaultWidth: Boolean = true,
    decorFitsSystemWindows: Boolean = true,
    content: @Composable () -> Unit
) {
    Dialog(onDismissRequest, DialogProperties(
        securePolicy = screenPolicy(),
        usePlatformDefaultWidth = usePlatformDefaultWidth,
        decorFitsSystemWindows = decorFitsSystemWindows
    )) {
        BindDialogWindow()
        content()
    }
}

@Composable
internal fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            BindDialogWindow()
            confirmButton()
        },
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        properties = DialogProperties(securePolicy = screenPolicy())
    )
}

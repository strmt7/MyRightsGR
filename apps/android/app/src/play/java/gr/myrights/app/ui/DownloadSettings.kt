package gr.myrights.app.ui

import android.app.Activity
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import gr.myrights.app.R

private data class DownloadChoice(val key: String, val item: PlayItem?, val remove: Boolean)

@Composable
private fun sizeLabel(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

@Composable
private fun downloadTitle(item: PlayItem?): String = when {
    item == null -> stringResource(R.string.delivery_engine)
    item.model == null -> stringResource(R.string.delivery_laws)
    else -> item.model!!.label
}

@Composable
private fun DownloadStatus(progress: DownloadProgress, cancel: () -> Unit, confirm: () -> Unit) {
    val total = progress.total
    val current = progress.bytes.coerceIn(0L, total.coerceAtLeast(0))
    val showBytes = total > 0 && progress.phase == DeliveryPhase.Fetching
    Column(Modifier.fillMaxWidth().testTag("delivery-progress"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(progress.phase.label), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = fonts.bodyMedium)
        if (showBytes) {
            LinearProgressIndicator(progress = { current.toFloat() / total }, Modifier.fillMaxWidth())
            Text(sizeLabel(current) + " / " + sizeLabel(total), style = fonts.labelMedium)
        } else if (total > 0 && progress.phase == DeliveryPhase.Installing) {
            LinearProgressIndicator(progress = { current.toFloat() / total }, Modifier.fillMaxWidth())
        } else if (!progress.canConfirm) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (progress.canConfirm) {
            Button(confirm, Modifier.fillMaxWidth()) { Text(stringResource(R.string.delivery_continue)) }
        }
        if (progress.canCancel) {
            TextButton(cancel, Modifier.fillMaxWidth().testTag("delivery-cancel")) {
                Text(stringResource(R.string.delivery_cancel))
            }
        }
    }
}

@Composable
internal fun DownloadSettings(manage: () -> Unit) {
    val manager: PlayDownloads = viewModel()
    val inventory = LocalModels.currentInventory()
    val approval = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        manager.confirmationResult(it.resultCode == Activity.RESULT_OK)
    }
    var prompt by remember { mutableStateOf<DownloadChoice?>(null) }
    LifecycleResumeEffect(manager) {
        manager.refresh()
        onPauseOrDispose { }
    }
    Text(stringResource(R.string.delivery_intro), style = fonts.bodyMedium)
    if (manager.notice != 0) {
        Panel(Modifier.testTag("delivery-notice")) {
            Text(stringResource(manager.notice), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = fonts.bodyMedium)
            if (!manager.loaded) TextButton(manager::refresh) { Text(stringResource(R.string.delivery_retry)) }
        }
    }
    if (!manager.loaded) {
        if (manager.notice == 0) LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }

    @Composable fun itemCard(item: PlayItem?, installed: Boolean) {
        val key = item?.id ?: ENGINE
        val cached = key in manager.fetched
        val active = manager.active == key
        Panel(Modifier.testTag("delivery-$key")) {
            Text(downloadTitle(item), Modifier.semantics { heading() }, style = fonts.titleMedium)
            if (item == null) {
                if (!installed) Text(stringResource(R.string.delivery_explain_engine), style = fonts.bodyMedium)
            } else if (item.model == null) {
                Text(stringResource(R.string.delivery_explain_laws), style = fonts.bodyMedium)
                Text(sizeLabel(item.bytes), style = fonts.labelMedium)
            } else if (!installed) {
                val space = item.roomNeeded() - (if (cached) item.bytes else 0)
                Text(stringResource(R.string.delivery_need, sizeLabel(space)), style = fonts.bodyMedium)
            }
            if (active) {
                val engine by LocalModels.progress.collectAsState()
                val checked = (engine as? AssistantProgress.Checking)?.percent
                val current = if (manager.progress.phase == DeliveryPhase.Installing &&
                    checked != null && item?.model != null) {
                    manager.progress.copy(bytes = checked.toLong(), total = 100L)
                } else manager.progress
                DownloadStatus(current, manager::cancel) { manager.confirm(approval) }
            } else {
                if (installed) {
                    Text(stringResource(R.string.delivery_installed), Modifier.testTag("installed-$key"),
                        style = fonts.labelLarge, color = colors.primary)
                } else {
                    Button({ prompt = DownloadChoice(key, item, false) },
                        Modifier.fillMaxWidth().testTag("download-$key"), enabled = manager.active == null) {
                        Text(stringResource(if (cached) R.string.delivery_install else R.string.delivery_download))
                    }
                }
                if (key in manager.removable) {
                    TextButton({ prompt = DownloadChoice(key, item, true) },
                        Modifier.fillMaxWidth().testTag("remove-$key"), enabled = manager.active == null) {
                        Text(stringResource(if (item?.model == null) R.string.delivery_remove else R.string.delivery_remove_files))
                    }
                }
            }
        }
    }

    manager.items.singleOrNull { it.id == "laws" }?.let { itemCard(it, it.id in manager.fetched) }
    if (manager.supported.isNotEmpty() || engineAvailable) {
        itemCard(null, engineAvailable)
        if (engineAvailable) {
            val compatible = manager.items.filter { it.model != null && it.model in manager.supported }
            if (compatible.isEmpty() && !inventory.hasFiles && manager.supported.isNotEmpty()) {
                Text(stringResource(R.string.delivery_import), style = fonts.bodyMedium)
            }
            if (inventory.hasFiles || manager.supported.isNotEmpty()) {
                OutlinedButton(manage, Modifier.fillMaxWidth().testTag("delivery-manage"),
                    enabled = manager.active == null) {
                    Text(stringResource(R.string.delivery_manage))
                }
            }
            if (compatible.isNotEmpty()) {
                Text(stringResource(R.string.delivery_models), Modifier.semantics { heading() }, style = fonts.titleMedium)
                for (item in compatible) itemCard(item, inventory.pack == item.model)
            }
        }
    } else {
        Text(stringResource(R.string.delivery_unsupported), style = fonts.bodyMedium)
    }

    prompt?.let { choice ->
        val action = when {
            choice.remove -> R.string.delivery_remove
            choice.key in manager.fetched -> R.string.delivery_install
            else -> R.string.delivery_download
        }
        DecisionDialog(
            onDismissRequest = { prompt = null },
            title = { Text(if (choice.remove || action == R.string.delivery_install) downloadTitle(choice.item)
                else stringResource(R.string.delivery_play)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (choice.remove) {
                        Text(stringResource(if (choice.item?.model == null) R.string.delivery_remove_laws
                            else R.string.delivery_remove_model))
                    } else {
                        if (action == R.string.delivery_download) {
                            Text(downloadTitle(choice.item), style = fonts.titleMedium)
                            choice.item?.let { item ->
                                if (item.model == null) Text(sizeLabel(item.bytes), style = fonts.labelMedium)
                                else Text(stringResource(R.string.delivery_need, sizeLabel(item.roomNeeded())))
                            }
                            Text(stringResource(R.string.delivery_privacy))
                        }
                        if (choice.item?.model != null && inventory.hasFiles) {
                            Text(stringResource(R.string.delivery_replace))
                        }
                    }
                }
            },
            confirmButton = {
                Button({
                    prompt = null
                    if (choice.remove) manager.remove(checkNotNull(choice.item)) else manager.request(choice.key)
                }, Modifier.testTag("confirm-download"), enabled = manager.active == null) {
                    Text(stringResource(action))
                }
            },
            dismissButton = {
                TextButton({ prompt = null }) { Text(stringResource(R.string.delivery_cancel)) }
            }
        )
    }
}

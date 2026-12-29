package gr.myrights.app.ui

import com.google.android.play.core.assetpacks.model.AssetPackStatus as Pack
import com.google.android.play.core.splitinstall.model.SplitInstallSessionStatus as Split
import gr.myrights.app.R

/** Complete packs can be installed. Even one leftover part must be removable. */
internal data class StoredPacks(val complete: Set<String>, val removable: Set<String>)

internal fun storedPacks(items: List<PlayItem>, present: (String) -> Boolean): StoredPacks {
    val complete = mutableSetOf<String>()
    val removable = mutableSetOf<String>()
    for (item in items) {
        val count = item.names.count(present)
        if (count > 0) removable += item.id
        if (count == item.parts.size && count > 0) complete += item.id
    }
    return StoredPacks(complete, removable)
}

internal enum class DeliveryPhase(val label: Int) {
    Queued(R.string.delivery_pending), Fetching(R.string.delivery_progress), Transferring(R.string.delivery_transfer),
    WaitingForWifi(R.string.delivery_wifi), NeedsConsent(R.string.delivery_confirm),
    Installing(R.string.delivery_verifying), Cancelling(R.string.delivery_stopping), Removing(R.string.delivery_removing)
}

internal data class DownloadProgress(val phase: DeliveryPhase, val bytes: Long = 0, val total: Long = 0) {
    val canCancel get() = phase in setOf(DeliveryPhase.Queued, DeliveryPhase.Fetching,
        DeliveryPhase.WaitingForWifi, DeliveryPhase.NeedsConsent, DeliveryPhase.Installing)
    val canConfirm get() = phase == DeliveryPhase.NeedsConsent || phase == DeliveryPhase.WaitingForWifi
}

internal data class PartProgress(val status: Int, val bytes: Long, val total: Long)

// The status of one part must never complete, or consent to, the other parts.
internal class PackProgress(private val names: List<String>) {
    private val rows = mutableMapOf<String, PartProgress>()
    val complete get() = names.all { rows[it]?.status == Pack.COMPLETED }

    fun record(name: String, data: PartProgress) {
        if (name !in names || rows[name]?.status == Pack.COMPLETED) return
        rows[name] = data
    }

    fun current(): DownloadProgress {
        val states = rows.values
        val phase = when {
            states.any { it.status == Pack.REQUIRES_USER_CONFIRMATION } -> DeliveryPhase.NeedsConsent
            states.any { it.status == Pack.WAITING_FOR_WIFI } -> DeliveryPhase.WaitingForWifi
            states.any { it.status == Pack.DOWNLOADING } -> DeliveryPhase.Fetching
            states.any { it.status == Pack.TRANSFERRING } -> DeliveryPhase.Transferring
            else -> DeliveryPhase.Queued
        }
        if (rows.size < names.size || states.any { it.total <= 0L }) return DownloadProgress(phase)
        return DownloadProgress(phase, states.sumOf { it.bytes.coerceIn(0L, it.total) }, states.sumOf { it.total })
    }
}

internal fun splitPhase(status: Int) = when (status) {
    Split.REQUIRES_USER_CONFIRMATION -> DeliveryPhase.NeedsConsent
    Split.DOWNLOADING -> DeliveryPhase.Fetching
    Split.DOWNLOADED, Split.INSTALLING -> DeliveryPhase.Transferring
    Split.CANCELING -> DeliveryPhase.Cancelling
    else -> DeliveryPhase.Queued
}

package gr.myrights.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.work.*
import gr.myrights.app.reminders.DeadlineReminderWorker
import gr.myrights.domain.*
import gr.myrights.rules.ReviewPolicy
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun triggerLabel(key: String, greek: Boolean): String? = when (key) {
    "delivery_date" -> if (greek) "Ημερομηνία παράδοσης" else "Delivery date"
    "knowledge_date" -> if (greek) "Ημερομηνία που λάβατε γνώση" else "Date you became aware"
    "notification_date" -> if (greek) "Ημερομηνία κοινοποίησης" else "Date you were notified"
    "complaint_submitted_date" -> if (greek) "Ημερομηνία υποβολής παραπόνου" else "Complaint submission date"
    "request_received_date" -> if (greek) "Παραλαβή αιτήματος από τον υπεύθυνο" else "Date the controller received your request"
    else -> null
}

private data class WorkLookup(val activeId: String? = null, val failed: Boolean = false)

@Composable
private fun reminderWork(record: CaseRecord, attempt: Int): WorkLookup? {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Reset the initial value too. A replacement must never inherit the previous work's status.
    return key(record.id, record.reminderWorkId, attempt) {
        produceState<WorkLookup?>(null, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                value = null
                try {
                    WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow("deadline_${record.id}")
                        .collect { work ->
                            val current = work.singleOrNull {
                                DeadlineReminderWorker.currentWork(record.reminderWorkId, it.id.toString(), it.state)
                            }
                            value = WorkLookup(current?.id?.toString())
                        }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    value = WorkLookup(failed = true)
                }
            }
        }.value
    }
}

@Composable
internal fun ReminderControls(
    record: CaseRecord, catalog: CatalogPackage, greek: Boolean, pro: Boolean,
    save: (CaseRecord) -> Boolean, upgrade: () -> Unit
) {
    val context = LocalContext.current
    val procedure = catalog.procedureById(record.procedureId)
    if (procedure?.deadlineRule?.isVerified != true && !record.reminderEnabled) return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var attempt by remember(record.id) { mutableIntStateOf(0) }
    // Recheck the Athens day boundary and notification access after returning from Settings.
    val now by produceState(Instant.now(), lifecycle, attempt, catalog.expiresAt) {
        val expiry = runCatching { Instant.parse(catalog.expiresAt) }.getOrNull()
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val tick = Instant.now()
                value = tick
                val nextMinute = 60_000L - Math.floorMod(tick.toEpochMilli(), 60_000L)
                val wait = if (expiry != null && expiry > tick && expiry < tick.plusSeconds(60)) {
                    minOf(nextMinute, Duration.between(tick, expiry).toMillis() + 1L)
                } else nextMinute
                delay(wait)
            }
        }
    }
    val rule = procedure?.takeIf { it.authorityId == record.authorityId && catalog.catalogVersion == record.catalogVersion }
        ?.let { ReviewPolicy.deadline(catalog, it, now) }
    if (rule == null && !record.reminderEnabled) return

    val scope = rememberCoroutineScope()
    var busy by remember(record.id) { mutableStateOf(false) }
    val checking = if (greek) "Έλεγχος υπενθύμισης…" else "Checking reminder…"
    val disabled = if (greek) "Ελέγξτε την άδεια ειδοποιήσεων στις Ρυθμίσεις." else "Check notification access in Settings."
    if (busy) {
        Text(checking, style = fonts.bodyMedium)
        return
    }
    var blocked = false
    if (record.reminderEnabled) {
        val work = reminderWork(record, attempt)
        val due = DeadlineReminderWorker.pendingDueDate(catalog, record, work?.activeId, now)
        blocked = due != null && !DeadlineReminderWorker.notificationsAllowed(context)
        when {
            work == null -> Text(checking, style = fonts.bodyMedium)
            work.failed -> {
                Notice(if (greek) "Δεν ήταν δυνατός ο έλεγχος της υπενθύμισης." else "Could not check the reminder.")
                TextButton({ attempt++ }) { Text(if (greek) "Νέος έλεγχος" else "Check again") }
            }
            blocked -> Notice(disabled)
            due != null -> Text(
                (if (greek) "Εκκρεμεί υπενθύμιση για " else "Reminder pending for ") +
                    due + " · " + rule?.sourceIds.orEmpty().joinToString(), style = fonts.bodyMedium
            )
            else -> Text(if (greek) "Δεν υπάρχει ενεργή υπενθύμιση." else "No active reminder.", style = fonts.bodyMedium)
        }
        TextButton(onClick = {
            if (save(record.copy(reminderEnabled = false, reminderWorkId = null, deadlineVerified = false,
                    deadlineIso = null, updatedAtIso = Instant.now().toString()))) {
                DeadlineReminderWorker.cancel(context, record.id)
            }
        }) {
            Text(if (greek) "Αφαίρεση υπενθύμισης" else "Remove reminder")
        }
        if (work == null || work.failed || (due != null && !blocked)) return
    }

    val trigger = rule?.triggerEvent ?: return
    val label = triggerLabel(trigger, greek) ?: return
    if (!pro) {
        TextButton(upgrade) { Text(if (greek) "Υπενθύμιση προθεσμίας (Pro)" else "Deadline reminder (Pro)") }
        return
    }
    var date by remember(record.id, record.reminderWorkId, trigger) {
        val confirmed = record.facts[trigger]?.takeIf {
            it.key == trigger && it.provenance == FactProvenance.USER_CONFIRMED && validDate(it.value)
        }
        mutableStateOf(confirmed?.value.orEmpty())
    }
    var denied by remember(record.id, record.reminderWorkId, date) { mutableStateOf(false) }
    val candidate = record.copy(facts = record.facts + (trigger to UserFact(trigger, date)))
    val due = if (validDate(date)) ReviewPolicy.dueDate(catalog, candidate, now) else null
    OutlinedTextField(date, { date = it.take(10) }, Modifier.fillMaxWidth(),
        singleLine = true, label = { Text(label) }, supportingText = { Text("YYYY-MM-DD") },
        isError = date.length == 10 && due == null)
    if (due == null) return
    Text((if (greek) "Προθεσμία " else "Due date ") + due + " · " + rule.sourceIds.joinToString())
    if (DeadlineReminderWorker.scheduleTime(catalog, candidate, due, now) == null) {
        Text(if (greek) "Η υπενθύμιση δεν μπορεί να οριστεί με αυτές τις ημερομηνίες."
            else "A reminder is unavailable for these dates.", style = fonts.bodySmall)
        return
    }
    Text(if (greek) "Η συσκευή θα προσπαθήσει να σας ειδοποιήσει τρεις ημέρες νωρίτερα. Ελέγχετε την ημερομηνία ανεξάρτητα."
        else "Android will try to remind you three days earlier. Check the date independently.", style = fonts.bodySmall)
    if (denied && !blocked && !DeadlineReminderWorker.notificationsAllowed(context)) Notice(disabled)
    fun schedule() {
        if (busy) return
        if (!DeadlineReminderWorker.notificationsAllowed(context, createChannel = true)) {
            denied = true
            return
        }
        val confirmedAt = Instant.now()
        val request = DeadlineReminderWorker.request(catalog, candidate, confirmedAt, due)
        if (request == null) {
            attempt++
            return
        }
        if (!save(candidate.copy(reminderWorkId = request.id.toString(), reminderEnabled = true,
                deadlineVerified = true, deadlineIso = due.toString(), updatedAtIso = confirmedAt.toString()))) return
        busy = true
        scope.launch {
            try {
                WorkManager.getInstance(context).enqueueUniqueWork("deadline_${record.id}",
                    ExistingWorkPolicy.REPLACE, request).await()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Re-read the saved ID. The enqueue exception alone cannot prove absence.
                // Never roll back later edits with the pre-enqueue copy of this case.
                attempt++
            } finally {
                busy = false
            }
        }
    }
    // Permission can return after a configuration change or a new selection. Require the same confirmation.
    var awaitingPermission by remember(record.id, record.reminderWorkId, trigger, date, due) { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (awaitingPermission) {
            awaitingPermission = false
            if (allowed) schedule() else denied = true
        }
    }
    OutlinedButton(onClick = {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            awaitingPermission = true
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else schedule()
    }, enabled = !awaitingPermission) {
        Text(if (record.reminderEnabled) {
            if (greek) "Επιβεβαίωση ημερομηνίας και νέα προσπάθεια" else "Confirm date and retry"
        } else if (greek) "Επιβεβαίωση και υπενθύμιση" else "Confirm date and remind me")
    }
}

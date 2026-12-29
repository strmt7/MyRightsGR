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
    "delivery_date" -> if (greek) "Πότε παραλάβατε το προϊόν;" else tr("When did you receive the product?")
    "knowledge_date" -> if (greek) "Πότε μάθατε για το περιστατικό;" else tr("When did you first learn what happened?")
    "notification_date" -> if (greek) "Πότε σας κοινοποιήθηκε η πράξη;" else tr("When were you formally notified of the decision?")
    "complaint_submitted_date" -> if (greek) "Πότε υποβάλατε το παράπονό σας;" else tr("When did you submit your complaint?")
    "statement_requested_date" -> if (greek) "Πότε ζητήσατε τα στοιχεία της οφειλής;" else tr("When did you ask for the debt records?")
    "request_received_date" -> if (greek) "Πότε παρέλαβε ο υπεύθυνος επεξεργασίας το αίτημά σας;" else tr("When did the data controller receive your request?")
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
    val checking = if (greek) "Έλεγχος υπενθύμισης…" else tr("Checking reminder…")
    val disabled = if (greek) "Για να λάβετε υπενθύμιση, επιτρέψτε τις ειδοποιήσεις της εφαρμογής στις Ρυθμίσεις."
        else tr("Allow notifications for this app in Settings to receive reminders.")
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
                Notice(if (greek) "Δεν μπορέσαμε να ελέγξουμε αν η υπενθύμιση είναι ενεργή." else tr("We couldn’t check whether your reminder is active."))
                TextButton({ attempt++ }) { Text(if (greek) "Νέος έλεγχος" else tr("Check again")) }
            }
            blocked -> Notice(disabled)
            due != null -> Text(
                (if (greek) "Η υπενθύμιση είναι ενεργή. Η προθεσμία λήγει στις " else tr("Reminder active. The deadline is ")) +
                    displayDate(due.toString(), greek) + " · " + rule?.sourceIds.orEmpty().joinToString(), style = fonts.bodyMedium
            )
            else -> Text(if (greek) "Δεν υπάρχει ενεργή υπενθύμιση." else tr("No active reminder."), style = fonts.bodyMedium)
        }
        TextButton(onClick = {
            if (save(record.copy(reminderEnabled = false, reminderWorkId = null, deadlineVerified = false,
                    deadlineIso = null, updatedAtIso = Instant.now().toString()))) {
                DeadlineReminderWorker.cancel(context, record.id)
            }
        }) {
            Text(if (greek) "Αφαίρεση υπενθύμισης" else tr("Remove reminder"))
        }
        if (work == null || work.failed || (due != null && !blocked)) return
    }

    val trigger = rule?.triggerEvent ?: return
    val label = triggerLabel(trigger, greek) ?: return
    if (!pro) {
        TextButton(upgrade) { Text(if (greek) "Υπενθύμιση προθεσμίας (Pro)" else tr("Deadline reminder (Pro)")) }
        return
    }
    var date by remember(record.id, record.reminderWorkId, trigger, greek) {
        val confirmed = record.facts[trigger]?.takeIf {
            it.key == trigger && it.provenance == FactProvenance.USER_CONFIRMED && validDate(it.value)
        }
        mutableStateOf(confirmed?.value?.let { displayDate(it, greek) }.orEmpty())
    }
    var denied by remember(record.id, record.reminderWorkId, date) { mutableStateOf(false) }
    val candidate = canonicalDate(date)?.let { iso ->
        record.copy(facts = record.facts + (trigger to UserFact(trigger, iso)))
    }
    val due = candidate?.let { ReviewPolicy.dueDate(catalog, it, now) }
    val invalid = date.isNotEmpty() && due == null
    Text(if (greek) "Υπενθύμιση προθεσμίας" else tr("Deadline reminder"), style = fonts.titleMedium)
    Text(label, style = fonts.titleSmall)
    OutlinedTextField(date, { date = it.take(10) }, Modifier.fillMaxWidth(),
        singleLine = true, label = { Text(if (greek) "Ημερομηνία" else tr("Date")) },
        supportingText = {
            Text(when {
                invalid && candidate != null -> if (greek) "Δεν προκύπτει προθεσμία από αυτή την ημερομηνία."
                    else tr("We can’t calculate a deadline from this date.")
                invalid && greek -> "Ελέγξτε την ημερομηνία. Γράψτε πρώτα την ημέρα, π.χ. 21/3/2026."
                invalid -> tr("Check the date. Enter the day first, for example 21/3/2026.")
                greek -> "Π.χ. 21/3/2026. Αν δεν είστε σίγουροι, αφήστε το κενό."
                else -> tr("Day/month/year, for example 21/3/2026. Leave blank if unsure.")
            })
        },
        isError = invalid)
    if (candidate == null || due == null) return
    Text((if (greek) "Η προθεσμία λήγει στις " else tr("The deadline is ")) + displayDate(due.toString(), greek) + " · " + rule.sourceIds.joinToString())
    if (DeadlineReminderWorker.scheduleTime(catalog, candidate, due, now) == null) {
        Text(if (greek) "Δεν μπορείτε να ορίσετε υπενθύμιση για αυτή την προθεσμία."
            else tr("You can’t set a reminder for this deadline."), style = fonts.bodySmall)
        return
    }
    Text(if (greek) "Μπορείτε να ορίσετε υπενθύμιση τρεις ημέρες πριν από τη λήξη της προθεσμίας. Σημειώστε και εσείς την ημερομηνία, γιατί η ειδοποίηση μπορεί να μη φτάσει."
        else tr("You can set a reminder for three days before the deadline. Keep a note of the date in case the notification doesn’t arrive."), style = fonts.bodySmall)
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
            if (greek) "Επιβεβαίωση ημερομηνίας και νέα προσπάθεια" else tr("Confirm date and try again")
        } else if (greek) "Επιβεβαίωση ημερομηνίας και ορισμός υπενθύμισης" else tr("Confirm date and set reminder"))
    }
}

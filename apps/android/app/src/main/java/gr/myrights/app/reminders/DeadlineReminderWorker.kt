package gr.myrights.app.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import gr.myrights.app.MyRightsApplication
import gr.myrights.app.R
import gr.myrights.domain.CaseRecord
import gr.myrights.domain.CatalogPackage
import gr.myrights.rules.ReviewPolicy
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** WorkManager receives only the opaque case ID. Recheck the vault at execution. */
class DeadlineReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val caseId = inputData.getString(CASE_ID) ?: return Result.failure()
        val app = applicationContext as MyRightsApplication
        val allowed = runCatching {
            val record = app.vaultStore.loadCases().singleOrNull { it.id == caseId } ?: return Result.success()
            shouldNotify(app.catalogRepository.loadActiveCatalog(), record, id.toString(), Instant.now())
        }.getOrElse { return Result.failure() }
        if (!allowed || isStopped) return Result.success()
        if (!notificationsAllowed(app)) return Result.failure()
        val notification = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(ContextCompat.getString(app, R.string.app_name))
            .setContentText(ContextCompat.getString(app, R.string.reminder_body))
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setAutoCancel(true)
            .build()
        return try {
            app.getSystemService(NotificationManager::class.java).notify(caseId, 1, notification)
            Result.success()
        } catch (_: SecurityException) {
            Result.failure()
        }
    }

    companion object {
        private const val CHANNEL = "myrights_deadlines"
        private const val CASE_ID = "case_id"

        internal fun notificationsAllowed(context: Context, createChannel: Boolean = false): Boolean {
            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return false
            val manager = context.getSystemService(NotificationManager::class.java)
            if (createChannel) manager.createNotificationChannel(NotificationChannel(
                CHANNEL, ContextCompat.getString(context, R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT))
            val channel = manager.getNotificationChannel(CHANNEL) ?: return false
            return manager.areNotificationsEnabled() && channel.importance != NotificationManager.IMPORTANCE_NONE
        }

        private fun target(due: LocalDate) = due.minusDays(3).atTime(9, 0).atZone(ReviewPolicy.zone).toInstant()

        internal fun currentWork(savedId: String?, workId: String, state: WorkInfo.State): Boolean =
            !savedId.isNullOrBlank() && savedId == workId && !state.isFinished

        /** The UI supplies only the matching unfinished WorkManager ID. Recheck all stored claims. */
        internal fun pendingDueDate(
            catalog: CatalogPackage, record: CaseRecord, workId: String?, now: Instant
        ): LocalDate? {
            if (workId.isNullOrBlank() || !record.reminderEnabled ||
                record.reminderWorkId != workId || !record.deadlineVerified) return null
            val due = ReviewPolicy.dueDate(catalog, record, now) ?: return null
            if (record.deadlineIso != due.toString() || !now.atZone(ReviewPolicy.zone).toLocalDate().isBefore(due)) {
                return null
            }
            val at = target(due)
            if (now.isBefore(at) && ReviewPolicy.dueDate(catalog, record, at) != due) return null
            return due
        }

        internal fun shouldNotify(catalog: CatalogPackage, record: CaseRecord, workId: String, now: Instant): Boolean {
            val due = pendingDueDate(catalog, record, workId, now) ?: return false
            return !now.isBefore(target(due))
        }

        internal fun scheduleTime(
            catalog: CatalogPackage, record: CaseRecord, due: LocalDate, now: Instant
        ): Instant? {
            val at = target(due)
            return at.takeIf {
                it.isAfter(now) && ReviewPolicy.dueDate(catalog, record, now) == due &&
                    ReviewPolicy.dueDate(catalog, record, it) == due
            }
        }

        internal fun request(
            catalog: CatalogPackage, record: CaseRecord, now: Instant,
            expectedDue: LocalDate? = ReviewPolicy.dueDate(catalog, record, now)
        ): OneTimeWorkRequest? {
            val at = scheduleTime(catalog, record, expectedDue ?: return null, now) ?: return null
            return OneTimeWorkRequestBuilder<DeadlineReminderWorker>()
                // Rounding down a fractional millisecond could run before the delivery window.
                .setInitialDelay(Duration.between(now, at).toMillis() + 1L, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf(CASE_ID to record.id)).build()
        }

        fun cancel(context: Context, caseId: String) {
            WorkManager.getInstance(context).cancelUniqueWork("deadline_$caseId")
            context.getSystemService(NotificationManager::class.java).cancel(caseId, 1)
        }
    }
}

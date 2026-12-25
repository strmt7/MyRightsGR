package gr.myrights.app.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * 100% on-device deadline reminder using Android WorkManager.
 * Zero push server, zero remote tokens.
 */
class DeadlineReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {

    override fun doWork(): Result {
        val title = inputData.getString("title") ?: "MyRightsGR / Δικαιώματα"
        val message = inputData.getString("message") ?: return Result.failure()
        val channelId = "myrights_deadlines"

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            channelId,
            "Deadline Reminders",
            NotificationManager.IMPORTANCE_HIGH
        )
        manager.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .build()

        manager.notify(title.hashCode(), notification)
        return Result.success()
    }

    companion object {
        fun scheduleIfVerified(
            context: Context,
            caseId: String,
            caseTitle: String,
            dueDate: LocalDate,
            isVerified: Boolean
        ): Boolean {
            if (!isVerified) return false
            val remindAt = dueDate.minusDays(3).atStartOfDay(ZoneId.systemDefault()).toInstant()
            val delay = Duration.between(java.time.Instant.now(), remindAt).toMillis()
            if (delay <= 0L) return false

            val req = OneTimeWorkRequestBuilder<DeadlineReminderWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(
                    Data.Builder()
                        .putString("title", caseTitle)
                        .putString("message", "Upcoming verified deadline: $dueDate")
                        .build()
                )
                .build()

            WorkManager.getInstance(context)
                .enqueueUniqueWork("deadline_$caseId", ExistingWorkPolicy.REPLACE, req)
            return true
        }
    }
}

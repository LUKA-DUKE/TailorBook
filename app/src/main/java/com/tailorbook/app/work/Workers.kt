package com.tailorbook.app.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tailorbook.app.MainActivity
import com.tailorbook.app.R
import com.tailorbook.app.data.SettingsRepository
import com.tailorbook.app.data.TailorRepository
import com.tailorbook.app.data.backup.BackupManager
import com.tailorbook.app.data.db.AppDatabase
import com.tailorbook.app.domain.Dates
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

object Notifications {
    const val CHANNEL_REMINDERS = "reminders"
    const val CHANNEL_BACKUP = "backup"
    const val EXTRA_FILTER = "filter"

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_DEFAULT)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_BACKUP, context.getString(R.string.channel_backup), NotificationManager.IMPORTANCE_LOW)
        )
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun openAppIntent(context: Context, filter: String?): PendingIntent {
        val i = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            filter?.let { putExtra(EXTRA_FILTER, it) }
        }
        return PendingIntent.getActivity(context, filter.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    @Suppress("MissingPermission")
    fun post(context: Context, id: Int, channel: String, title: String, text: String, filter: String?) {
        if (!canPost(context)) return
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppIntent(context, filter))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }
}

/** Once a day: one grouped notification for orders due within 2 days or overdue. */
@HiltWorker
class DailyReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val repo: TailorRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val s = settings.current()
        // Housekeeping: remove photos left over from cancelled entries.
        runCatching {
            val extra = setOfNotNull(s.logoPath) + DraftPhotos.fromDraft(repo.getDraft(DraftPhotos.ENTRY_KEY))
            repo.cleanOrphanPhotos(extra)
        }
        if (!s.remindersEnabled) return Result.success()

        val today = Dates.today()
        val due = db.orders().dueUntil(today + 2)
        if (due.isEmpty()) return Result.success()
        val overdue = due.count { it.deliveryDate < today }
        val soon = due.size - overdue
        val ctx = applicationContext
        val title = ctx.resources.getQuantityString(R.plurals.notif_due_title, due.size, due.size)
        val parts = buildList {
            if (soon > 0) add(ctx.resources.getQuantityString(R.plurals.notif_due_soon, soon, soon))
            if (overdue > 0) add(ctx.resources.getQuantityString(R.plurals.notif_overdue, overdue, overdue))
        }.joinToString(" · ")
        val names = due.take(5).joinToString(", ") { "${it.customerName} (${Dates.format(it.deliveryDate)})" }
        Notifications.post(ctx, 1001, Notifications.CHANNEL_REMINDERS, title, "$parts\n$names",
            if (overdue > 0) "OVERDUE" else "DUE_WEEK")
        return Result.success()
    }
}

/** Weekly local backup to the folder chosen in Settings. No network constraint. */
@HiltWorker
class AutoBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val settings: SettingsRepository,
    private val backup: BackupManager,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val s = settings.current()
        if (!s.autoBackupEnabled) return Result.success()
        val ok = s.autoBackupTreeUri?.let { runCatching { backup.autoBackup(Uri.parse(it)) }.getOrDefault(false) } ?: false
        if (!ok) {
            val ctx = applicationContext
            Notifications.post(ctx, 1002, Notifications.CHANNEL_BACKUP,
                ctx.getString(R.string.notif_backup_failed_title), ctx.getString(R.string.notif_backup_failed_text), "SETTINGS")
        }
        return Result.success()
    }
}

object WorkScheduler {
    private const val REMINDER = "daily_reminder"
    private const val AUTO_BACKUP = "weekly_backup"

    fun scheduleReminders(context: Context, hour: Int, replace: Boolean = false) {
        val now = LocalDateTime.now()
        var next = now.withHour(hour).withMinute(0).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next).toMinutes()
        val req = PeriodicWorkRequestBuilder<DailyReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delay, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            REMINDER,
            if (replace) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP,
            req,
        )
    }

    fun scheduleAutoBackup(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) { wm.cancelUniqueWork(AUTO_BACKUP); return }
        val req = PeriodicWorkRequestBuilder<AutoBackupWorker>(7, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).build())
            .setInitialDelay(1, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(AUTO_BACKUP, ExistingPeriodicWorkPolicy.KEEP, req)
    }
}

/** Reads photo names out of a saved draft so cleanup never deletes them. */
object DraftPhotos {
    const val ENTRY_KEY = "entry"
    fun fromDraft(json: String?): Set<String> {
        if (json.isNullOrBlank()) return emptySet()
        return Regex("\"(?:photo|fabricPhoto|stylePhoto)\"\\s*:\\s*\"([^\"]+)\"").findAll(json).map { it.groupValues[1] }.toSet()
    }
}

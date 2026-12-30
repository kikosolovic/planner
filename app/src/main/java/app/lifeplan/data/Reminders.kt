package app.lifeplan.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.lifeplan.MainActivity
import app.lifeplan.R
import app.lifeplan.rules.Plan
import app.lifeplan.rules.Task
import app.lifeplan.rules.Words
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** One notice a day at the chosen time, only when something is overdue, due today or due tomorrow. */
object Reminders {
    private const val WORK = "daily-reminder"
    private const val CHANNEL = "reminders"
    private const val NOTICE = 1

    /** The tasks a notice names: overdue first, then today, then tomorrow. */
    fun dueSoon(plan: Plan, today: LocalDate): List<Task> = plan.tasks
        .filter { !it.finished && it.due != null && !it.due.isAfter(today.plusDays(1)) }
        .sortedWith(compareBy<Task>({ it.due }, { it.made }))

    /** Words for the notice: a title and the names. */
    fun words(tasks: List<Task>, today: LocalDate): Pair<String, String> {
        val overdue = tasks.count { it.due!! < today }
        val now = tasks.count { it.due == today }
        val next = tasks.count { it.due == today.plusDays(1) }
        val parts = buildList {
            if (overdue > 0) add("$overdue overdue")
            if (now > 0) add("$now due today")
            if (next > 0) add("$next due tomorrow")
        }
        return Words.list(parts).replaceFirstChar { it.uppercase() } to Words.list(tasks.map { it.title })
    }

    fun delayUntil(now: LocalDateTime, hour: Int, minute: Int): Duration {
        var next = now.toLocalDate().atTime(LocalTime.of(hour, minute))
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next)
    }

    /** Plans the next notice; [replace] when the time or the switch changed. */
    fun schedule(context: Context, on: Boolean, hour: Int, minute: Int, replace: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!on) { wm.cancelUniqueWork(WORK); return }
        val delay = delayUntil(LocalDateTime.now(), hour, minute)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .build()
        wm.enqueueUniqueWork(WORK, if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
    }

    /** From the worker itself: the next day's notice goes after this one ends. */
    internal fun scheduleNext(context: Context, hour: Int, minute: Int) {
        val delay = delayUntil(LocalDateTime.now().plusMinutes(1), hour, minute).plusMinutes(1)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(context: Context, title: String, text: String) {
        if (!canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_TASKS, true)
        val tap = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notice = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTICE, notice)
        } catch (_: SecurityException) {
        }
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = Settings(applicationContext).current()
        if (!settings.remindersOn) return Result.success()
        val today = LocalDate.now()
        val tasks = Reminders.dueSoon(PlanStore.get(applicationContext).readPlan(), today)
        if (tasks.isNotEmpty()) {
            val (title, text) = Reminders.words(tasks, today)
            Reminders.show(applicationContext, title, text)
        }
        Reminders.scheduleNext(applicationContext, settings.hour, settings.minute)
        return Result.success()
    }
}

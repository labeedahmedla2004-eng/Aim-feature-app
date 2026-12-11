package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

object OfflineReminderScheduler {
    const val CHANNEL_ID = "vanguard_offline_reminders"
    const val EXTRA_REMINDER_TYPE = "reminder_type"
    const val TYPE_DAILY = "daily"
    const val TYPE_STREAK = "streak"

    private const val REQ_DAILY = 3001
    private const val REQ_STREAK = 3002

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.reminder_notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.reminder_notification_channel_desc)
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun scheduleReminders(
        context: Context,
        dailyEnabled: Boolean,
        hour: Int,
        minute: Int,
        streakAlertsEnabled: Boolean
    ) {
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val dailyIntent = PendingIntent.getBroadcast(
            context,
            REQ_DAILY,
            Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_REMINDER_TYPE, TYPE_DAILY),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        if (dailyEnabled) {
            val trigger = nextOccurrenceMillis(hour, minute)
            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                trigger,
                AlarmManager.INTERVAL_DAY,
                dailyIntent
            )
        } else {
            alarmManager.cancel(dailyIntent)
        }

        val streakIntent = PendingIntent.getBroadcast(
            context,
            REQ_STREAK,
            Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_REMINDER_TYPE, TYPE_STREAK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        if (streakAlertsEnabled) {
            val eveningTrigger = nextOccurrenceMillis(21, 15)
            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                eveningTrigger,
                AlarmManager.INTERVAL_DAY,
                streakIntent
            )
        } else {
            alarmManager.cancel(streakIntent)
        }
    }

    fun sendNotificationNow(context: Context, title: String, body: String, notificationId: Int = 5001) {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val tapIntent = PendingIntent.getActivity(
            context,
            500,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(tapIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    private fun nextOccurrenceMillis(hour: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(now)) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = intent.getStringExtra(OfflineReminderScheduler.EXTRA_REMINDER_TYPE)
            ?: OfflineReminderScheduler.TYPE_DAILY

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = UserPreferencesRepository(context.applicationContext).preferencesFlow.first()
                when (type) {
                    OfflineReminderScheduler.TYPE_STREAK -> {
                        if (prefs.streakAlertsEnabled &&
                            prefs.currentStreakDays > 0 &&
                            prefs.sessionsCompletedToday == 0
                        ) {
                            OfflineReminderScheduler.sendNotificationNow(
                                context = context,
                                title = "Protect Your ${prefs.currentStreakDays}-Day Aim Streak",
                                body = "Run one quick 30-second offline drill tonight to keep your muscle memory streak alive.",
                                notificationId = 5002
                            )
                        }
                    }
                    else -> {
                        if (prefs.reminderEnabled && prefs.sessionsCompletedToday < prefs.dailyGoalSessions) {
                            val remaining = prefs.dailyGoalSessions - prefs.sessionsCompletedToday
                            OfflineReminderScheduler.sendNotificationNow(
                                context = context,
                                title = "Time for Your Daily Aim Warmup",
                                body = "$remaining drill${if (remaining == 1) "" else "s"} left to hit today's goal (${prefs.currentStreakDays}d streak).",
                                notificationId = 5001
                            )
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = UserPreferencesRepository(context.applicationContext).preferencesFlow.first()
                OfflineReminderScheduler.scheduleReminders(
                    context = context,
                    dailyEnabled = prefs.reminderEnabled,
                    hour = prefs.reminderHour,
                    minute = prefs.reminderMinute,
                    streakAlertsEnabled = prefs.streakAlertsEnabled
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}

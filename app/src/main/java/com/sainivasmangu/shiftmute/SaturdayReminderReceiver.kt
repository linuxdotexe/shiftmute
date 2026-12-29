package com.sainivasmangu.shiftmute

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
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId

class SaturdayReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                scheduleSaturdayReminder(context)
            }

            ACTION_SET_NEXT_WEEK_SHIFT -> {
                val shiftRaw = intent.getStringExtra(EXTRA_SHIFT_NAME) ?: return
                val shift = ShiftType.fromNameOrValue(shiftRaw) ?: return
                val pendingResult = goAsync()
                try {
                    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_NEXT_WEEK_SHIFT, shift.name)
                        .apply()
                    NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
                } finally {
                    pendingResult.finish()
                }
            }

            ACTION_SATURDAY_REMINDER, null -> {
                ensureChannel(context)
                showReminderNotification(context)
                scheduleSaturdayReminder(context)
            }
        }
    }

    private fun showReminderNotification(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        fun shiftAction(shift: ShiftType, requestCode: Int): NotificationCompat.Action {
            val actionIntent = Intent(context, SaturdayReminderReceiver::class.java).apply {
                action = ACTION_SET_NEXT_WEEK_SHIFT
                putExtra(EXTRA_SHIFT_NAME, shift.name)
            }
            val actionPendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                actionIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            return NotificationCompat.Action.Builder(0, shift.label, actionPendingIntent).build()
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Which shift next week?")
            .setContentText("Pick A, B, C, or General for Monday's handover.")
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(shiftAction(ShiftType.A, REQUEST_CODE_SHIFT_A))
            .addAction(shiftAction(ShiftType.B, REQUEST_CODE_SHIFT_B))
            .addAction(shiftAction(ShiftType.C, REQUEST_CODE_SHIFT_C))
            .addAction(shiftAction(ShiftType.GENERAL, REQUEST_CODE_SHIFT_GENERAL))
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val PREFS_NAME = "shiftmute_prefs"
        const val KEY_NEXT_WEEK_SHIFT = "next_week_shift"

        const val CHANNEL_ID = "shift_reminder_channel"
        const val NOTIFICATION_ID = 4001

        const val ACTION_SATURDAY_REMINDER = "com.sainivasmangu.shiftmute.ACTION_SATURDAY_REMINDER"
        const val ACTION_SET_NEXT_WEEK_SHIFT = "com.sainivasmangu.shiftmute.ACTION_SET_NEXT_WEEK_SHIFT"
        const val EXTRA_SHIFT_NAME = "extra_shift_name"

        private const val REQUEST_CODE_ALARM = 4100
        private const val REQUEST_CODE_OPEN_APP = 4101
        private const val REQUEST_CODE_SHIFT_A = 4102
        private const val REQUEST_CODE_SHIFT_B = 4103
        private const val REQUEST_CODE_SHIFT_C = 4104
        private const val REQUEST_CODE_SHIFT_GENERAL = 4105

        fun getSavedNextWeekShift(context: Context): ShiftType? {
            val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_NEXT_WEEK_SHIFT, null)
            return ShiftType.fromNameOrValue(raw)
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Shift Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Saturday 6:00 PM prompt to choose next week's shift"
                }
                manager?.createNotificationChannel(channel)
            }
        }

        fun scheduleSaturdayReminder(context: Context) {
            val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
            val triggerAtMs = nextSaturdaySixPmEpochMs(LocalDateTime.now(), ZoneId.systemDefault())
            val pendingIntent = alarmPendingIntent(context)
            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                triggerAtMs,
                AlarmManager.INTERVAL_DAY * 7,
                pendingIntent
            )
        }

        fun triggerTestReminder(context: Context) {
            val intent = Intent(context, SaturdayReminderReceiver::class.java).apply {
                action = ACTION_SATURDAY_REMINDER
            }
            context.sendBroadcast(intent)
        }

        private fun alarmPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, SaturdayReminderReceiver::class.java).apply {
                action = ACTION_SATURDAY_REMINDER
            }
            return PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_ALARM,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        internal fun nextSaturdaySixPmEpochMs(now: LocalDateTime, zoneId: ZoneId): Long {
            val daysUntilSaturday = ((DayOfWeek.SATURDAY.value - now.dayOfWeek.value + 7) % 7)
            var candidate = now.toLocalDate()
                .plusDays(daysUntilSaturday.toLong())
                .atTime(18, 0)
            if (!candidate.isAfter(now)) {
                candidate = candidate.plusWeeks(1)
            }
            return candidate.atZone(zoneId).toInstant().toEpochMilli()
        }
    }
}
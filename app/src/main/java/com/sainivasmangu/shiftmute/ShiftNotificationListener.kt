package com.sainivasmangu.shiftmute

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

class ShiftNotificationListener : NotificationListenerService() {

    private lateinit var scheduleDataStore: ScheduleDataStore

    override fun onCreate() {
        super.onCreate()
        scheduleDataStore = ScheduleDataStore(this)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        scheduleDataStore.promoteNextWeekShiftIfMonday()
        SaturdayReminderReceiver.ensureChannel(this)
        SaturdayReminderReceiver.scheduleSaturdayReminder(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName ?: return
        if (!AppScanner.isTargetPackage(packageName)) return

        val flags = sbn.notification.flags
        val isOngoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0
        if (isOngoing || isGroupSummary) return

        scheduleDataStore.promoteNextWeekShiftIfMonday()
        val now = LocalDateTime.now(ZoneId.systemDefault())
        val decision = scheduleDataStore.evaluateState(now = now)
        if (decision.state != NotificationState.MUTED) return

        val extras = sbn.notification.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val appLabel = resolveAppLabel(packageName)
        val postedAtMs = if (sbn.postTime > 0L) sbn.postTime else System.currentTimeMillis()

        val entry = MutedNotificationEntry(
            id = UUID.randomUUID().toString(),
            packageName = packageName,
            appLabel = appLabel,
            title = title,
            text = text,
            postedAtEpochMs = postedAtMs
        )

        recordMutedEntry(entry, nowMs = now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())

        try {
            cancelNotification(sbn.key)
        } catch (_: SecurityException) {
            // Ignore if listener is mid-disconnect
        }
    }

    private fun resolveAppLabel(packageName: String): String {
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            packageName
        }
    }

    private fun recordMutedEntry(entry: MutedNotificationEntry, nowMs: Long) {
        synchronized(LOG_LOCK) {
            val file = logFile()
            val existing = readEntries(file)
            val cutoffMs = nowMs - TWELVE_HOURS_MS
            val dedupWindowMs = TWO_MINUTES_MS

            val pruned = existing.filter { it.postedAtEpochMs >= cutoffMs }
            val isDuplicate = pruned.any { existingItem ->
                existingItem.packageName == entry.packageName &&
                        existingItem.title == entry.title &&
                        existingItem.text == entry.text &&
                        kotlin.math.abs(entry.postedAtEpochMs - existingItem.postedAtEpochMs) <= dedupWindowMs
            }
            if (isDuplicate) return

            val updated = (listOf(entry) + pruned)
                .sortedByDescending { it.postedAtEpochMs }
                .take(MAX_ENTRIES)

            writeEntries(file, updated)
        }
    }

    private fun logFile(): File = File(filesDir, LOG_FILE_NAME)

    private fun readEntries(file: File): List<MutedNotificationEntry> {
        if (!file.exists()) return emptyList()
        return try {
            val array = JSONArray(file.readText())
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(
                        MutedNotificationEntry(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            packageName = obj.optString("packageName", ""),
                            appLabel = obj.optString("appLabel", ""),
                            title = obj.optString("title", ""),
                            text = obj.optString("text", ""),
                            postedAtEpochMs = obj.optLong("postedAtEpochMs", Instant.now().toEpochMilli())
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeEntries(file: File, entries: List<MutedNotificationEntry>) {
        val array = JSONArray()
        entries.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("packageName", item.packageName)
                    put("appLabel", item.appLabel)
                    put("title", item.title)
                    put("text", item.text)
                    put("postedAtEpochMs", item.postedAtEpochMs)
                }
            )
        }
        file.writeText(array.toString())
    }

    companion object {
        private const val LOG_FILE_NAME = "muted_notifications_v1.json"
        private const val TWELVE_HOURS_MS = 12L * 60L * 60L * 1000L
        private const val TWO_MINUTES_MS = 2L * 60L * 1000L
        private const val MAX_ENTRIES = 500
        private val LOG_LOCK = Any()
    }
}
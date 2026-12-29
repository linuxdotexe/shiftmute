package com.sainivasmangu.shiftmute

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

data class ShiftScheduleState(
    val currentShift: ShiftType = ShiftType.GENERAL,
    val nextWeekShift: ShiftType? = null,
    val compOffStartEpochMs: Long? = null,
    val compOffEndEpochMs: Long? = null,
    val isMasterEnabled: Boolean = true,
    val lastPromotedWeekKey: String = ""
) {
    fun hasActiveCompOff(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        val start = compOffStartEpochMs ?: return false
        val end = compOffEndEpochMs ?: return false
        return end > start && nowEpochMs in start..end
    }
}

data class ShiftEvaluationResult(
    val state: NotificationState,
    val activeShift: ShiftType,
    val untilLabel: String,
    val reason: String
)

data class MutedNotificationEntry(
    val id: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postedAtEpochMs: Long
) {
    fun formattedDate(zoneId: ZoneId = ZoneId.systemDefault()): LocalDate {
        return Instant.ofEpochMilli(postedAtEpochMs).atZone(zoneId).toLocalDate()
    }

    fun formattedDateTime(zoneId: ZoneId = ZoneId.systemDefault()): LocalDateTime {
        return Instant.ofEpochMilli(postedAtEpochMs).atZone(zoneId).toLocalDateTime()
    }
}
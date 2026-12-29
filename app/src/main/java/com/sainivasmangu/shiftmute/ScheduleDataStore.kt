package com.sainivasmangu.shiftmute

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

class ScheduleDataStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(readState())
    val state: StateFlow<ShiftScheduleState> = _state.asStateFlow()

    fun currentState(): ShiftScheduleState = _state.value

    fun setCurrentShift(shift: ShiftType) {
        prefs.edit().putString(KEY_CURRENT_SHIFT, shift.name).apply()
        refresh()
    }

    fun setNextWeekShift(shift: ShiftType?) {
        prefs.edit().apply {
            if (shift == null) remove(KEY_NEXT_WEEK_SHIFT)
            else putString(KEY_NEXT_WEEK_SHIFT, shift.name)
        }.apply()
        refresh()
    }

    fun setMasterEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MASTER_ENABLED, enabled).apply()
        refresh()
    }

    fun setCompOffWindow(startEpochMs: Long?, endEpochMs: Long?) {
        prefs.edit().apply {
            if (startEpochMs == null || endEpochMs == null) {
                remove(KEY_COMP_OFF_START)
                remove(KEY_COMP_OFF_END)
            } else {
                putLong(KEY_COMP_OFF_START, startEpochMs)
                putLong(KEY_COMP_OFF_END, endEpochMs)
            }
        }.apply()
        refresh()
    }

    fun promoteNextWeekShiftIfMonday(now: LocalDateTime = LocalDateTime.now()) {
        val current = readState()
        val next = current.nextWeekShift ?: return
        if (now.dayOfWeek != DayOfWeek.MONDAY) return

        val weekKey = "${now.year}-W${now.dayOfYear / 7}"
        if (current.lastPromotedWeekKey == weekKey) return

        prefs.edit()
            .putString(KEY_CURRENT_SHIFT, next.name)
            .remove(KEY_NEXT_WEEK_SHIFT)
            .putString(KEY_LAST_PROMOTED_WEEK, weekKey)
            .apply()
        refresh()
    }

    fun evaluateState(
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ShiftEvaluationResult {
        val current = readState()
        val shift = current.currentShift

        if (!current.isMasterEnabled) {
            return ShiftEvaluationResult(
                state = NotificationState.ALLOWED,
                activeShift = shift,
                untilLabel = "Master mute off",
                reason = "Muted alerts disabled"
            )
        }

        val nowMs = now.atZone(zoneId).toInstant().toEpochMilli()
        if (current.hasActiveCompOff(nowMs)) {
            val endText = Instant.ofEpochMilli(current.compOffEndEpochMs!!)
                .atZone(zoneId)
                .toLocalTime()
            return ShiftEvaluationResult(
                state = NotificationState.ALLOWED,
                activeShift = shift,
                untilLabel = "Comp-off until $endText",
                reason = "Compensatory-off override"
            )
        }

        if (isInSundayFullMuteWindow(now, shift)) {
            val mondayStart = nextMondayShiftStart(now, shift)
            return ShiftEvaluationResult(
                state = NotificationState.MUTED,
                activeShift = shift,
                untilLabel = "Mon ${mondayStart.toLocalTime()}",
                reason = "Sunday full mute"
            )
        }

        val muted = !isWithinShiftWindow(now, shift)
        val untilText = if (muted) {
            "Shift ends ${shift.endTime}"
        } else {
            "Next shift ${shift.startTime}"
        }
        return ShiftEvaluationResult(
            state = if (muted) NotificationState.MUTED else NotificationState.ALLOWED,
            activeShift = shift,
            untilLabel = untilText,
            reason = if (muted) "Shift ${shift.label} active" else "Outside shift window"
        )
    }

    fun refresh() {
        _state.value = readState()
    }

    private fun readState(): ShiftScheduleState {
        val currentShift = ShiftType.fromNameOrValue(prefs.getString(KEY_CURRENT_SHIFT, null))
            ?: ShiftType.GENERAL
        val nextWeekShift = ShiftType.fromNameOrValue(prefs.getString(KEY_NEXT_WEEK_SHIFT, null))
        val compOffStart = prefs.getLong(KEY_COMP_OFF_START, -1L).takeIf { it >= 0L }
        val compOffEnd = prefs.getLong(KEY_COMP_OFF_END, -1L).takeIf { it >= 0L }
        val masterEnabled = prefs.getBoolean(KEY_MASTER_ENABLED, true)
        val lastPromoted = prefs.getString(KEY_LAST_PROMOTED_WEEK, "") ?: ""

        return ShiftScheduleState(
            currentShift = currentShift,
            nextWeekShift = nextWeekShift,
            compOffStartEpochMs = compOffStart,
            compOffEndEpochMs = compOffEnd,
            isMasterEnabled = masterEnabled,
            lastPromotedWeekKey = lastPromoted
        )
    }

    private fun isWithinShiftWindow(now: LocalDateTime, shift: ShiftType): Boolean {
        val time = now.toLocalTime()
        val start = shift.startTime
        val end = shift.endTime
        return if (!shift.isOvernight && start.isBefore(end)) {
            !time.isBefore(start) && time.isBefore(end)
        } else {
            !time.isBefore(start) || time.isBefore(end)
        }
    }

    private fun isInSundayFullMuteWindow(now: LocalDateTime, shift: ShiftType): Boolean {
        val saturday = now.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY)).toLocalDate()
        val saturdayEnd = saturday.atTime(shift.endTime).let {
            if (shift.isOvernight || !shift.endTime.isAfter(shift.startTime)) it.plusDays(1) else it
        }
        val mondayStart = saturday.plusDays(2).atTime(shift.startTime)
        return !now.isBefore(saturdayEnd) && now.isBefore(mondayStart)
    }

    private fun nextMondayShiftStart(now: LocalDateTime, shift: ShiftType): LocalDateTime {
        val monday = now.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY)).toLocalDate()
        val candidate = monday.atTime(shift.startTime)
        return if (candidate.isAfter(now)) candidate else candidate.plusWeeks(1)
    }

    companion object {
        private const val PREFS_NAME = "shiftmute_schedule_prefs"
        private const val KEY_CURRENT_SHIFT = "current_shift"
        private const val KEY_NEXT_WEEK_SHIFT = "next_week_shift"
        private const val KEY_MASTER_ENABLED = "master_enabled"
        private const val KEY_COMP_OFF_START = "comp_off_start"
        private const val KEY_COMP_OFF_END = "comp_off_end"
        private const val KEY_LAST_PROMOTED_WEEK = "last_promoted_week"
    }
}
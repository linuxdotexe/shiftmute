package com.sainivasmangu.shiftmute

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object ShiftTime {
    fun today(): LocalDate = LocalDate.now(ZoneId.systemDefault())
    fun now(): LocalDateTime = LocalDateTime.now(ZoneId.systemDefault())
    fun timeOf(hour: Int, minute: Int = 0): LocalTime = LocalTime.of(hour, minute)
    fun isSunday(date: LocalDate = today()): Boolean = date.dayOfWeek == DayOfWeek.SUNDAY
}
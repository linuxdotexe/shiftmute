package com.sainivasmangu.shiftmute

data class Shift(
    val shiftId: String,
    val shiftName: String,
    val startTime: Long,
    val endTime: Long,
    val dayOfWeek: Int,
    val date: Long,
    val isOvertime: Boolean = false,
    val isWorking: Boolean = false,
    val appPackage: String = "",
    val muteDuration: Long = 0L
)

package com.sainivasmangu.shiftmute

import java.time.LocalTime

enum class NotificationState {
    ALLOWED,
    MUTED
}

data class NotificationEvaluation(
    val state: NotificationState,
    val untilLabel: String,
    val reason: String
)

enum class ShiftType(
    val label: String,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val isOvernight: Boolean = false
) {
    A(
        label = "A",
        startTime = LocalTime.of(7, 0),
        endTime = LocalTime.of(15, 0)
    ),
    B(
        label = "B",
        startTime = LocalTime.of(15, 0),
        endTime = LocalTime.of(23, 0)
    ),
    C(
        label = "C",
        startTime = LocalTime.of(23, 0),
        endTime = LocalTime.of(7, 0),
        isOvernight = true
    ),
    GENERAL(
        label = "General",
        startTime = LocalTime.of(8, 30),
        endTime = LocalTime.of(17, 30)
    );

    companion object {
        fun fromNameOrValue(raw: String?): ShiftType? {
            if (raw.isNullOrBlank()) return null
            return when (raw.trim().uppercase()) {
                "A", "MORNING" -> A
                "B", "AFTERNOON" -> B
                "C", "NIGHT" -> C
                "GENERAL", "G" -> GENERAL
                else -> null
            }
        }
    }
}
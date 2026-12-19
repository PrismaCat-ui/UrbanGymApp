package com.example.gymlog.ui.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

fun LocalDate.toEpochMillis(): Long =
    atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

fun Long.toLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

fun formatDate(date: LocalDate): String {
    val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    return date.format(fmt)
}

fun formatDate(millis: Long): String = formatDate(millis.toLocalDate())

fun formatDateTime(millis: Long): String {
    val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
    return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(fmt)
}

fun weekdayLabel(date: LocalDate): String {
    val days = listOf("пн", "вт", "ср", "чт", "пт", "сб", "вс")
    return days[date.dayOfWeek.value - 1]
}

fun formatKcal(value: Double): String = value.roundToInt().toString()

fun formatKcalRange(min: Double?, max: Double?): String {
    if (min == null || max == null) return "—"
    val low = formatKcal(min)
    val high = formatKcal(max)
    return if (low == high) low else "$low–$high"
}

fun formatGramsRange(min: Double?, max: Double?): String {
    if (min == null || max == null) return "—"
    val low = min.roundToInt().toString()
    val high = max.roundToInt().toString()
    return if (low == high) low else "$low–$high"
}

fun formatGrams(value: Double): String {
    val rounded = (value * 10.0).roundToInt() / 10.0
    return if (rounded % 1.0 == 0.0) rounded.toInt().toString()
    else String.format(Locale.US, "%.1f", rounded)
}

fun formatKg(value: Double): String = String.format(Locale.US, "%.1f", value)

fun pluralRu(count: Int, one: String, few: String, many: String): String {
    val n = kotlin.math.abs(count) % 100
    if (n in 11..14) return many
    return when (n % 10) {
        1 -> one
        2, 3, 4 -> few
        else -> many
    }
}

fun workoutsLabel(count: Int): String =
    "$count ${pluralRu(count, "тренировка", "тренировки", "тренировок")}"

fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes Б"
    bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f КБ", bytes / 1024.0)
    else -> String.format(Locale.US, "%.2f МБ", bytes / (1024.0 * 1024.0))
}

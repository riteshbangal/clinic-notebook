package com.clinicnotebook.util

import com.clinicnotebook.domain.model.Gender
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

object Formats {
    private val longDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")
    private val shortDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yy")

    fun date(date: LocalDate): String = date.format(longDate)

    fun shortDate(date: LocalDate): String = date.format(shortDate)

    fun epochMillisToLocalDate(millis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    fun ageAndGender(age: Int?, gender: Gender): String =
        listOfNotNull(
            age?.let { "$it y" },
            gender.takeIf { it != Gender.UNSPECIFIED }?.label,
        ).joinToString(separator = " · ")

    fun visits(count: Int): String = if (count == 1) "1 visit" else "$count visits"

    fun medicineTitle(name: String, potency: String): String =
        if (potency.isBlank()) name else "$name $potency"

    fun medicineDetails(dosage: String, frequency: String, duration: String): String =
        listOf(dosage, frequency, duration).filter { it.isNotBlank() }.joinToString(separator = " · ")

    fun initials(name: String): String =
        name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
            .joinToString(separator = "") { it.first().uppercaseChar().toString() }
            .ifEmpty { "?" }
}

/** Material 3 date pickers work in UTC milliseconds; these keep the conversion in one place. */
object PickerDates {
    fun toUtcMillis(date: LocalDate): Long = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun fromUtcMillis(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
}

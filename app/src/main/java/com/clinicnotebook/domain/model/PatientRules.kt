package com.clinicnotebook.domain.model

import java.time.LocalDate
import java.time.Period
import java.util.Locale

object PatientCodes {
    private const val PREFIX = "P-"

    /** Human-readable patient ID derived from the never-reused database row ID, e.g. 12 -> "P-00012". */
    fun format(id: Long): String = PREFIX + String.format(Locale.ROOT, "%05d", id)
}

object Ages {
    const val MAX_AGE = 130

    /**
     * The app records age in years together with the date it was recorded, so the displayed age
     * stays correct over time without asking for an exact date of birth.
     */
    fun currentAge(recordedAge: Int?, recordedOn: LocalDate?, today: LocalDate): Int? {
        if (recordedAge == null) return null
        if (recordedOn == null || !today.isAfter(recordedOn)) return recordedAge
        return recordedAge + Period.between(recordedOn, today).years
    }
}

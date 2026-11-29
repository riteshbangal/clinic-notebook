package com.clinicnotebook.domain.model

import java.time.LocalDate

/** Inclusive date range; either end may be open (null). */
data class DateRange(val from: LocalDate? = null, val to: LocalDate? = null) {

    val isEmpty: Boolean get() = from == null && to == null

    /** Swaps the ends if they were entered in the wrong order. */
    fun normalized(): DateRange =
        if (from != null && to != null && from.isAfter(to)) DateRange(from = to, to = from) else this

    operator fun contains(date: LocalDate): Boolean {
        val range = normalized()
        return (range.from == null || !date.isBefore(range.from)) &&
            (range.to == null || !date.isAfter(range.to))
    }
}

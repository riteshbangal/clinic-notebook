package com.clinicnotebook.data.db

import androidx.room.TypeConverter
import com.clinicnotebook.domain.model.Gender
import com.clinicnotebook.domain.model.TreatmentOutcome
import java.time.LocalDate

/**
 * Dates are stored as epoch days (INTEGER) so range filters and sorting are plain integer
 * comparisons. Enums are stored by name and fall back to a safe default for unknown values.
 */
class Converters {
    @TypeConverter
    fun localDateToEpochDay(value: LocalDate?): Long? = value?.toEpochDay()

    @TypeConverter
    fun epochDayToLocalDate(value: Long?): LocalDate? = value?.let { LocalDate.ofEpochDay(it) }

    @TypeConverter
    fun genderToString(value: Gender?): String? = value?.name

    @TypeConverter
    fun stringToGender(value: String?): Gender? = value?.let { Gender.fromStorage(it) }

    @TypeConverter
    fun outcomeToString(value: TreatmentOutcome?): String? = value?.name

    @TypeConverter
    fun stringToOutcome(value: String?): TreatmentOutcome? = value?.let { TreatmentOutcome.fromStorage(it) }
}
